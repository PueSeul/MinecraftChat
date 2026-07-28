package com.dudal.minecraftchat.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import com.dudal.minecraftchat.ChatActivity;
import com.dudal.minecraftchat.R;
import com.dudal.minecraftchat.auth.ConnectionIdentity;
import com.dudal.minecraftchat.auth.MicrosoftAuthRepository;
import com.dudal.minecraftchat.auth.OnlineIdentity;
import com.dudal.minecraftchat.data.AuthMode;
import com.dudal.minecraftchat.data.ConnectionSettingsRepository;
import com.dudal.minecraftchat.data.SavedServer;
import com.dudal.minecraftchat.data.ServerRepository;
import com.dudal.minecraftchat.protocol.ChatLine;
import com.dudal.minecraftchat.protocol.BookView;
import com.dudal.minecraftchat.protocol.CommandSuggestions;
import com.dudal.minecraftchat.protocol.ContainerInventorySnapshot;
import com.dudal.minecraftchat.protocol.InventorySlotView;
import com.dudal.minecraftchat.protocol.ConnectionListener;
import com.dudal.minecraftchat.protocol.ConnectionState;
import com.dudal.minecraftchat.protocol.MiniMapSnapshot;
import com.dudal.minecraftchat.protocol.MovementDirection;
import com.dudal.minecraftchat.protocol.PlayerAbilitiesView;
import com.dudal.minecraftchat.protocol.PlayerInventorySnapshot;
import com.dudal.minecraftchat.protocol.PlayerGameModeView;
import com.dudal.minecraftchat.protocol.PlayerVitalsSnapshot;
import com.dudal.minecraftchat.protocol.PlayerView;
import com.dudal.minecraftchat.protocol.ProtocolConnection;
import com.dudal.minecraftchat.protocol.ProtocolRegistry;
import com.dudal.minecraftchat.protocol.ProtocolSpec;
import com.dudal.minecraftchat.protocol.ViaTranslationRuntime;
import com.dudal.minecraftchat.status.ServerStatusChecker;
import com.dudal.minecraftchat.status.ServerStatusResult;
import com.dudal.minecraftchat.util.BackgroundExecutors;
import com.dudal.minecraftchat.util.ErrorText;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class MinecraftConnectionService extends Service implements ConnectionListener {
    public static final String ACTION_CONNECT = "com.dudal.minecraftchat.CONNECT";
    public static final String ACTION_DISCONNECT = "com.dudal.minecraftchat.DISCONNECT";
    public static final String EXTRA_SERVER_ID = "server_id";
    public static final String EXTRA_DETECTED_VERSION_ID = "detected_version_id";

    private static final String CHANNEL_ID = "minecraft_connection";
    private static final int NOTIFICATION_ID = 262;
    private static final int MAX_CHAT_LINES = 500;

    private final LocalBinder binder = new LocalBinder();
    private final Set<UiListener> uiListeners = new CopyOnWriteArraySet<>();
    private final Set<UiListener> miniMapUiListeners = new CopyOnWriteArraySet<>();
    private final ExecutorService worker =
            BackgroundExecutors.fixed("connection-worker", 1);
    private final ExecutorService chatWorker =
            BackgroundExecutors.interactive("chat-send", 1);
    private final ExecutorService controlWorker =
            BackgroundExecutors.fixed("player-controls", 1);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<ChatLine> chatHistory = new ArrayDeque<>();
    private final AtomicBoolean miniMapDispatchScheduled = new AtomicBoolean();
    private final AtomicBoolean movementDispatchScheduled = new AtomicBoolean();
    private final AtomicLong movementInputRevision = new AtomicLong();
    private volatile double pendingMovementX;
    private volatile double pendingMovementZ;

    private volatile ConnectionState state = ConnectionState.DISCONNECTED;
    private volatile String stateDetail = "";
    private volatile List<PlayerView> players = List.of();
    private volatile MiniMapSnapshot miniMapSnapshot = MiniMapSnapshot.empty();
    private volatile PlayerInventorySnapshot inventorySnapshot =
            PlayerInventorySnapshot.empty();
    private volatile ContainerInventorySnapshot containerSnapshot =
            ContainerInventorySnapshot.closed();
    private volatile PlayerVitalsSnapshot vitals = PlayerVitalsSnapshot.defaults();
    private volatile PlayerGameModeView gameMode = PlayerGameModeView.defaults();
    private volatile PlayerAbilitiesView abilities = PlayerAbilitiesView.defaults();
    private volatile ProtocolConnection connection;
    private volatile SavedServer activeServer;
    private volatile String activePlayerName;
    private volatile boolean stopping;
    private volatile String notificationText;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            return START_NOT_STICKY;
        }
        if (ACTION_DISCONNECT.equals(intent.getAction())) {
            disconnectAndStop();
            return START_NOT_STICKY;
        }
        if (ACTION_CONNECT.equals(intent.getAction())) {
            stopping = false;
            String serverId = intent.getStringExtra(EXTRA_SERVER_ID);
            String detectedVersionId = intent.getStringExtra(EXTRA_DETECTED_VERSION_ID);
            notificationText = "연결 준비 중";
            startForeground(NOTIFICATION_ID, buildNotification(notificationText));
            connect(serverId, detectedVersionId);
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        ProtocolConnection active = connection;
        if (active != null) {
            active.disconnect();
        }
        mainHandler.removeCallbacksAndMessages(null);
        uiListeners.clear();
        miniMapUiListeners.clear();
        synchronized (chatHistory) {
            chatHistory.clear();
        }
        worker.shutdownNow();
        chatWorker.shutdownNow();
        controlWorker.shutdownNow();
        super.onDestroy();
    }

    public void addUiListener(UiListener listener) {
        uiListeners.add(listener);
        mainHandler.post(() -> listener.onSnapshot(
                state,
                stateDetail,
                snapshotChats(),
                new ArrayList<>(players),
                miniMapSnapshot,
                inventorySnapshot,
                containerSnapshot,
                vitals,
                gameMode,
                abilities));
    }

    public void removeUiListener(UiListener listener) {
        uiListeners.remove(listener);
        miniMapUiListeners.remove(listener);
    }

    public void setMiniMapUiActive(UiListener listener, boolean active) {
        if (!uiListeners.contains(listener)) {
            miniMapUiListeners.remove(listener);
            return;
        }
        if (!active) {
            miniMapUiListeners.remove(listener);
            return;
        }
        miniMapUiListeners.add(listener);
        MiniMapSnapshot latest = miniMapSnapshot;
        mainHandler.post(() -> {
            if (miniMapUiListeners.contains(listener)) {
                listener.onMiniMapChanged(latest);
            }
        });
    }

    public SavedServer getActiveServer() {
        return activeServer;
    }

    public void sendChat(String message) {
        chatWorker.execute(() -> {
            try {
                ProtocolConnection active = connection;
                if (active == null) {
                    throw new IllegalStateException("활성 연결이 없습니다.");
                }
                active.sendChat(message);
            } catch (Throwable error) {
                onChat(new ChatLine(
                        System.currentTimeMillis(),
                        ChatLine.Kind.LOCAL_ERROR,
                        "앱",
                        ErrorText.from(error)));
            }
        });
    }

    public void requestCommandSuggestions(String input) {
        worker.execute(() -> {
            try {
                ProtocolConnection active = connection;
                if (active != null) {
                    active.requestCommandSuggestions(input);
                }
            } catch (Throwable ignored) {
                // Suggestions are optional; a failed request must not interrupt chat input.
            }
        });
    }

    public void movePlayer(MovementDirection direction) {
        controlWorker.execute(() -> {
            try {
                ProtocolConnection active = connection;
                if (active != null) active.movePlayer(direction);
            } catch (Throwable ignored) {
                // The server may correct or reject movement while loading.
            }
        });
    }

    public void movePlayer(double x, double z) {
        pendingMovementX = x;
        pendingMovementZ = z;
        movementInputRevision.incrementAndGet();
        if (!movementDispatchScheduled.compareAndSet(false, true)) {
            return;
        }
        controlWorker.execute(() -> {
            while (true) {
                long revision = movementInputRevision.get();
                try {
                    ProtocolConnection active = connection;
                    if (active != null) {
                        active.movePlayer(pendingMovementX, pendingMovementZ);
                    }
                } catch (Throwable ignored) {
                    // The server may correct or reject movement while loading.
                } finally {
                    movementDispatchScheduled.set(false);
                }
                if (revision == movementInputRevision.get()
                        || !movementDispatchScheduled.compareAndSet(false, true)) {
                    return;
                }
            }
        });
    }

    public void lookPlayer(float yaw, float pitch) {
        runControlAction(active -> active.lookPlayer(yaw, pitch));
    }

    public void jump() {
        controlWorker.execute(() -> {
            try {
                ProtocolConnection active = connection;
                if (active != null) {
                    active.jump();
                }
            } catch (Throwable ignored) {
                // Ignore jump input until the server provides a player position.
            }
        });
    }

    public void descend() {
        runControlAction(ProtocolConnection::descend);
    }

    public void setJumping(boolean jumping) {
        runControlAction(active -> active.setJumping(jumping));
    }

    public void setShift(boolean shift) {
        runControlAction(active -> active.setShift(shift));
    }

    public void toggleFlight() {
        runControlAction(ProtocolConnection::toggleFlight);
    }

    public void leftClick() {
        runControlAction(ProtocolConnection::leftClick);
    }

    public long estimateLeftClickHoldDurationMillis() {
        ProtocolConnection active = connection;
        if (active == null) return 0L;
        try {
            return active.estimateLeftClickHoldDurationMillis();
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    public void startLeftClickHold() {
        runControlAction(ProtocolConnection::startLeftClickHold);
    }

    public void finishLeftClickHold(boolean cancelled) {
        runControlAction(active -> active.finishLeftClickHold(cancelled));
    }

    public boolean isLeftClickHoldTargetStillAimed() {
        ProtocolConnection active = connection;
        if (active == null) return false;
        try {
            return active.isLeftClickHoldTargetStillAimed();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public void rightClick() {
        runControlAction(ProtocolConnection::rightClick);
    }

    public void editBook(
            int inventorySlot, List<String> pages, String title) {
        runControlAction(active -> active.editBook(
                inventorySlot, pages, title));
    }

    public void moveInventoryItem(
            int containerId, int sourceSlot, int targetSlot) {
        runControlAction(active -> active.moveInventoryItem(
                containerId, sourceSlot, targetSlot));
    }

    public void moveInventoryItemAmount(
            int containerId, int sourceSlot, int targetSlot, int amount) {
        runControlAction(active -> active.moveInventoryItemAmount(
                containerId, sourceSlot, targetSlot, amount));
    }

    public void quickMoveInventoryItem(int containerId, int slot) {
        runControlAction(active -> active.quickMoveInventoryItem(
                containerId, slot));
    }

    public void craftInventoryItemOnce(int containerId, int slot) {
        runControlAction(active -> active.craftInventoryItemOnce(
                containerId, slot));
    }

    public void renameAnvilItem(int containerId, String name) {
        runControlAction(active -> active.renameAnvilItem(
                containerId, name));
    }

    public void closeContainer(int containerId) {
        runControlAction(active -> active.closeContainer(containerId));
    }

    public void selectHotbarSlot(int slot) {
        runControlAction(active -> active.selectHotbarSlot(slot));
    }

    public void dropHotbarItem(int slot) {
        runControlAction(active -> active.dropHotbarItem(slot));
    }

    public void equipHotbarItem(int slot) {
        runControlAction(active -> active.equipHotbarItem(slot));
    }

    public void equipInventoryItem(int containerId, int slot) {
        runControlAction(active -> active.equipInventoryItem(
                containerId, slot));
    }

    public void placeCreativeItem(
            InventorySlotView item, int hotbarSlot) {
        runControlAction(active ->
                active.placeCreativeItem(item, hotbarSlot));
    }

    public void deleteCreativeInventoryItem(int menuSlot) {
        runControlAction(active ->
                active.deleteCreativeInventoryItem(menuSlot));
    }

    public String getActivePlayerName() {
        return activePlayerName;
    }

    public void selectStonecutterRecipe(int containerId, int buttonId) {
        runControlAction(active -> active.selectStonecutterRecipe(
                containerId, buttonId));
    }

    public void selectLoomPattern(int containerId, int buttonId) {
        runControlAction(active -> active.selectLoomPattern(
                containerId, buttonId));
    }

    private void runControlAction(ControlAction action) {
        controlWorker.execute(() -> {
            try {
                ProtocolConnection active = connection;
                if (active != null) {
                    action.run(active);
                }
            } catch (Throwable error) {
                // Controls are best-effort while the server is loading or correcting state.
                Log.w("MinecraftControls", "Control action failed", error);
            }
        });
    }

    public void disconnectAndStop() {
        stopping = true;
        ProtocolConnection active = connection;
        connection = null;
        if (active != null) {
            active.disconnect();
        }
        onStateChanged(ConnectionState.DISCONNECTED, "사용자가 연결을 종료했습니다.");
        removeForegroundAndStopSelf();
    }

    @Override
    public void onStateChanged(ConnectionState newState, String detail) {
        state = newState;
        stateDetail = detail == null ? "" : detail;
        // A late disconnect callback from a connection being replaced can
        // leave the service's stopping flag set while the new session is
        // already usable. A confirmed connected state with a live current
        // connection must own the foreground service again.
        if (newState == ConnectionState.CONNECTED && connection != null) {
            stopping = false;
        }
        boolean stopForTerminalState = !stopping
                && ConnectionLifecyclePolicy.shouldStopService(newState);
        if (stopForTerminalState) {
            stopping = true;
            connection = null;
        } else if (!stopping) {
            updateNotification(newState.getLabel()
                    + (stateDetail.isBlank() ? "" : " · " + stateDetail));
        }
        if (!uiListeners.isEmpty()) {
            String snapshotDetail = stateDetail;
            mainHandler.post(() -> {
                for (UiListener listener : uiListeners) {
                    listener.onStateChanged(newState, snapshotDetail);
                }
            });
        }
        if (stopForTerminalState) {
            mainHandler.post(() -> {
                if (stopping
                        && ConnectionLifecyclePolicy.shouldStopService(state)) {
                    removeForegroundAndStopSelf();
                }
            });
        }
    }

    @Override
    public void onChat(ChatLine line) {
        synchronized (chatHistory) {
            chatHistory.addLast(line);
            while (chatHistory.size() > MAX_CHAT_LINES) {
                chatHistory.removeFirst();
            }
        }
        if (!uiListeners.isEmpty()) {
            // Chat is the primary function of this screen. Put it ahead of
            // already queued map frames so it is visible on the next UI turn.
            mainHandler.postAtFrontOfQueue(() -> {
                for (UiListener listener : uiListeners) {
                    listener.onChat(line);
                }
            });
        }
    }

    @Override
    public void onPlayersChanged(List<PlayerView> updatedPlayers) {
        List<PlayerView> snapshot = List.copyOf(updatedPlayers);
        if (snapshot.equals(players)) {
            return;
        }
        players = snapshot;
        if (!uiListeners.isEmpty()) {
            mainHandler.post(() -> {
                for (UiListener listener : uiListeners) {
                    listener.onPlayersChanged(new ArrayList<>(snapshot));
                }
            });
        }
    }

    @Override
    public void onMiniMapChanged(MiniMapSnapshot snapshot) {
        MiniMapSnapshot updated = snapshot == null ? MiniMapSnapshot.empty() : snapshot;
        miniMapSnapshot = updated;
        if (miniMapUiListeners.isEmpty()
                || !miniMapDispatchScheduled.compareAndSet(false, true)) {
            return;
        }
        mainHandler.postDelayed(() -> {
            miniMapDispatchScheduled.set(false);
            MiniMapSnapshot latest = miniMapSnapshot;
            for (UiListener listener : miniMapUiListeners) {
                listener.onMiniMapChanged(latest);
            }
        }, 50L);
    }

    @Override
    public void onInventoryChanged(PlayerInventorySnapshot inventory) {
        PlayerInventorySnapshot updated = inventory == null
                ? PlayerInventorySnapshot.empty() : inventory;
        if (updated.equals(inventorySnapshot)) return;
        inventorySnapshot = updated;
        if (!uiListeners.isEmpty()) {
            mainHandler.post(() -> {
                for (UiListener listener : uiListeners) {
                    listener.onInventoryChanged(updated);
                }
            });
        }
    }

    @Override
    public void onContainerChanged(ContainerInventorySnapshot container) {
        ContainerInventorySnapshot updated = container == null
                ? ContainerInventorySnapshot.closed() : container;
        if (updated.equals(containerSnapshot)) return;
        containerSnapshot = updated;
        if (!uiListeners.isEmpty()) {
            mainHandler.post(() -> {
                for (UiListener listener : uiListeners) {
                    listener.onContainerChanged(updated);
                }
            });
        }
    }

    @Override
    public void onBookOpened(BookView book) {
        if (book == null || uiListeners.isEmpty()) return;
        mainHandler.post(() -> {
            for (UiListener listener : uiListeners) {
                listener.onBookOpened(book);
            }
        });
    }

    @Override
    public void onVitalsChanged(PlayerVitalsSnapshot updatedVitals) {
        PlayerVitalsSnapshot updated = updatedVitals == null
                ? PlayerVitalsSnapshot.defaults() : updatedVitals;
        if (updated.equals(vitals)) return;
        vitals = updated;
        if (!uiListeners.isEmpty()) {
            mainHandler.post(() -> {
                for (UiListener listener : uiListeners) {
                    listener.onVitalsChanged(updated);
                }
            });
        }
    }

    @Override
    public void onGameModeChanged(PlayerGameModeView updatedGameMode) {
        PlayerGameModeView updated = updatedGameMode == null
                ? PlayerGameModeView.defaults() : updatedGameMode;
        if (updated == gameMode) return;
        gameMode = updated;
        if (!uiListeners.isEmpty()) {
            mainHandler.post(() -> {
                for (UiListener listener : uiListeners) {
                    listener.onGameModeChanged(updated);
                }
            });
        }
    }

    @Override
    public void onAbilitiesChanged(PlayerAbilitiesView updatedAbilities) {
        PlayerAbilitiesView updated = updatedAbilities == null
                ? PlayerAbilitiesView.defaults() : updatedAbilities;
        if (updated.equals(abilities)) return;
        abilities = updated;
        if (!uiListeners.isEmpty()) {
            mainHandler.post(() -> {
                for (UiListener listener : uiListeners) {
                    listener.onAbilitiesChanged(updated);
                }
            });
        }
    }

    @Override
    public void onCommandSuggestions(CommandSuggestions suggestions) {
        if (!uiListeners.isEmpty()) {
            mainHandler.post(() -> {
                for (UiListener listener : uiListeners) {
                    listener.onCommandSuggestions(suggestions);
                }
            });
        }
    }

    private void connect(String serverId, String detectedVersionId) {
        SavedServer currentServer = activeServer;
        if (currentServer != null && currentServer.getId().equals(serverId)
                && state != ConnectionState.DISCONNECTED && state != ConnectionState.ERROR) {
            return;
        }
        worker.execute(() -> {
            try {
                SavedServer server = new ServerRepository(this).getById(serverId);
                if (server == null) {
                    throw new IllegalArgumentException("저장된 서버를 찾을 수 없습니다.");
                }
                validate(server);
                activeServer = server;

                ProtocolConnection old = connection;
                if (old != null) {
                    old.disconnect();
                }
                ProtocolSpec protocolSpec = resolveProtocol(server, detectedVersionId);
                if (protocolSpec.getProtocolNumber()
                        != ProtocolRegistry.JAVA_26_2.getProtocolNumber()) {
                    onStateChanged(ConnectionState.CONNECTING, "버전 변환 엔진 준비 중");
                }
                // Native 26.2 links do not translate packets, but this
                // runtime also loads the complete registries used by
                // movement and inventory rendering.
                ViaTranslationRuntime.awaitReady(this);

                ConnectionSettingsRepository settings =
                        new ConnectionSettingsRepository(this);
                ConnectionIdentity identity;
                if (settings.getAuthMode() == AuthMode.MICROSOFT) {
                    onStateChanged(ConnectionState.AUTHENTICATING, "Microsoft 토큰 갱신 중");
                    MicrosoftAuthRepository auth = new MicrosoftAuthRepository(this);
                    try {
                        OnlineIdentity onlineIdentity = auth.requireIdentity();
                        identity = ConnectionIdentity.online(onlineIdentity);
                        activePlayerName = onlineIdentity.getProfileName();
                    } finally {
                        auth.close();
                    }
                } else {
                    identity = ConnectionIdentity.offline(settings.getOfflineNickname());
                    activePlayerName = settings.getOfflineNickname();
                }

                ProtocolConnection created = ProtocolRegistry
                        .adapterFor(protocolSpec)
                        .create(server, identity, this);
                connection = created;
                created.connect();
            } catch (Throwable error) {
                onStateChanged(ConnectionState.ERROR, ErrorText.from(error));
            }
        });
    }

    private static void validate(SavedServer server) {
        if (server.getHost() == null || server.getHost().isBlank()) {
            throw new IllegalArgumentException("서버 주소가 비어 있습니다.");
        }
        if (server.getPort() < 1 || server.getPort() > 65535) {
            throw new IllegalArgumentException("포트는 1~65535 범위여야 합니다.");
        }
        if (!ProtocolRegistry.isAuto(server.getVersionId())) {
            ProtocolRegistry.require(server.getVersionId());
        }
    }

    private ProtocolSpec resolveProtocol(SavedServer server, String detectedVersionId) {
        if (!ProtocolRegistry.isAuto(server.getVersionId())) {
            return ProtocolRegistry.require(server.getVersionId());
        }
        if (detectedVersionId != null && !detectedVersionId.isBlank()) {
            ProtocolSpec hinted = ProtocolRegistry.require(detectedVersionId);
            onStateChanged(ConnectionState.CONNECTING,
                    "Auto → " + hinted.getDisplayName());
            return hinted;
        }
        onStateChanged(ConnectionState.CONNECTING, "서버 버전 자동 감지 중");
        ServerStatusResult status = ServerStatusChecker.query(server);
        if (!status.isOnline() || status.getProtocolVersion() < 0) {
            throw new IllegalArgumentException(
                    "서버 버전을 자동으로 감지하지 못했습니다. 서버 상태를 확인하거나 버전을 직접 선택해 주세요.");
        }
        ProtocolSpec detected = ProtocolRegistry.detect(
                        status.getProtocolVersion(), status.getVersionName())
                .orElseThrow(() -> new IllegalArgumentException(
                        "자동 감지된 서버 버전을 지원하지 않습니다: "
                                + readableVersion(status)));
        onStateChanged(ConnectionState.CONNECTING,
                "Auto → " + detected.getDisplayName());
        return detected;
    }

    private static String readableVersion(ServerStatusResult status) {
        String name = status.getVersionName();
        return (name == null || name.isBlank() ? "알 수 없는 버전" : name)
                + " (프로토콜 " + status.getProtocolVersion() + ")";
    }

    private List<ChatLine> snapshotChats() {
        synchronized (chatHistory) {
            return new ArrayList<>(chatHistory);
        }
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.notification_channel_description));
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, ChatActivity.class);
        if (activeServer != null) {
            openIntent.putExtra(EXTRA_SERVER_ID, activeServer.getId());
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent disconnectIntent = new Intent(this, MinecraftConnectionService.class)
                .setAction(ACTION_DISCONNECT);
        PendingIntent disconnectPendingIntent = PendingIntent.getService(
                this,
                1,
                disconnectIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(activeServer == null ? "Minecraft Chat" : activeServer.getName())
                .setContentText(text)
                .setContentIntent(pendingIntent)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setOngoing(state != ConnectionState.DISCONNECTED && state != ConnectionState.ERROR);
        if (state != ConnectionState.DISCONNECTED && state != ConnectionState.ERROR) {
            builder.addAction(new Notification.Action.Builder(
                    null, "서버 나가기", disconnectPendingIntent).build());
        }
        return builder.build();
    }

    private synchronized void updateNotification(String text) {
        if (text.equals(notificationText)) {
            return;
        }
        notificationText = text;
        Notification notification = buildNotification(text);
        if (state != ConnectionState.DISCONNECTED
                && state != ConnectionState.ERROR) {
            // Re-post through the foreground-service API as well. Some
            // Android builds retain the notification supplied to the first
            // startForeground call when it is only updated through notify().
            startForeground(NOTIFICATION_ID, notification);
        } else {
            getSystemService(NotificationManager.class)
                    .notify(NOTIFICATION_ID, notification);
        }
    }

    private void removeForegroundAndStopSelf() {
        notificationText = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        getSystemService(NotificationManager.class).cancel(NOTIFICATION_ID);
        stopSelf();
    }

    public final class LocalBinder extends Binder {
        public MinecraftConnectionService getService() {
            return MinecraftConnectionService.this;
        }
    }

    @FunctionalInterface
    private interface ControlAction {
        void run(ProtocolConnection connection) throws Exception;
    }

    public interface UiListener {
        void onSnapshot(ConnectionState state, String detail, List<ChatLine> chats,
                        List<PlayerView> players, MiniMapSnapshot miniMapSnapshot,
                        PlayerInventorySnapshot inventory,
                        ContainerInventorySnapshot container,
                        PlayerVitalsSnapshot vitals,
                        PlayerGameModeView gameMode,
                        PlayerAbilitiesView abilities);
        void onStateChanged(ConnectionState state, String detail);
        void onChat(ChatLine line);
        void onPlayersChanged(List<PlayerView> players);
        void onMiniMapChanged(MiniMapSnapshot snapshot);
        void onInventoryChanged(PlayerInventorySnapshot inventory);
        void onContainerChanged(ContainerInventorySnapshot container);
        void onBookOpened(BookView book);
        void onVitalsChanged(PlayerVitalsSnapshot vitals);
        void onGameModeChanged(PlayerGameModeView gameMode);
        void onAbilitiesChanged(PlayerAbilitiesView abilities);
        void onCommandSuggestions(CommandSuggestions suggestions);
    }
}
