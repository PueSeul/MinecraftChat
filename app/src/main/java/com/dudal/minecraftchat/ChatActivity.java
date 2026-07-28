package com.dudal.minecraftchat;

import android.app.Activity;
import android.app.AlertDialog;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import com.dudal.minecraftchat.data.SavedServer;
import com.dudal.minecraftchat.data.ServerRepository;
import com.dudal.minecraftchat.protocol.ChatLine;
import com.dudal.minecraftchat.protocol.BookView;
import com.dudal.minecraftchat.protocol.CommandSuggestions;
import com.dudal.minecraftchat.protocol.ConnectionState;
import com.dudal.minecraftchat.protocol.ContainerInventorySnapshot;
import com.dudal.minecraftchat.protocol.CreativeInventoryCatalog26_2;
import com.dudal.minecraftchat.protocol.ContainerSlotRules26_2;
import com.dudal.minecraftchat.protocol.StonecutterRecipeChoice;
import com.dudal.minecraftchat.protocol.InventorySlotView;
import com.dudal.minecraftchat.protocol.MiniMapSnapshot;
import com.dudal.minecraftchat.protocol.PlayerAbilitiesView;
import com.dudal.minecraftchat.protocol.PlayerInventorySnapshot;
import com.dudal.minecraftchat.protocol.PlayerGameModeView;
import com.dudal.minecraftchat.protocol.PlayerVitalsSnapshot;
import com.dudal.minecraftchat.protocol.PlayerView;
import com.dudal.minecraftchat.service.MinecraftConnectionService;
import com.dudal.minecraftchat.ui.ChatLineText;
import com.dudal.minecraftchat.ui.FirstPersonWorldView;
import com.dudal.minecraftchat.ui.MinecraftChatText;
import com.dudal.minecraftchat.ui.MinecraftInventoryGridView;
import com.dudal.minecraftchat.ui.MinecraftContainerLayout26_2;
import com.dudal.minecraftchat.ui.MinecraftPlayerPreviewView;
import com.dudal.minecraftchat.ui.MinecraftFurnaceProgressView;
import com.dudal.minecraftchat.ui.MinecraftGuiSpriteView;
import com.dudal.minecraftchat.ui.MinecraftCartographyPreviewView;
import com.dudal.minecraftchat.ui.MiniMapView;
import com.dudal.minecraftchat.ui.MovementJoystickView;
import com.dudal.minecraftchat.ui.PlayerHotbarView;
import com.dudal.minecraftchat.ui.PlayerVitalsBarView;
import com.dudal.minecraftchat.ui.UiKit;
import com.dudal.minecraftchat.ui.SkinHeadLoader;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class ChatActivity extends Activity implements MinecraftConnectionService.UiListener {
    private static final int MAX_RENDERED_CHAT_LINES = 500;
    private static final long MOVEMENT_REPEAT_MS = 50L;
    private static final int MINECRAFT_BOOK_SCALE = 2;

    private final Handler suggestionHandler = new Handler(Looper.getMainLooper());
    private final Handler movementHandler = new Handler(Looper.getMainLooper());
    private SkinHeadLoader skinHeadLoader;

    private MinecraftConnectionService service;
    private boolean bound;
    private boolean binding;
    private boolean uiVisible;
    private TextView serverName;
    private TextView statusView;
    private Button chatTab;
    private Button playersTab;
    private ScrollView scroll;
    private LinearLayout content;
    private HorizontalScrollView suggestionScroll;
    private LinearLayout suggestionRow;
    private LinearLayout inputBar;
    private EditText messageInput;
    private final ArrayDeque<ChatLine> chats = new ArrayDeque<>();
    private List<PlayerView> players = List.of();
    private MiniMapSnapshot miniMapSnapshot = MiniMapSnapshot.empty();
    private PlayerInventorySnapshot inventorySnapshot = PlayerInventorySnapshot.empty();
    private ContainerInventorySnapshot containerSnapshot =
            ContainerInventorySnapshot.closed();
    private PlayerVitalsSnapshot vitals = PlayerVitalsSnapshot.defaults();
    private PlayerGameModeView gameMode = PlayerGameModeView.defaults();
    private PlayerAbilitiesView abilities = PlayerAbilitiesView.defaults();
    private FirstPersonWorldView firstPersonView;
    private MiniMapView miniMapView;
    private PlayerHotbarView hotbarView;
    private TextView hotbarItemNameText;
    private PlayerVitalsBarView vitalsView;
    private AlertDialog inventoryDialog;
    private TextView inventoryHintText;
    private AlertDialog bookDialog;
    private MinecraftInventoryGridView containerGridView;
    private MinecraftInventoryGridView anvilSecondInputGridView;
    private MinecraftInventoryGridView craftingResultGridView;
    private EditText anvilNameInput;
    private TextView anvilCostText;
    private MinecraftInventoryGridView playerInventoryGridView;
    private MinecraftInventoryGridView equipmentGridView;
    private MinecraftPlayerPreviewView playerPreviewView;
    private MinecraftFurnaceProgressView furnaceProgressView;
    private MinecraftCartographyPreviewView cartographyPreviewView;
    private MinecraftContainerLayout26_2.Layout displayedContainerLayout;
    private int creativePageStart;
    private TextView creativePageText;
    private EditText creativeSearchInput;
    private FrameLayout creativeScreen;
    private String creativeSearchQuery = "";
    private int selectedCreativeTab = CreativeInventoryCatalog26_2.SEARCH;
    private int displayedContainerId = -1;
    private int selectedInventoryContainerId = -1;
    private int selectedInventorySlot = -1;
    private int selectedInventoryAmount = -1;
    private int selectedInventoryTotal = -1;
    private InventorySlotView selectedCreativeItem;
    private boolean suppressContainerCloseOnDismiss;
    private boolean showingPlayers;
    private boolean showingMiniMap;
    private boolean showingControls;
    private boolean connected;
    private boolean connectionRequested;
    private boolean exitDialogShowing;
    private ConnectionState currentState = ConnectionState.DISCONNECTED;
    private Object modernBackCallback;
    private final Runnable suggestionRequest = this::requestSuggestionsNow;
    private boolean scrollToBottomScheduled;
    private boolean contentRenderScheduled;
    private Runnable movementRepeat;
    private Runnable jumpRepeat;
    private Runnable descendRepeat;
    private Runnable blockBreakAnimation;
    private long blockBreakStartedMillis;
    private boolean blockBreakFinishSent;
    private boolean primaryActionHeld;
    private long jumpPressedAtMillis;
    private boolean jumpHeld;
    private boolean shiftHeld;
    private double movementInputX;
    private double movementInputZ;
    private long lastJumpTapMillis;
    private final Runnable scrollToBottom = () -> {
        scrollToBottomScheduled = false;
        if (uiVisible && !showingPlayers && !showingMiniMap
                && !showingControls && scroll != null) {
            scroll.fullScroll(View.FOCUS_DOWN);
        }
    };
    private final Runnable renderContentOnFrame = () -> {
        contentRenderScheduled = false;
        if (uiVisible && content != null) {
            renderContent();
        }
    };

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((MinecraftConnectionService.LocalBinder) binder).getService();
            binding = false;
            bound = true;
            if (!uiVisible) {
                unbindConnectionService();
                return;
            }
            service.addUiListener(ChatActivity.this);
            service.setMiniMapUiActive(ChatActivity.this,
                    showingMiniMap || showingControls);
            SavedServer active = service.getActiveServer();
            if (active != null) {
                serverName.setText(active.getName());
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            binding = false;
            bound = false;
            service = null;
            onStateChanged(ConnectionState.DISCONNECTED, "연결 서비스가 종료되었습니다.");
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiKit.prepareWindow(this);
        skinHeadLoader = new SkinHeadLoader(this);
        setContentView(buildContent());
        if (Build.VERSION.SDK_INT >= 33) {
            registerModernBackCallback();
        }

        String serverId = getIntent().getStringExtra(MinecraftConnectionService.EXTRA_SERVER_ID);
        if (serverId != null) {
            connectionRequested = true;
            SavedServer saved = new ServerRepository(this).getById(serverId);
            if (saved != null) {
                serverName.setText(saved.getName());
            }
            Intent start = new Intent(this, MinecraftConnectionService.class)
                    .setAction(MinecraftConnectionService.ACTION_CONNECT)
                    .putExtra(MinecraftConnectionService.EXTRA_SERVER_ID, serverId);
            String detectedVersionId = getIntent().getStringExtra(
                    MinecraftConnectionService.EXTRA_DETECTED_VERSION_ID);
            if (detectedVersionId != null) {
                start.putExtra(MinecraftConnectionService.EXTRA_DETECTED_VERSION_ID,
                        detectedVersionId);
            }
            startForegroundService(start);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        uiVisible = true;
        if (firstPersonView != null) {
            firstPersonView.onResume();
        }
        if (!bound && !binding) {
            binding = bindService(new Intent(this, MinecraftConnectionService.class),
                    serviceConnection, Context.BIND_AUTO_CREATE);
        }
    }

    @Override
    protected void onStop() {
        uiVisible = false;
        dismissInventoryDialog(false);
        dismissBookDialog();
        if (firstPersonView != null) {
            firstPersonView.onPause();
        }
        stopMovementRepeat();
        stopHoldRepeats();
        suggestionHandler.removeCallbacks(suggestionRequest);
        cancelPendingUiWork();
        skinHeadLoader.cancelPending();
        unbindConnectionService();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        dismissInventoryDialog(false);
        dismissBookDialog();
        releaseFirstPersonView();
        stopMovementRepeat();
        stopHoldRepeats();
        suggestionHandler.removeCallbacks(suggestionRequest);
        skinHeadLoader.close();
        if (Build.VERSION.SDK_INT >= 33) {
            unregisterModernBackCallback();
        }
        unbindConnectionService();
        super.onDestroy();
    }

    private void unbindConnectionService() {
        if (bound && service != null) {
            service.removeUiListener(this);
        }
        if (bound || binding) {
            try {
                unbindService(serviceConnection);
            } catch (IllegalArgumentException ignored) {
                // The framework may complete an asynchronous disconnect first.
            }
        }
        bound = false;
        binding = false;
        service = null;
    }

    @Override
    @SuppressLint("GestureBackNavigation")
    public void onBackPressed() {
        confirmDisconnectAndExit();
    }

    @Override
    public void onSnapshot(ConnectionState state, String detail,
                           List<ChatLine> chats, List<PlayerView> players,
                           MiniMapSnapshot miniMapSnapshot,
                           PlayerInventorySnapshot inventory,
                           ContainerInventorySnapshot container,
                           PlayerVitalsSnapshot vitals,
                           PlayerGameModeView gameMode,
                           PlayerAbilitiesView abilities) {
        this.chats.clear();
        this.chats.addAll(chats);
        while (this.chats.size() > MAX_RENDERED_CHAT_LINES) {
            this.chats.removeFirst();
        }
        this.players = players;
        this.miniMapSnapshot = miniMapSnapshot == null
                ? MiniMapSnapshot.empty() : miniMapSnapshot;
        this.inventorySnapshot = inventory == null
                ? PlayerInventorySnapshot.empty() : inventory;
        this.containerSnapshot = container == null
                ? ContainerInventorySnapshot.closed() : container;
        this.vitals = vitals == null
                ? PlayerVitalsSnapshot.defaults() : vitals;
        this.gameMode = gameMode == null
                ? PlayerGameModeView.defaults() : gameMode;
        this.abilities = abilities == null
                ? PlayerAbilitiesView.defaults() : abilities;
        onStateChanged(state, detail);
        renderContent();
        if (uiVisible && containerSnapshot.isOpen()) {
            showContainerInventory(containerSnapshot);
        }
    }

    @Override
    public void onStateChanged(ConnectionState state, String detail) {
        currentState = state;
        connectionRequested = state != ConnectionState.DISCONNECTED
                && state != ConnectionState.ERROR;
        statusView.setText(detail == null || detail.isBlank()
                ? state.getLabel()
                : getString(R.string.connection_status, state.getLabel(), detail));
        int color = switch (state) {
            case CONNECTED -> R.color.primary;
            case ERROR -> R.color.danger;
            default -> R.color.text_secondary;
        };
        statusView.setTextColor(getColor(color));
        boolean canSend = state == ConnectionState.CONNECTED;
        connected = canSend;
        messageInput.setEnabled(canSend);
        if (!canSend) {
            stopMovementRepeat();
            stopHoldRepeats();
            hideCommandSuggestions();
            dismissInventoryDialog(true);
            dismissBookDialog();
        }
        if (showingMiniMap || showingControls) {
            scheduleContentRender();
        }
    }

    @Override
    public void onChat(ChatLine line) {
        boolean wasEmpty = chats.isEmpty();
        chats.addLast(line);
        while (chats.size() > MAX_RENDERED_CHAT_LINES) {
            chats.removeFirst();
        }
        if (!showingPlayers && !showingMiniMap && !showingControls) {
            if (wasEmpty) {
                // Replace the empty-state guide when the first real line arrives.
                renderContent();
            } else {
                addChatLine(line);
                while (content.getChildCount() > MAX_RENDERED_CHAT_LINES) {
                    content.removeViewAt(0);
                }
                scheduleScrollToBottom();
            }
        }
    }

    @Override
    public void onPlayersChanged(List<PlayerView> players) {
        this.players = players;
        playersTab.setText(getString(R.string.player_count, players.size()));
        if (showingPlayers) {
            scheduleContentRender();
        }
    }

    @Override
    public void onMiniMapChanged(MiniMapSnapshot snapshot) {
        miniMapSnapshot = snapshot == null ? MiniMapSnapshot.empty() : snapshot;
        if (showingControls) {
            if (firstPersonView != null) {
                firstPersonView.setSnapshot(miniMapSnapshot);
            }
        }
        if (showingMiniMap) {
            if (miniMapView != null) {
                miniMapView.setSnapshot(miniMapSnapshot);
            }
        }
    }

    @Override
    public void onInventoryChanged(PlayerInventorySnapshot inventory) {
        inventorySnapshot = inventory == null
                ? PlayerInventorySnapshot.empty() : inventory;
        if (showingControls && hotbarView != null) {
            hotbarView.setInventory(inventorySnapshot);
        }
        // An open container delivers the same player-slot change through its
        // own snapshot immediately afterwards. Avoid rendering that grid twice.
        if (displayedContainerId < 0) {
            updatePlayerInventoryGrids();
        }
    }

    @Override
    public void onContainerChanged(ContainerInventorySnapshot container) {
        containerSnapshot = container == null
                ? ContainerInventorySnapshot.closed() : container;
        if (!uiVisible) return;
        if (containerSnapshot.isOpen()) {
            showContainerInventory(containerSnapshot);
        } else {
            dismissInventoryDialog(true);
        }
    }

    @Override
    public void onBookOpened(BookView book) {
        if (book == null || !uiVisible) return;
        showBookDialog(book);
    }

    @Override
    public void onVitalsChanged(PlayerVitalsSnapshot updatedVitals) {
        vitals = updatedVitals == null
                ? PlayerVitalsSnapshot.defaults() : updatedVitals;
        if (showingControls && vitalsView != null) {
            vitalsView.setVitals(vitals);
        }
    }

    @Override
    public void onGameModeChanged(PlayerGameModeView updatedGameMode) {
        gameMode = updatedGameMode == null
                ? PlayerGameModeView.defaults() : updatedGameMode;
        updateAnvilCost(containerSnapshot);
        if (showingControls && vitalsView != null) {
            vitalsView.setVisibility(
                    gameMode.showsVitals() ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    public void onAbilitiesChanged(PlayerAbilitiesView updatedAbilities) {
        abilities = updatedAbilities == null
                ? PlayerAbilitiesView.defaults() : updatedAbilities;
        if (showingControls) {
            scheduleContentRender();
        }
    }

    @Override
    public void onCommandSuggestions(CommandSuggestions suggestions) {
        if (showingPlayers || showingMiniMap || showingControls || !connected) {
            hideCommandSuggestions();
            return;
        }
        int cursor = messageInput.getSelectionStart();
        String current = messageInput.getText().toString();
        if (cursor < 0 || cursor > current.length()
                || !current.substring(0, cursor).equals(suggestions.getRequestText())) {
            return;
        }
        renderCommandSuggestions(suggestions);
    }

    private View buildContent() {
        LinearLayout root = UiKit.vertical(this);
        root.setBackgroundColor(getColor(R.color.background));
        root.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 16),
                UiKit.dp(this, 16), UiKit.dp(this, 12));
        UiKit.applySafeInsets(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = UiKit.button(this, "‹", false);
        back.setOnClickListener(view -> confirmDisconnectAndExit());
        header.addView(back, new LinearLayout.LayoutParams(
                UiKit.dp(this, 48), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout heading = UiKit.vertical(this);
        serverName = UiKit.sectionTitle(this, "Minecraft 서버");
        heading.addView(serverName);
        statusView = UiKit.text(this, "연결 준비 중", 12, R.color.text_secondary);
        statusView.setMaxLines(3);
        statusView.setEllipsize(TextUtils.TruncateAt.END);
        UiKit.margin(statusView, 0, 2, 0, 0);
        heading.addView(statusView);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        headingParams.setMarginStart(UiKit.dp(this, 12));
        header.addView(heading, headingParams);

        Button menu = UiKit.button(this, "☰", false);
        menu.setContentDescription("서버 메뉴");
        menu.setOnClickListener(this::showServerMenu);
        header.addView(menu, new LinearLayout.LayoutParams(
                UiKit.dp(this, 48), ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(header, UiKit.matchWrap());

        LinearLayout tabs = new LinearLayout(this);
        chatTab = UiKit.button(this, "채팅", true);
        chatTab.setOnClickListener(view -> showPlayers(false));
        tabs.addView(chatTab, UiKit.weight(1));
        playersTab = UiKit.button(this, "접속자 0", false);
        playersTab.setOnClickListener(view -> showPlayers(true));
        LinearLayout.LayoutParams playerTabParams = UiKit.weight(1);
        playerTabParams.setMarginStart(UiKit.dp(this, 8));
        tabs.addView(playersTab, playerTabParams);
        UiKit.margin(tabs, 0, 18, 0, 10);
        root.addView(tabs);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(UiKit.rounded(this, getColor(R.color.surface), 16));
        content = UiKit.vertical(this);
        content.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 10),
                UiKit.dp(this, 14), UiKit.dp(this, 12));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        suggestionScroll = new HorizontalScrollView(this);
        suggestionScroll.setHorizontalScrollBarEnabled(false);
        suggestionScroll.setFillViewport(false);
        suggestionScroll.setVisibility(View.GONE);
        suggestionRow = new LinearLayout(this);
        suggestionRow.setGravity(Gravity.CENTER_VERTICAL);
        suggestionScroll.addView(suggestionRow, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        UiKit.margin(suggestionScroll, 0, 8, 0, 0);
        root.addView(suggestionScroll, UiKit.matchWrap());

        inputBar = new LinearLayout(this);
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        messageInput = UiKit.input(this, "메시지 또는 /명령어 입력");
        messageInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        messageInput.setSingleLine(false);
        messageInput.setMaxLines(3);
        messageInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        messageInput.setOnEditorActionListener((view, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });
        messageInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                scheduleSuggestionRequest();
            }
        });
        messageInput.setEnabled(false);
        inputBar.addView(messageInput, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button send = UiKit.button(this, "전송", true);
        send.setOnClickListener(view -> sendMessage());
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sendParams.setMarginStart(UiKit.dp(this, 8));
        inputBar.addView(send, sendParams);
        UiKit.margin(inputBar, 0, 10, 0, 0);
        root.addView(inputBar);
        return root;
    }

    private void showServerMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, "미니맵");
        popup.getMenu().add(0, 2, 1, "조작");
        popup.getMenu().add(0, 3, 2, "서버 나가기");
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                showMiniMap();
                return true;
            }
            if (item.getItemId() == 2) {
                showControls();
                return true;
            }
            if (item.getItemId() == 3) {
                confirmDisconnectAndExit();
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void showPlayers(boolean value) {
        cancelPendingUiWork();
        stopMovementRepeat();
        stopHoldRepeats();
        showingPlayers = value;
        showingMiniMap = false;
        showingControls = false;
        updateMiniMapUiSubscription();
        chatTab.setBackground(UiKit.rounded(this,
                getColor(value ? R.color.surface_high : R.color.primary), 12));
        chatTab.setTextColor(getColor(value ? R.color.text_primary : R.color.background));
        playersTab.setBackground(UiKit.rounded(this,
                getColor(value ? R.color.primary : R.color.surface_high), 12));
        playersTab.setTextColor(getColor(value ? R.color.background : R.color.text_primary));
        inputBar.setVisibility(value ? View.GONE : View.VISIBLE);
        if (value) {
            hideCommandSuggestions();
        } else {
            scheduleSuggestionRequest();
        }
        renderContent();
    }

    private void showMiniMap() {
        cancelPendingUiWork();
        stopMovementRepeat();
        stopHoldRepeats();
        showingPlayers = false;
        showingMiniMap = true;
        showingControls = false;
        updateMiniMapUiSubscription();
        setMainTabsUnselected();
        inputBar.setVisibility(View.GONE);
        hideCommandSuggestions();
        renderContent();
    }

    private void showControls() {
        cancelPendingUiWork();
        stopMovementRepeat();
        stopHoldRepeats();
        showingPlayers = false;
        showingMiniMap = false;
        showingControls = true;
        updateMiniMapUiSubscription();
        setMainTabsUnselected();
        inputBar.setVisibility(View.GONE);
        hideCommandSuggestions();
        renderContent();
    }

    private void setMainTabsUnselected() {
        chatTab.setBackground(UiKit.rounded(this, getColor(R.color.surface_high), 12));
        chatTab.setTextColor(getColor(R.color.text_primary));
        playersTab.setBackground(UiKit.rounded(this, getColor(R.color.surface_high), 12));
        playersTab.setTextColor(getColor(R.color.text_primary));
    }

    private void updateMiniMapUiSubscription() {
        if (service != null && bound) {
            service.setMiniMapUiActive(this,
                    (showingMiniMap || showingControls) && uiVisible);
        }
    }

    private void renderContent() {
        contentRenderScheduled = false;
        content.removeCallbacks(renderContentOnFrame);
        releaseFirstPersonView();
        content.removeAllViews();
        miniMapView = null;
        hotbarView = null;
        hotbarItemNameText = null;
        vitalsView = null;
        if (showingControls) {
            content.setGravity(Gravity.TOP);
            renderControls();
        } else if (showingMiniMap) {
            content.setGravity(Gravity.TOP);
            renderMiniMap();
        } else if (showingPlayers) {
            content.setGravity(Gravity.TOP);
            renderPlayers();
        } else if (chats.isEmpty()) {
            content.setGravity(Gravity.CENTER_VERTICAL);
            TextView empty = UiKit.text(this,
                    "서버에 연결하면 이곳에 채팅이 표시됩니다.", 14, R.color.text_secondary);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, UiKit.dp(this, 32), 0, UiKit.dp(this, 32));
            content.addView(empty, UiKit.matchWrap());
        } else {
            content.setGravity(Gravity.BOTTOM);
            for (ChatLine line : chats) {
                addChatLine(line);
            }
            scheduleScrollToBottom();
        }
    }

    private void renderControls() {
        TextView title = UiKit.sectionTitle(this, "조작");
        title.setGravity(Gravity.CENTER);
        content.addView(title, UiKit.matchWrap());

        TextView viewTitle = UiKit.text(this,
                "현재 화면 · 경량 3D", 12, R.color.text_secondary);
        UiKit.margin(viewTitle, 0, 10, 0, 6);
        content.addView(viewTitle, UiKit.matchWrap());

        FrameLayout viewport = new FrameLayout(this);
        viewport.setBackground(UiKit.rounded(
                this, getColor(R.color.surface_high), 16));
        viewport.setClipToOutline(true);
        firstPersonView = new FirstPersonWorldView(this);
        firstPersonView.setContentDescription("플레이어가 바라보는 현재 3D 화면");
        firstPersonView.setOnLookChangeListener((yaw, pitch) -> {
            if (service != null && connected && showingControls) {
                service.lookPlayer(yaw, pitch);
            }
        });
        firstPersonView.setSnapshot(miniMapSnapshot);
        viewport.addView(firstPersonView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        TextView crosshair = UiKit.text(this, "+", 22, R.color.text_primary);
        crosshair.setGravity(Gravity.CENTER);
        crosshair.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams crosshairParams = new FrameLayout.LayoutParams(
                UiKit.dp(this, 38), UiKit.dp(this, 38), Gravity.CENTER);
        viewport.addView(crosshair, crosshairParams);

        TextView renderHint = UiKit.text(this,
                "화면 드래그: 시점 이동", 9, R.color.text_secondary);
        FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.TOP);
        hintParams.setMargins(UiKit.dp(this, 10), UiKit.dp(this, 8), 0, 0);
        viewport.addView(renderHint, hintParams);

        View interactionLayer = new View(this);
        interactionLayer.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        interactionLayer.setOnTouchListener((view, event) ->
                firstPersonView != null
                        && firstPersonView.onTouchEvent(event));
        viewport.addView(interactionLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams viewportParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 220));
        content.addView(viewport, viewportParams);
        if (uiVisible) {
            firstPersonView.onResume();
        }

        TextView guide = UiKit.text(this,
                "조이스틱은 시점을 유지한 채 이동합니다. 화면을 드래그해 시점을 돌릴 수 있습니다. "
                        + "좌·우클릭은 십자선의 대상을 향해 동작합니다. 점프를 두 번 누르면 비행을 전환합니다.",
                11, R.color.text_secondary);
        guide.setGravity(Gravity.CENTER);
        UiKit.margin(guide, 0, 8, 0, 8);
        content.addView(guide, UiKit.matchWrap());

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);

        MovementJoystickView joystick = new MovementJoystickView(this);
        joystick.setEnabled(connected);
        joystick.setOnMoveListener((x, z, active) -> {
            if (active) {
                startMovementRepeat(x, z);
            } else {
                stopMovementRepeat();
            }
        });
        LinearLayout.LayoutParams joystickParams = new LinearLayout.LayoutParams(
                0, UiKit.dp(this, 142), 1F);
        joystickParams.setMargins(0, 0, UiKit.dp(this, 12), 0);
        controls.addView(joystick, joystickParams);

        LinearLayout actionColumn = UiKit.vertical(this);
        actionColumn.setGravity(Gravity.CENTER);
        LinearLayout clickRow = new LinearLayout(this);
        Button leftClick = UiKit.button(this, "좌클릭", false);
        leftClick.setEnabled(connected);
        configureLeftClickButton(leftClick);
        clickRow.addView(leftClick, actionButtonParams(1F, 0, 4));
        Button rightClick = UiKit.button(this, "우클릭", false);
        rightClick.setEnabled(connected);
        rightClick.setOnClickListener(view -> {
            if (service != null && connected) service.rightClick();
        });
        clickRow.addView(rightClick, actionButtonParams(1F, 4, 0));
        actionColumn.addView(clickRow, UiKit.matchWrap());

        LinearLayout verticalRow = new LinearLayout(this);
        Button jump = UiKit.button(this,
                abilities.isFlying() ? "상승" : "점프", true);
        jump.setEnabled(connected);
        configureJumpButton(jump);
        verticalRow.addView(jump, actionButtonParams(1F, 0, 4));
        Button shift = UiKit.button(this,
                abilities.isFlying() ? "하강" : "쉬프트", false);
        shift.setEnabled(connected);
        configureShiftButton(shift);
        verticalRow.addView(shift, actionButtonParams(1F, 4, 0));
        actionColumn.addView(verticalRow, UiKit.matchWrap());

        if (abilities.canFly()) {
            TextView flight = UiKit.text(this,
                    abilities.isFlying() ? "비행 중" : "비행 가능",
                    10, abilities.isFlying() ? R.color.primary : R.color.text_secondary);
            flight.setGravity(Gravity.CENTER);
            actionColumn.addView(flight, UiKit.matchWrap());
        }
        controls.addView(actionColumn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.45F));
        content.addView(controls, UiKit.matchWrap());

        vitalsView = new PlayerVitalsBarView(this);
        vitalsView.setVitals(vitals);
        vitalsView.setVisibility(
                gameMode.showsVitals() ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams vitalsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        vitalsParams.setMargins(0, UiKit.dp(this, 8), 0, 0);
        content.addView(vitalsView, vitalsParams);

        hotbarView = new PlayerHotbarView(this);
        hotbarView.setEnabled(connected);
        hotbarView.setInventory(inventorySnapshot);
        hotbarView.setOnSlotSelectedListener(slot -> {
            showHotbarItemName(slot);
            if (service != null && connected) {
                inventorySnapshot = inventorySnapshot.withSelectedHotbarSlot(slot);
                hotbarView.setInventory(inventorySnapshot);
                service.selectHotbarSlot(slot);
            }
        });
        hotbarView.setOnInventoryRequestedListener(this::showPlayerInventory);
        hotbarView.setOnItemActionListener(
                new PlayerHotbarView.OnItemActionListener() {
                    @Override
                    public void onDropRequested(int slot) {
                        if (service == null || !connected) return;
                        inventorySnapshot = inventorySnapshot
                                .withSelectedHotbarSlot(slot)
                                .withDroppedHotbarItem(slot);
                        hotbarView.setInventory(inventorySnapshot);
                        service.dropHotbarItem(slot);
                    }

                    @Override
                    public void onEquipRequested(int slot) {
                        if (service == null || !connected) return;
                        inventorySnapshot = inventorySnapshot
                                .withSelectedHotbarSlot(slot);
                        hotbarView.setInventory(inventorySnapshot);
                        service.equipHotbarItem(slot);
                    }
                });
        LinearLayout.LayoutParams hotbarParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hotbarParams.setMargins(0, UiKit.dp(this, 2), 0, UiKit.dp(this, 4));
        content.addView(hotbarView, hotbarParams);

        hotbarItemNameText = UiKit.text(
                this, "", 11, R.color.text_primary);
        hotbarItemNameText.setGravity(Gravity.CENTER);
        hotbarItemNameText.setSingleLine(true);
        hotbarItemNameText.setMinHeight(UiKit.dp(this, 22));
        hotbarItemNameText.setShadowLayer(2F, 1F, 1F, 0xff202020);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nameParams.setMargins(0, 0, 0, UiKit.dp(this, 4));
        content.addView(hotbarItemNameText, nameParams);
    }

    private void showHotbarItemName(int slot) {
        if (hotbarItemNameText == null || slot < 0
                || slot >= inventorySnapshot.getHotbar().size()) return;
        InventorySlotView item = inventorySnapshot.getHotbar().get(slot);
        hotbarItemNameText.setText(item == null || item.isEmpty()
                ? "" : item.getDisplayName());
    }

    private void renderMiniMap() {
        TextView title = UiKit.sectionTitle(this, "미니맵 · 반경 2청크");
        title.setGravity(Gravity.CENTER);
        content.addView(title, UiKit.matchWrap());

        miniMapView = new MiniMapView(this);
        miniMapView.setContentDescription("주변 청크와 플레이어 위치 미니맵");
        miniMapView.setSnapshot(miniMapSnapshot);
        LinearLayout.LayoutParams mapParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 500));
        mapParams.setMargins(0, UiKit.dp(this, 10), 0, 0);
        content.addView(miniMapView, mapParams);
    }

    private void showBookDialog(BookView book) {
        dismissBookDialog();
        if (book.isWritable()) {
            showWritableBookDialog(book);
        } else {
            showWrittenBookDialog(book);
        }
    }

    private void showWritableBookDialog(BookView book) {
        showWritableBookDialog(book, book.getPages());
    }

    private void showWritableBookDialog(
            BookView book, List<String> initialPages) {
        dismissBookDialog();
        ArrayList<String> pages = new ArrayList<>(initialPages);
        if (pages.isEmpty()) pages.add("");
        int[] page = {0};
        boolean[] loadingPage = {false};

        LinearLayout screen = minecraftBookScreen();
        FrameLayout pageFrame = minecraftBookPage();
        screen.addView(pageFrame, minecraftBookPageParams());
        TextView pageIndicator = minecraftBookPageIndicator();
        pageFrame.addView(pageIndicator,
                minecraftBookFrameParams(114, 12, 36, 18));

        EditText editor = new EditText(this);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setTextColor(0xff1d1d1d);
        editor.setHintTextColor(0xff6d6456);
        editor.setTextSize(16F);
        editor.setHint("내용을 입력하세요");
        editor.setIncludeFontPadding(false);
        editor.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editor.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(BookView.MAX_PAGE_LENGTH)});
        editor.setPadding(0, 0, 0, 0);
        editor.setBackgroundColor(Color.TRANSPARENT);
        pageFrame.addView(editor,
                minecraftBookFrameParams(114, 124, 36, 32));

        ImageButton previous = minecraftBookPageButton(false);
        ImageButton next = minecraftBookPageButton(true);
        pageFrame.addView(previous,
                minecraftBookFrameParams(23, 13, 43, 159));
        pageFrame.addView(next,
                minecraftBookFrameParams(23, 13, 116, 159));

        Runnable renderPage = () -> {
            loadingPage[0] = true;
            String value = pages.get(page[0]);
            if (!TextUtils.equals(editor.getText(), value)) {
                editor.setText(value);
                editor.setSelection(editor.length());
            }
            loadingPage[0] = false;
            pageIndicator.setText(getString(
                    R.string.book_page_indicator,
                    page[0] + 1, pages.size()));
            previous.setVisibility(page[0] > 0
                    ? View.VISIBLE : View.INVISIBLE);
            next.setVisibility(page[0] < pages.size() - 1
                    || pages.size() < BookView.MAX_PAGES
                    ? View.VISIBLE : View.INVISIBLE);
        };
        editor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(
                    CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence text, int start, int before, int count) {
                if (!loadingPage[0]) {
                    pages.set(page[0], text.toString());
                }
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });
        previous.setOnClickListener(view -> {
            if (page[0] > 0) {
                page[0]--;
                renderPage.run();
            }
        });
        next.setOnClickListener(view -> {
            if (page[0] == pages.size() - 1
                    && pages.size() < BookView.MAX_PAGES) {
                pages.add("");
            }
            if (page[0] < pages.size() - 1) {
                page[0]++;
                renderPage.run();
            }
        });
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button sign = minecraftBookActionButton("서명");
        Button done = minecraftBookActionButton("완료");
        actions.addView(sign, minecraftBookActionParams(0, 3));
        actions.addView(done, minecraftBookActionParams(3, 0));
        screen.addView(actions, minecraftBookActionsParams());
        done.setOnClickListener(view -> {
            if (service != null && connected) {
                service.editBook(book.getInventorySlot(),
                        List.copyOf(pages), null);
            }
            dismissBookDialog();
        });
        sign.setOnClickListener(view ->
                showBookSigningDialog(book, List.copyOf(pages)));

        renderPage.run();
        showMinecraftBookWindow(screen);
    }

    private void showBookSigningDialog(
            BookView book, List<String> pages) {
        dismissBookDialog();
        LinearLayout screen = minecraftBookScreen();
        FrameLayout pageFrame = minecraftBookPage();
        screen.addView(pageFrame, minecraftBookPageParams());

        TextView heading = minecraftBookText("책 제목 입력", 16F);
        heading.setGravity(Gravity.CENTER);
        pageFrame.addView(heading,
                minecraftBookFrameParams(114, 14, 36, 34));
        EditText title = new EditText(this);
        title.setSingleLine(true);
        title.setHint("책 제목");
        title.setGravity(Gravity.CENTER);
        title.setTextColor(0xff1d1d1d);
        title.setHintTextColor(0xff6d6456);
        title.setTextSize(17F);
        title.setPadding(0, 0, 0, 0);
        title.setBackgroundColor(Color.TRANSPARENT);
        title.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(BookView.MAX_TITLE_LENGTH)});
        pageFrame.addView(title,
                minecraftBookFrameParams(114, 20, 36, 54));
        TextView warning = minecraftBookText(
                "주의! 서명하면 더 이상\n내용을 편집할 수 없습니다.", 14F);
        warning.setGravity(Gravity.CENTER);
        pageFrame.addView(warning,
                minecraftBookFrameParams(114, 46, 36, 92));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button sign = minecraftBookActionButton("서명");
        Button cancel = minecraftBookActionButton("취소");
        actions.addView(sign, minecraftBookActionParams(0, 3));
        actions.addView(cancel, minecraftBookActionParams(3, 0));
        screen.addView(actions, minecraftBookActionsParams());
        sign.setOnClickListener(view -> {
            String value = title.getText().toString().trim();
            if (value.isEmpty()) {
                title.setError("제목을 입력하세요");
                return;
            }
            if (service != null && connected) {
                service.editBook(book.getInventorySlot(), pages, value);
            }
            dismissBookDialog();
        });
        cancel.setOnClickListener(view ->
                showWritableBookDialog(book, pages));
        showMinecraftBookWindow(screen);
    }

    private void showWrittenBookDialog(BookView book) {
        dismissBookDialog();
        int[] page = {0};
        LinearLayout screen = minecraftBookScreen();
        FrameLayout pageFrame = minecraftBookPage();
        screen.addView(pageFrame, minecraftBookPageParams());
        TextView pageIndicator = minecraftBookPageIndicator();
        pageFrame.addView(pageIndicator,
                minecraftBookFrameParams(114, 12, 36, 18));
        TextView pageText = minecraftBookText("", 16F);
        pageText.setGravity(Gravity.TOP | Gravity.START);
        pageText.setTextIsSelectable(true);
        pageFrame.addView(pageText,
                minecraftBookFrameParams(114, 124, 36, 32));
        ImageButton previous = minecraftBookPageButton(false);
        ImageButton next = minecraftBookPageButton(true);
        pageFrame.addView(previous,
                minecraftBookFrameParams(23, 13, 43, 159));
        pageFrame.addView(next,
                minecraftBookFrameParams(23, 13, 116, 159));
        Runnable renderPage = () -> {
            pageText.setText(book.getPages().get(page[0]));
            pageIndicator.setText(getString(
                    R.string.book_page_indicator,
                    page[0] + 1, book.getPages().size()));
            previous.setVisibility(page[0] > 0
                    ? View.VISIBLE : View.INVISIBLE);
            next.setVisibility(page[0] < book.getPages().size() - 1
                    ? View.VISIBLE : View.INVISIBLE);
        };
        previous.setOnClickListener(view -> {
            if (page[0] > 0) {
                page[0]--;
                renderPage.run();
            }
        });
        next.setOnClickListener(view -> {
            if (page[0] < book.getPages().size() - 1) {
                page[0]++;
                renderPage.run();
            }
        });
        renderPage.run();
        Button done = minecraftBookActionButton("완료");
        done.setOnClickListener(view -> dismissBookDialog());
        LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(
                UiKit.dp(this, 200), UiKit.dp(this, 40));
        doneParams.gravity = Gravity.CENTER_HORIZONTAL;
        screen.addView(done, doneParams);
        showMinecraftBookWindow(screen);
    }

    private LinearLayout minecraftBookScreen() {
        LinearLayout body = UiKit.vertical(this);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(0, 0, 0, UiKit.dp(this, 8));
        return body;
    }

    private FrameLayout minecraftBookPage() {
        FrameLayout page = new FrameLayout(this);
        page.setBackgroundResource(R.drawable.minecraft_book);
        return page;
    }

    private LinearLayout.LayoutParams minecraftBookPageParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                UiKit.dp(this, 192 * MINECRAFT_BOOK_SCALE),
                UiKit.dp(this, 192 * MINECRAFT_BOOK_SCALE));
        params.gravity = Gravity.CENTER_HORIZONTAL;
        return params;
    }

    private FrameLayout.LayoutParams minecraftBookFrameParams(
            int width, int height, int left, int top) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                UiKit.dp(this, width * MINECRAFT_BOOK_SCALE),
                UiKit.dp(this, height * MINECRAFT_BOOK_SCALE));
        params.leftMargin = UiKit.dp(this, left * MINECRAFT_BOOK_SCALE);
        params.topMargin = UiKit.dp(this, top * MINECRAFT_BOOK_SCALE);
        return params;
    }

    private TextView minecraftBookPageIndicator() {
        TextView indicator = minecraftBookText("", 13F);
        indicator.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        return indicator;
    }

    private TextView minecraftBookText(String text, float sizeSp) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(0xff1d1d1d);
        view.setTextSize(sizeSp);
        view.setIncludeFontPadding(false);
        view.setPadding(0, 0, 0, 0);
        return view;
    }

    private ImageButton minecraftBookPageButton(boolean forward) {
        ImageButton button = new ImageButton(this);
        button.setPadding(0, 0, 0, 0);
        button.setScaleType(ImageView.ScaleType.FIT_XY);
        button.setBackgroundResource(forward
                ? R.drawable.minecraft_page_forward_background
                : R.drawable.minecraft_page_backward_background);
        button.setContentDescription(forward ? "다음 페이지" : "이전 페이지");
        return button;
    }

    private Button minecraftBookActionButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize(15F);
        button.setGravity(Gravity.CENTER);
        button.setPadding(0, 0, 0, 0);
        button.setShadowLayer(1F, 1F, 1F, 0xff3f3f3f);
        button.setBackgroundResource(R.drawable.minecraft_button_background);
        return button;
    }

    private LinearLayout.LayoutParams minecraftBookActionParams(
            int leftMargin, int rightMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, UiKit.dp(this, 40), 1F);
        params.setMargins(UiKit.dp(this, leftMargin), 0,
                UiKit.dp(this, rightMargin), 0);
        return params;
    }

    private LinearLayout.LayoutParams minecraftBookActionsParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                UiKit.dp(this, 200), UiKit.dp(this, 40));
        params.gravity = Gravity.CENTER_HORIZONTAL;
        params.setMargins(0, UiKit.dp(this, 4), 0, 0);
        return params;
    }

    private void showMinecraftBookWindow(LinearLayout screen) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(screen)
                .create();
        bookDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (bookDialog == dialog) bookDialog = null;
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
        }
    }

    private void dismissBookDialog() {
        AlertDialog dialog = bookDialog;
        bookDialog = null;
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
    }

    private void showPlayerInventory() {
        if (!connected) return;
        if (gameMode == PlayerGameModeView.CREATIVE) {
            showCreativeInventory();
            return;
        }
        showPlayerInventoryContents();
    }

    private void showPlayerInventoryContents() {
        dismissInventoryDialog(true);
        displayedContainerId = -1;
        displayedContainerLayout =
                MinecraftContainerLayout26_2.playerInventory();

        LinearLayout body = inventoryDialogBody();
        playerInventoryGridView = new MinecraftInventoryGridView(this);
        playerInventoryGridView.setScreenLayout(
                displayedContainerLayout, "제작");
        playerInventoryGridView.setItems(
                inventorySnapshot.getSlots(), 9);
        ArrayList<String> placeholders = new ArrayList<>();
        for (int slot = 0; slot < 46; slot++) placeholders.add("");
        placeholders.set(5, "container/slot/helmet.png");
        placeholders.set(6, "container/slot/chestplate.png");
        placeholders.set(7, "container/slot/leggings.png");
        placeholders.set(8, "container/slot/boots.png");
        playerInventoryGridView.setSlotPlaceholders(placeholders);
        configureInventoryGrid(playerInventoryGridView, 0);
        FrameLayout playerScreen = new FrameLayout(this);
        playerScreen.addView(playerInventoryGridView,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        MinecraftPlayerPreviewView previewView =
                new MinecraftPlayerPreviewView(
                this, skinHeadLoader);
        playerPreviewView = previewView;
        previewView.setPlayer(
                activePlayerView(), inventorySnapshot.getEquipmentSlots());
        playerScreen.addView(previewView);
        playerInventoryGridView.addOnLayoutChangeListener(
                (view, left, top, right, bottom,
                 oldLeft, oldTop, oldRight, oldBottom) -> {
                    float scale = Math.min(
                            playerInventoryGridView.getWidth() / 176F,
                            playerInventoryGridView.getHeight() / 166F);
                    FrameLayout.LayoutParams preview =
                            new FrameLayout.LayoutParams(
                                    Math.round(48F * scale),
                                    Math.round(64F * scale));
                    preview.leftMargin = playerInventoryGridView.getLeft()
                            + Math.round(23F * scale);
                    preview.topMargin = playerInventoryGridView.getTop()
                            + Math.round(8F * scale);
                    previewView.setLayoutParams(preview);
                });
        body.addView(playerScreen, UiKit.matchWrap());
        showInventoryDialog(null, body);
    }

    private PlayerView activePlayerView() {
        String activeName = service == null
                ? null : service.getActivePlayerName();
        if (activeName != null) {
            for (PlayerView player : players) {
                if (activeName.equalsIgnoreCase(player.getProfileName())
                        || activeName.equalsIgnoreCase(player.getName())) {
                    return player;
                }
            }
            return new PlayerView(
                    null, activeName, 0, null, true, activeName);
        }
        return players.isEmpty() ? null : players.get(0);
    }

    private void showCreativeInventory() {
        dismissInventoryDialog(true);
        displayedContainerId = -1;
        LinearLayout body = inventoryDialogBody();
        playerInventoryGridView = new MinecraftInventoryGridView(this);
        creativeScreen = new FrameLayout(this);
        creativeScreen.addView(playerInventoryGridView,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        creativeSearchInput = new EditText(this);
        creativeSearchInput.setSingleLine(true);
        creativeSearchInput.setText(creativeSearchQuery);
        creativeSearchInput.setTextColor(0xff404040);
        creativeSearchInput.setHintTextColor(0xff707070);
        creativeSearchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10F);
        creativeSearchInput.setGravity(Gravity.CENTER_VERTICAL);
        creativeSearchInput.setPadding(0, 0, 0, 0);
        creativeSearchInput.setMinHeight(0);
        creativeSearchInput.setBackgroundColor(Color.TRANSPARENT);
        creativeSearchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        creativeSearchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        creativeSearchInput.setVisibility(
                selectedCreativeTab == CreativeInventoryCatalog26_2.SEARCH
                        ? View.VISIBLE : View.GONE);
        creativeSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(
                    CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(
                    CharSequence value, int start, int before, int count) {
                creativeSearchQuery = value == null ? "" : value.toString();
                creativePageStart = 0;
                clearInventorySelection();
                updateCreativeInventory();
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        creativeScreen.addView(creativeSearchInput,
                new FrameLayout.LayoutParams(1, 1));
        playerPreviewView = new MinecraftPlayerPreviewView(
                this, skinHeadLoader);
        playerPreviewView.setPlayer(
                activePlayerView(), inventorySnapshot.getEquipmentSlots());
        playerPreviewView.setVisibility(View.GONE);
        creativeScreen.addView(playerPreviewView,
                new FrameLayout.LayoutParams(1, 1));
        playerInventoryGridView.addOnLayoutChangeListener(
                (view, left, top, right, bottom,
                 oldLeft, oldTop, oldRight, oldBottom) ->
                        positionCreativeOverlays());
        body.addView(creativeScreen, UiKit.matchWrap());

        LinearLayout paging = new LinearLayout(this);
        paging.setOrientation(LinearLayout.HORIZONTAL);
        paging.setGravity(Gravity.CENTER);
        Button previous = minecraftBookActionButton("이전");
        creativePageText = UiKit.text(this, "", 12,
                R.color.text_primary);
        creativePageText.setGravity(Gravity.CENTER);
        Button next = minecraftBookActionButton("다음");
        previous.setOnClickListener(view -> {
            creativePageStart = Math.max(0, creativePageStart - 45);
            updateCreativeInventory();
        });
        next.setOnClickListener(view -> {
            int lastStart = Math.max(0,
                    (CreativeInventoryCatalog26_2.size() - 1) / 45 * 45);
            creativePageStart = Math.min(lastStart,
                    creativePageStart + 45);
            updateCreativeInventory();
        });
        paging.addView(previous, new LinearLayout.LayoutParams(
                0, UiKit.dp(this, 38), 1F));
        paging.addView(creativePageText, new LinearLayout.LayoutParams(
                UiKit.dp(this, 74), UiKit.dp(this, 38)));
        paging.addView(next, new LinearLayout.LayoutParams(
                0, UiKit.dp(this, 38), 1F));
        paging.setVisibility(View.GONE);
        body.addView(paging, UiKit.matchWrap());
        updateCreativeInventory();
        showInventoryDialog(null, body);
    }

    private void updateCreativeInventory() {
        if (playerInventoryGridView == null) return;
        if (selectedCreativeTab == CreativeInventoryCatalog26_2.INVENTORY) {
            updateCreativePlayerInventoryTab();
            return;
        }
        if (playerPreviewView != null) {
            playerPreviewView.setVisibility(View.GONE);
        }
        boolean searchTab = selectedCreativeTab
                == CreativeInventoryCatalog26_2.SEARCH;
        String activeQuery = searchTab ? creativeSearchQuery : "";
        int total = selectedCreativeTab
                == CreativeInventoryCatalog26_2.HOTBAR
                ? inventorySnapshot.getHotbar().size()
                : CreativeInventoryCatalog26_2.filteredSize(
                selectedCreativeTab, activeQuery);
        int rows = (total + 8) / 9;
        int maximumFirstRow = Math.max(0, rows - 5);
        int lastStart = maximumFirstRow * 9;
        creativePageStart = Math.max(0,
                Math.min(creativePageStart, lastStart));
        List<InventorySlotView> palette;
        if (selectedCreativeTab == CreativeInventoryCatalog26_2.HOTBAR) {
            ArrayList<InventorySlotView> hotbarPalette = new ArrayList<>();
            int index = 0;
            for (InventorySlotView item : inventorySnapshot.getHotbar()) {
                if (item != null && !item.isEmpty()) {
                    hotbarPalette.add(item.asCreativeDisplay(
                            CreativeInventoryCatalog26_2.DISPLAY_SLOT_BASE
                                    + 5_000 + index));
                }
                index++;
            }
            palette = List.copyOf(hotbarPalette);
        } else {
            palette = CreativeInventoryCatalog26_2.page(
                    selectedCreativeTab, activeQuery,
                    creativePageStart, 45);
        }
        ArrayList<InventorySlotView> visible = new ArrayList<>(
                palette.size() + 9);
        visible.addAll(palette);
        visible.addAll(inventorySnapshot.getHotbar());
        List<Integer> displaySlots = palette.stream()
                .map(InventorySlotView::getSlot).toList();
        displayedContainerLayout =
                MinecraftContainerLayout26_2.creativeItems(
                        displaySlots, searchTab);
        // Queue visible item models before the decorative tab icons so the
        // inventory never sits empty while its chrome is downloading.
        playerInventoryGridView.setItems(visible, 9);
        playerInventoryGridView.setScreenLayout(
                displayedContainerLayout,
                CreativeInventoryCatalog26_2.title(selectedCreativeTab));
        playerInventoryGridView.setItems(visible, 9);
        playerInventoryGridView.setSlotPlaceholders(List.of());
        playerInventoryGridView.setEnabled(connected);
        playerInventoryGridView.setCreativeTab(selectedCreativeTab, tab -> {
            showInventoryHint(CreativeInventoryCatalog26_2.title(tab));
            if (tab == selectedCreativeTab) return;
            clearInventorySelection();
            selectedCreativeTab = tab;
            creativePageStart = 0;
            if (creativeSearchInput != null) {
                creativeSearchInput.setVisibility(
                        tab == CreativeInventoryCatalog26_2.SEARCH
                                ? View.VISIBLE : View.GONE);
            }
            updateCreativeInventory();
        });
        playerInventoryGridView.setCreativeScroll(
                maximumFirstRow == 0 ? 0F
                        : (creativePageStart / 9F) / maximumFirstRow,
                maximumFirstRow > 0,
                fraction -> {
                    int row = Math.round(fraction * maximumFirstRow);
                    int next = row * 9;
                    if (next != creativePageStart) {
                        creativePageStart = next;
                        updateCreativeInventory();
                    }
                });
        playerInventoryGridView.setOnSlotClickListener(item -> {
            showInventoryItemName(item);
            if (item == null || service == null || !connected) return;
            if (CreativeInventoryCatalog26_2.isDisplaySlot(
                    item.getSlot())) {
                if (selectedCreativeItem != null) {
                    clearInventorySelection();
                    showInventoryHint("아이템 이동 취소");
                    return;
                }
                if (item.isEmpty()) return;
                clearInventorySelection();
                selectedCreativeItem = item;
                updateInventorySelection();
                showInventoryHint(item.getDisplayName()
                        + " · 놓을 단축바 칸 선택");
                return;
            }
            if (selectedCreativeItem != null) {
                if (isPlayerHotbarSlot(item.getSlot())) {
                    InventorySlotView selected = selectedCreativeItem;
                    int hotbarSlot = item.getSlot()
                            - PlayerInventorySnapshot.HOTBAR_START;
                    clearInventorySelection();
                    service.placeCreativeItem(selected, hotbarSlot);
                    showInventoryHint(selected.getDisplayName());
                } else {
                    clearInventorySelection();
                    showInventoryHint("아이템 이동 취소");
                }
                return;
            }
            handleInventorySlotTap(0, item);
        });
        int currentPage = total == 0 ? 0 : creativePageStart / 45 + 1;
        int pages = total == 0 ? 0 : (total + 44) / 45;
        if (creativePageText != null) {
            creativePageText.setText(currentPage + "/" + pages);
        }
    }

    private void updateCreativePlayerInventoryTab() {
        displayedContainerLayout =
                MinecraftContainerLayout26_2.creativeInventory();
        ArrayList<InventorySlotView> visible = new ArrayList<>(
                inventorySnapshot.getSlots());
        visible.add(InventorySlotView.empty(
                MinecraftContainerLayout26_2.CREATIVE_DESTROY_SLOT));
        playerInventoryGridView.setItems(visible, 9);
        playerInventoryGridView.setScreenLayout(
                displayedContainerLayout, "");
        ArrayList<String> placeholders = new ArrayList<>();
        for (int slot = 0; slot < 46; slot++) placeholders.add("");
        placeholders.set(5, "container/slot/helmet.png");
        placeholders.set(6, "container/slot/chestplate.png");
        placeholders.set(7, "container/slot/leggings.png");
        placeholders.set(8, "container/slot/boots.png");
        playerInventoryGridView.setSlotPlaceholders(placeholders);
        configureInventoryGrid(playerInventoryGridView, 0);
        playerInventoryGridView.setOnSlotClickListener(slot -> {
            if (slot != null && slot.getSlot()
                    == MinecraftContainerLayout26_2.CREATIVE_DESTROY_SLOT) {
                int source = selectedInventoryContainerId == 0
                        ? selectedInventorySlot : -1;
                clearInventorySelection();
                if (source >= 5 && source <= 45
                        && service != null && connected) {
                    service.deleteCreativeInventoryItem(source);
                    showInventoryHint("아이템을 삭제했습니다.");
                }
                return;
            }
            showInventoryItemName(slot);
            handleInventorySlotTap(0, slot);
        });
        playerInventoryGridView.setCreativeTab(selectedCreativeTab, tab -> {
            showInventoryHint(CreativeInventoryCatalog26_2.title(tab));
            if (tab == selectedCreativeTab) return;
            clearInventorySelection();
            selectedCreativeTab = tab;
            creativePageStart = 0;
            if (creativeSearchInput != null) {
                creativeSearchInput.setVisibility(
                        tab == CreativeInventoryCatalog26_2.SEARCH
                                ? View.VISIBLE : View.GONE);
            }
            updateCreativeInventory();
        });
        playerInventoryGridView.setCreativeScroll(0F, false, null);
        if (creativeSearchInput != null) {
            creativeSearchInput.setVisibility(View.GONE);
        }
        if (playerPreviewView != null) {
            playerPreviewView.setPlayer(
                    activePlayerView(),
                    inventorySnapshot.getEquipmentSlots());
            playerPreviewView.setVisibility(View.VISIBLE);
        }
        if (creativePageText != null) creativePageText.setText("");
        positionCreativeOverlays();
    }

    private void positionCreativeOverlays() {
        FrameLayout parent = creativeScreen;
        MinecraftInventoryGridView grid = playerInventoryGridView;
        if (parent == null || grid == null
                || grid.getWidth() <= 0 || grid.getHeight() <= 0) return;
        if (creativeSearchInput != null) {
            positionCreativeSearchField(
                    parent, grid, creativeSearchInput);
        }
        if (playerPreviewView == null) return;
        float scale = Math.min(grid.getWidth() / 195F,
                grid.getHeight() / 200F);
        float originX = (grid.getWidth() - 195F * scale) / 2F;
        float originY = (grid.getHeight() - 200F * scale) / 2F;
        FrameLayout.LayoutParams preview = new FrameLayout.LayoutParams(
                Math.max(1, Math.round(32F * scale)),
                Math.max(1, Math.round(43F * scale)));
        preview.leftMargin = Math.round(originX + 73F * scale);
        preview.topMargin = Math.round(originY + 38F * scale);
        playerPreviewView.setLayoutParams(preview);
        if (playerPreviewView.getVisibility() == View.VISIBLE) {
            playerPreviewView.bringToFront();
        }
    }

    private static void positionCreativeSearchField(
            FrameLayout parent, MinecraftInventoryGridView grid,
            EditText search) {
        if (grid.getWidth() <= 0 || grid.getHeight() <= 0) return;
        float scale = Math.min(grid.getWidth() / 195F,
                grid.getHeight() / 200F);
        float originX = (grid.getWidth() - 195F * scale) / 2F;
        float originY = (grid.getHeight() - 200F * scale) / 2F;
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                Math.max(1, Math.round(89F * scale)),
                Math.max(1, Math.round(13F * scale)));
        params.leftMargin = Math.round(originX + 81F * scale);
        params.topMargin = Math.round(originY + 36F * scale);
        search.setLayoutParams(params);
        search.bringToFront();
        parent.requestLayout();
    }

    private void showContainerInventory(
            ContainerInventorySnapshot snapshot) {
        if (snapshot == null || !snapshot.isOpen()) return;
        if (inventoryDialog != null
                && inventoryDialog.isShowing()
                && displayedContainerId == snapshot.getContainerId()) {
            if (containerGridView != null) {
                updateContainerGrids(snapshot);
            }
            updateAnvilName(snapshot);
            updateAnvilCost(snapshot);
            if (furnaceProgressView != null) {
                furnaceProgressView.setSnapshot(snapshot);
            }
            if (cartographyPreviewView != null) {
                cartographyPreviewView.setSnapshot(snapshot);
            }
            updatePlayerInventoryGrids();
            return;
        }

        dismissInventoryDialog(true);
        displayedContainerId = snapshot.getContainerId();
        displayedContainerLayout =
                MinecraftContainerLayout26_2.forContainer(
                        snapshot.getMenuType(), snapshot.getSlots().size());
        LinearLayout body = inventoryDialogBody();
        FrameLayout screenPanel = new FrameLayout(this);
        containerGridView = new MinecraftInventoryGridView(this);
        containerGridView.setScreenLayout(
                displayedContainerLayout, snapshot.getTitle());
        configureContainerScreenGrid(containerGridView, snapshot);
        screenPanel.addView(containerGridView,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        if (snapshot.isAnvil()) {
            addAnvilScreenOverlays(screenPanel, containerGridView, snapshot);
        }
        if (isFurnaceMenu(snapshot.getMenuType())) {
            furnaceProgressView = new MinecraftFurnaceProgressView(this);
            furnaceProgressView.setSnapshot(snapshot);
            screenPanel.addView(furnaceProgressView,
                    new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if ("CARTOGRAPHY".equals(snapshot.getMenuType())) {
            cartographyPreviewView =
                    new MinecraftCartographyPreviewView(this);
            cartographyPreviewView.setSnapshot(snapshot);
            screenPanel.addView(cartographyPreviewView,
                    new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
        }
        body.addView(screenPanel, UiKit.matchWrap());
        updateContainerGrids(snapshot);
        showInventoryDialog(null, body);
    }

    private void configureContainerScreenGrid(
            MinecraftInventoryGridView grid,
            ContainerInventorySnapshot snapshot) {
        configureInventoryGrid(grid, snapshot.getContainerId());
        ArrayList<String> placeholders = new ArrayList<>();
        int visibleSlots = snapshot.getSlots().size()
                + snapshot.getPlayerSlots().size();
        for (int slot = 0; slot < visibleSlots; slot++) {
            placeholders.add("");
        }
        if ("SMITHING".equals(snapshot.getMenuType())
                && placeholders.size() >= 3) {
            placeholders.set(0,
                    "container/slot/smithing_template_armor_trim.png");
            placeholders.set(1, "container/slot/chestplate.png");
            placeholders.set(2, "container/slot/ingot.png");
        } else if ("LOOM".equals(snapshot.getMenuType())
                && placeholders.size() >= 3) {
            placeholders.set(0, "container/slot/banner.png");
            placeholders.set(1, "container/slot/dye.png");
            placeholders.set(2, "container/slot/banner_pattern.png");
        }
        grid.setSlotPlaceholders(placeholders);
        if ("LOOM".equals(snapshot.getMenuType())) {
            configureLoomPatterns(grid, snapshot);
        }
        if (snapshot.isCraftingTable()) {
            grid.setOnSlotClickListener(slot -> {
                showInventoryItemName(slot);
                if (slot != null && slot.getSlot() == 0
                        && !slot.isEmpty() && service != null && connected) {
                    clearInventorySelection();
                    service.craftInventoryItemOnce(
                            snapshot.getContainerId(), 0);
                } else {
                    handleInventorySlotTap(snapshot.getContainerId(), slot);
                }
            });
            grid.setOnSlotHoldRepeatListener(
                    1_000L, 500L, 0, slot -> {
                        if (service != null && connected
                                && slot != null && !slot.isEmpty()) {
                            service.craftInventoryItemOnce(
                                    snapshot.getContainerId(), 0);
                        }
                    });
        } else if ("STONECUTTER".equals(snapshot.getMenuType())) {
            grid.setOnSlotClickListener(slot -> {
                showInventoryItemName(slot);
                if (slot != null && slot.getSlot()
                        >= StonecutterRecipeChoice.DISPLAY_SLOT_BASE) {
                    int buttonId = slot.getSlot()
                            - StonecutterRecipeChoice.DISPLAY_SLOT_BASE;
                    if (service != null && connected) {
                        service.selectStonecutterRecipe(
                                snapshot.getContainerId(), buttonId);
                    }
                } else {
                    handleInventorySlotTap(
                            snapshot.getContainerId(), slot);
                }
            });
        } else if (snapshot.isAnvil()) {
            grid.setOnSlotClickListener(slot -> {
                showInventoryItemName(slot);
                if (slot != null && slot.getSlot() == 2
                        && !slot.isEmpty() && service != null && connected) {
                    clearInventorySelection();
                    service.quickMoveInventoryItem(
                            snapshot.getContainerId(), 2);
                } else {
                    handleInventorySlotTap(snapshot.getContainerId(), slot);
                }
            });
        }
    }

    private void addAnvilScreenOverlays(
            FrameLayout panel, MinecraftInventoryGridView screen,
            ContainerInventorySnapshot snapshot) {
        MinecraftGuiSpriteView nameField = new MinecraftGuiSpriteView(
                this, "container/anvil/text_field.png");
        panel.addView(nameField);
        anvilNameInput = new EditText(this);
        anvilNameInput.setSingleLine(true);
        anvilNameInput.setSelectAllOnFocus(true);
        anvilNameInput.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(50)});
        anvilNameInput.setText(snapshot.getAnvilItemName());
        anvilNameInput.setTextColor(0xff404040);
        anvilNameInput.setHintTextColor(0xff777777);
        anvilNameInput.setHint("이름");
        anvilNameInput.setBackgroundColor(Color.TRANSPARENT);
        anvilNameInput.setPadding(0, 0, 0, 0);
        anvilNameInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(
                    CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence text, int start, int before, int count) {
                if (service != null && connected
                        && displayedContainerId
                        == snapshot.getContainerId()) {
                    service.renameAnvilItem(
                            snapshot.getContainerId(), text.toString());
                }
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });
        panel.addView(anvilNameInput);

        anvilCostText = UiKit.text(this, "", 10,
                R.color.text_secondary);
        anvilCostText.setGravity(Gravity.CENTER);
        panel.addView(anvilCostText);
        updateAnvilCost(snapshot);

        screen.addOnLayoutChangeListener((view, left, top, right, bottom,
                                          oldLeft, oldTop, oldRight, oldBottom) -> {
            float scale = screen.getWidth() / 176F;
            FrameLayout.LayoutParams name = new FrameLayout.LayoutParams(
                    Math.round(103F * scale),
                    Math.round(14F * scale));
            name.leftMargin = screen.getLeft() + Math.round(62F * scale);
            name.topMargin = screen.getTop() + Math.round(22F * scale);
            anvilNameInput.setTextSize(
                    TypedValue.COMPLEX_UNIT_PX, 8F * scale);
            anvilNameInput.setLayoutParams(name);
            FrameLayout.LayoutParams field = new FrameLayout.LayoutParams(
                    Math.round(110F * scale),
                    Math.round(16F * scale));
            field.leftMargin = screen.getLeft() + Math.round(59F * scale);
            field.topMargin = screen.getTop() + Math.round(20F * scale);
            nameField.setLayoutParams(field);

            FrameLayout.LayoutParams cost = new FrameLayout.LayoutParams(
                    Math.round(76F * scale),
                    Math.round(12F * scale));
            cost.leftMargin = screen.getLeft() + Math.round(93F * scale);
            cost.topMargin = screen.getTop() + Math.round(66F * scale);
            anvilCostText.setTextSize(
                    TypedValue.COMPLEX_UNIT_PX, 7F * scale);
            anvilCostText.setLayoutParams(cost);
        });
    }

    private LinearLayout inventoryDialogBody() {
        LinearLayout body = UiKit.vertical(this);
        int padding = UiKit.dp(this, 4);
        body.setPadding(padding, padding, padding, padding);
        return body;
    }

    private void showInventoryDialog(
            String title, LinearLayout body) {
        inventoryHintText = UiKit.text(
                this, "", 12, R.color.text_primary);
        inventoryHintText.setGravity(Gravity.CENTER);
        inventoryHintText.setSingleLine(true);
        inventoryHintText.setMinHeight(UiKit.dp(this, 28));
        inventoryHintText.setShadowLayer(2F, 1F, 1F, 0xff202020);
        body.addView(inventoryHintText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setView(scrollView)
                .setPositiveButton("닫기", null);
        if (title != null && !title.isBlank()) builder.setTitle(title);
        AlertDialog dialog = builder.create();
        inventoryDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            // A creative-tab switch can show the replacement dialog before
            // the old window dispatches its dismiss callback. Never let the
            // stale callback clear the replacement screen's view references.
            if (inventoryDialog != dialog) return;
            int containerId = displayedContainerId;
            boolean closeServerContainer =
                    containerId >= 0
                            && !suppressContainerCloseOnDismiss;
            inventoryDialog = null;
            inventoryHintText = null;
            containerGridView = null;
            anvilSecondInputGridView = null;
            craftingResultGridView = null;
            anvilNameInput = null;
            anvilCostText = null;
            playerInventoryGridView = null;
            equipmentGridView = null;
            playerPreviewView = null;
            creativeScreen = null;
            creativeSearchInput = null;
            creativePageText = null;
            furnaceProgressView = null;
            cartographyPreviewView = null;
            displayedContainerId = -1;
            displayedContainerLayout = null;
            selectedInventoryContainerId = -1;
            selectedInventorySlot = -1;
            selectedInventoryAmount = -1;
            selectedInventoryTotal = -1;
            selectedCreativeItem = null;
            suppressContainerCloseOnDismiss = false;
            if (closeServerContainer
                    && service != null && connected) {
                service.closeContainer(containerId);
            }
        });
        dialog.show();
    }

    private void dismissInventoryDialog(boolean fromServer) {
        AlertDialog dialog = inventoryDialog;
        if (dialog == null) return;
        suppressContainerCloseOnDismiss = fromServer;
        dialog.dismiss();
    }

    private void updatePlayerInventoryGrids() {
        if (gameMode == PlayerGameModeView.CREATIVE
                && displayedContainerId < 0
                && inventoryDialog != null
                && inventoryDialog.isShowing()) {
            updateCreativeInventory();
            return;
        }
        if (playerInventoryGridView != null) {
            List<InventorySlotView> playerSlots = displayedContainerId >= 0
                    && containerSnapshot.isOpen()
                    && displayedContainerId
                    == containerSnapshot.getContainerId()
                    ? containerSnapshot.getPlayerSlots()
                    : inventorySnapshot.getSlots();
            playerInventoryGridView.setItems(playerSlots, 9);
        }
        if (equipmentGridView != null) {
            equipmentGridView.setItems(
                    inventorySnapshot.getEquipmentSlots(), 5);
        }
        if (playerPreviewView != null) {
            playerPreviewView.setPlayer(
                    activePlayerView(),
                    inventorySnapshot.getEquipmentSlots());
        }
    }

    private void updateContainerGrids(
            ContainerInventorySnapshot snapshot) {
        List<InventorySlotView> slots = snapshot.getSlots();
        if (displayedContainerLayout != null && containerGridView != null) {
            ArrayList<InventorySlotView> visible = new ArrayList<>(
                    slots.size() + snapshot.getPlayerSlots().size());
            visible.addAll(slots);
            if ("STONECUTTER".equals(snapshot.getMenuType())) {
                for (StonecutterRecipeChoice choice
                        : snapshot.getStonecutterChoices()) {
                    visible.add(choice.output());
                }
            }
            visible.addAll(snapshot.getPlayerSlots());
            containerGridView.setItems(visible, 9);
            if ("LOOM".equals(snapshot.getMenuType())) {
                configureLoomPatterns(containerGridView, snapshot);
            }
        } else if (snapshot.isAnvil()) {
            containerGridView.setItems(slots.isEmpty()
                    ? List.of() : List.of(slots.get(0)), 1);
            if (anvilSecondInputGridView != null) {
                anvilSecondInputGridView.setItems(slots.size() < 2
                        ? List.of() : List.of(slots.get(1)), 1);
            }
            if (craftingResultGridView != null) {
                craftingResultGridView.setItems(slots.size() < 3
                        ? List.of() : List.of(slots.get(2)), 1);
            }
        } else if (snapshot.isCraftingTable()) {
            List<InventorySlotView> inputs = slots.size() <= 1
                    ? List.of() : List.copyOf(slots.subList(
                    1, Math.min(10, slots.size())));
            containerGridView.setItems(inputs, 3);
            if (craftingResultGridView != null) {
                craftingResultGridView.setItems(slots.isEmpty()
                        ? List.of() : List.of(slots.get(0)), 1);
            }
        } else {
            containerGridView.setItems(slots, snapshot.getColumns());
        }
        updateInventorySelection();
        if (furnaceProgressView != null) {
            furnaceProgressView.setSnapshot(snapshot);
        }
        if (cartographyPreviewView != null) {
            cartographyPreviewView.setSnapshot(snapshot);
        }
    }

    private void configureLoomPatterns(
            MinecraftInventoryGridView grid,
            ContainerInventorySnapshot snapshot) {
        List<InventorySlotView> slots = snapshot.getSlots();
        String banner = slots.isEmpty() || slots.get(0) == null
                ? "" : slots.get(0).getIdentifier();
        String dye = slots.size() < 2 || slots.get(1) == null
                ? "" : slots.get(1).getIdentifier();
        grid.setLoomPatterns(
                snapshot.getLoomPatternChoices(),
                banner,
                dye,
                snapshot.getProperty(0),
                buttonId -> {
                    if (service != null && connected) {
                        service.selectLoomPattern(
                                snapshot.getContainerId(), buttonId);
                    }
                });
    }

    private static boolean isFurnaceMenu(String type) {
        return "FURNACE".equals(type)
                || "SMOKER".equals(type)
                || "BLAST_FURNACE".equals(type);
    }

    private LinearLayout.LayoutParams anvilSlotParams() {
        return new LinearLayout.LayoutParams(
                UiKit.dp(this, 58), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams anvilOperatorParams() {
        return new LinearLayout.LayoutParams(
                UiKit.dp(this, 34), ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private TextView anvilOperator(String text) {
        TextView operator = UiKit.text(
                this, text, 22, R.color.text_secondary);
        operator.setGravity(Gravity.CENTER);
        return operator;
    }

    private void updateAnvilName(ContainerInventorySnapshot snapshot) {
        if (anvilNameInput == null || snapshot == null
                || !snapshot.isAnvil() || anvilNameInput.hasFocus()) {
            return;
        }
        String name = snapshot.getAnvilItemName();
        if (!TextUtils.equals(anvilNameInput.getText(), name)) {
            anvilNameInput.setText(name);
        }
    }

    private void updateAnvilCost(ContainerInventorySnapshot snapshot) {
        if (anvilCostText == null || snapshot == null
                || !snapshot.isAnvil()) {
            return;
        }
        int cost = snapshot.getAnvilCost();
        if (cost < 0) {
            anvilCostText.setVisibility(View.INVISIBLE);
            return;
        }
        anvilCostText.setVisibility(View.VISIBLE);
        anvilCostText.setText(getString(
                R.string.anvil_enchantment_cost, cost));
        boolean affordable = gameMode == PlayerGameModeView.CREATIVE
                || snapshot.canAffordAnvilCost();
        anvilCostText.setTextColor(getColor(
                affordable ? R.color.primary : R.color.danger));
    }

    private void configureInventoryGrid(
            MinecraftInventoryGridView grid, int containerId) {
        grid.setEnabled(connected);
        grid.setOnSlotClickListener(slot -> {
            showInventoryItemName(slot);
            handleInventorySlotTap(containerId, slot);
        });
        grid.setOnSlotDoubleClickListener(slot -> {
            showInventoryItemName(slot);
            if (!connected || service == null || slot == null
                    || !slot.isPlayerWearable()) {
                return;
            }
            clearInventorySelection();
            service.equipInventoryItem(containerId, slot.getSlot());
        });
        grid.setOnSlotQuantitySelectedListener((slot, amount) -> {
            showInventoryItemName(slot);
            if (slot == null || slot.isEmpty()) return;
            selectedInventoryContainerId = containerId;
            selectedInventorySlot = slot.getSlot();
            selectedInventoryAmount = Math.max(
                    1, Math.min(amount, slot.getAmount()));
            selectedInventoryTotal = slot.getAmount();
            updateInventorySelection();
        });
        grid.setSelectedSlot(containerId == selectedInventoryContainerId
                ? selectedInventorySlot : -1);
    }

    private void showInventoryItemName(InventorySlotView slot) {
        showInventoryHint(slot == null || slot.isEmpty()
                ? "" : slot.getDisplayName());
    }

    private void showInventoryHint(String value) {
        if (inventoryHintText != null) {
            inventoryHintText.setText(value == null ? "" : value);
        }
    }

    private void handleInventorySlotTap(
            int containerId, InventorySlotView slot) {
        if (!connected || service == null || slot == null) return;
        if (selectedInventorySlot < 0
                || selectedInventoryContainerId != containerId) {
            if (slot.isEmpty()) return;
            selectedInventoryContainerId = containerId;
            selectedInventorySlot = slot.getSlot();
            selectedInventoryAmount = slot.getAmount();
            selectedInventoryTotal = -1;
            updateInventorySelection();
            return;
        }
        if (selectedInventorySlot == slot.getSlot()) {
            clearInventorySelection();
            return;
        }
        int source = selectedInventorySlot;
        int amount = selectedInventoryAmount;
        InventorySlotView sourceItem = inventoryItemAt(
                containerId, source);
        if (containerId > 0
                && sourceItem != null
                && !ContainerSlotRules26_2.accepts(
                        containerSnapshot, slot.getSlot(),
                        sourceItem.getIdentifier())) {
            clearInventorySelection();
            return;
        }
        clearInventorySelection();
        if (amount > 0) {
            service.moveInventoryItemAmount(
                    containerId, source, slot.getSlot(), amount);
        } else {
            service.moveInventoryItem(containerId, source, slot.getSlot());
        }
    }

    private InventorySlotView inventoryItemAt(
            int containerId, int slot) {
        List<InventorySlotView> candidates;
        if (containerId > 0 && containerSnapshot.isOpen()
                && containerSnapshot.getContainerId() == containerId) {
            ArrayList<InventorySlotView> all = new ArrayList<>(
                    containerSnapshot.getSlots());
            all.addAll(containerSnapshot.getPlayerSlots());
            candidates = all;
        } else {
            candidates = inventorySnapshot.getSlots();
        }
        for (InventorySlotView item : candidates) {
            if (item != null && item.getSlot() == slot) return item;
        }
        return null;
    }

    private void clearInventorySelection() {
        selectedInventoryContainerId = -1;
        selectedInventorySlot = -1;
        selectedInventoryAmount = -1;
        selectedInventoryTotal = -1;
        selectedCreativeItem = null;
        updateInventorySelection();
    }

    private void updateInventorySelection() {
        int selected = selectedCreativeItem == null
                ? selectedInventorySlot : selectedCreativeItem.getSlot();
        if (containerGridView != null) {
            containerGridView.setSelectedSlot(selected);
            containerGridView.setSelectedQuantity(selected,
                    selectedInventoryAmount, selectedInventoryTotal);
        }
        if (craftingResultGridView != null) {
            craftingResultGridView.setSelectedSlot(selected);
            craftingResultGridView.setSelectedQuantity(selected,
                    selectedInventoryAmount, selectedInventoryTotal);
        }
        if (anvilSecondInputGridView != null) {
            anvilSecondInputGridView.setSelectedSlot(selected);
            anvilSecondInputGridView.setSelectedQuantity(selected,
                    selectedInventoryAmount, selectedInventoryTotal);
        }
        if (playerInventoryGridView != null) {
            playerInventoryGridView.setSelectedSlot(selected);
            playerInventoryGridView.setSelectedQuantity(selected,
                    selectedInventoryAmount, selectedInventoryTotal);
        }
        if (equipmentGridView != null) {
            equipmentGridView.setSelectedSlot(selected);
            equipmentGridView.setSelectedQuantity(selected,
                    selectedInventoryAmount, selectedInventoryTotal);
        }
    }

    private static boolean isPlayerHotbarSlot(int slot) {
        return slot >= PlayerInventorySnapshot.HOTBAR_START
                && slot < PlayerInventorySnapshot.HOTBAR_START
                + PlayerInventorySnapshot.HOTBAR_SIZE;
    }

    private void releaseFirstPersonView() {
        FirstPersonWorldView view = firstPersonView;
        firstPersonView = null;
        if (view != null) {
            view.onPause();
        }
    }

    private LinearLayout.LayoutParams actionButtonParams(
            float weight, int leftMargin, int rightMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, UiKit.dp(this, 54), weight);
        params.setMargins(UiKit.dp(this, leftMargin), UiKit.dp(this, 3),
                UiKit.dp(this, rightMargin), UiKit.dp(this, 3));
        return params;
    }

    @SuppressLint("ClickableViewAccessibility")
    private void configureJumpButton(Button button) {
        boolean[] touchGesture = {false};
        button.setOnClickListener(view -> {
            if (touchGesture[0]) {
                touchGesture[0] = false;
            } else if (service != null && connected) {
                service.jump();
            }
        });
        button.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    touchGesture[0] = true;
                    jumpPressedAtMillis = android.os.SystemClock.uptimeMillis();
                    setJumpHeld(true);
                    startJumpRepeat();
                }
                case MotionEvent.ACTION_UP -> {
                    stopJumpRepeat();
                    setJumpHeld(false);
                    handleJumpRelease();
                    view.performClick();
                }
                case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                    touchGesture[0] = false;
                    stopJumpRepeat();
                    setJumpHeld(false);
                }
                default -> { }
            }
            return true;
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void configureLeftClickButton(Button button) {
        boolean[] touchGesture = {false};
        button.setOnClickListener(view -> {
            if (touchGesture[0]) {
                touchGesture[0] = false;
            } else if (service != null && connected) {
                service.leftClick();
            }
        });
        button.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    touchGesture[0] = true;
                    if (service != null && connected) {
                        if (gameMode == PlayerGameModeView.SURVIVAL) {
                            primaryActionHeld = true;
                            long breakDuration = service
                                    .estimateLeftClickHoldDurationMillis();
                            service.startLeftClickHold();
                            startBlockBreakAnimation(breakDuration);
                        } else {
                            service.leftClick();
                        }
                    }
                }
                case MotionEvent.ACTION_UP -> {
                    if (gameMode == PlayerGameModeView.SURVIVAL
                            && service != null && connected
                            && primaryActionHeld) {
                        service.finishLeftClickHold(true);
                    }
                    primaryActionHeld = false;
                    stopBlockBreakAnimation();
                    view.performClick();
                }
                case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                    touchGesture[0] = false;
                    if (gameMode == PlayerGameModeView.SURVIVAL
                            && service != null && connected
                            && primaryActionHeld) {
                        service.finishLeftClickHold(true);
                    }
                    primaryActionHeld = false;
                    stopBlockBreakAnimation();
                }
                default -> { }
            }
            return true;
        });
    }

    private void startBlockBreakAnimation(long breakDurationMillis) {
        stopBlockBreakAnimation();
        if (breakDurationMillis <= 0L) return;
        blockBreakStartedMillis = android.os.SystemClock.uptimeMillis();
        blockBreakFinishSent = false;
        long duration = breakDurationMillis == Long.MAX_VALUE
                ? Long.MAX_VALUE : Math.max(50L, breakDurationMillis);
        Runnable animation = new Runnable() {
            @Override
            public void run() {
                if (this != blockBreakAnimation
                        || !connected || !showingControls) {
                    return;
                }
                long elapsed = android.os.SystemClock.uptimeMillis()
                        - blockBreakStartedMillis;
                if (elapsed >= 75L && service != null
                        && !service.isLeftClickHoldTargetStillAimed()) {
                    blockBreakFinishSent = true;
                    service.finishLeftClickHold(true);
                    primaryActionHeld = false;
                    stopBlockBreakAnimation();
                    return;
                }
                if (!blockBreakFinishSent && duration != Long.MAX_VALUE
                        && elapsed >= duration
                        && service != null) {
                    blockBreakFinishSent = true;
                    service.finishLeftClickHold(false);
                }
                float progress = duration == Long.MAX_VALUE
                        ? 0F
                        : Math.min(0.999F, elapsed / (float) duration);
                if (firstPersonView != null) {
                    firstPersonView.setBreakingProgress(progress);
                }
                movementHandler.postDelayed(this, 50L);
            }
        };
        blockBreakAnimation = animation;
        animation.run();
    }

    private void stopBlockBreakAnimation() {
        Runnable animation = blockBreakAnimation;
        blockBreakAnimation = null;
        if (animation != null) {
            movementHandler.removeCallbacks(animation);
        }
        if (firstPersonView != null) {
            firstPersonView.setBreakingProgress(0F);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void configureShiftButton(Button button) {
        boolean[] touchGesture = {false};
        button.setOnClickListener(view -> {
            if (touchGesture[0]) {
                touchGesture[0] = false;
            } else if (service != null && connected) {
                service.descend();
            }
        });
        button.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    touchGesture[0] = true;
                    setShiftHeld(true);
                    startDescendRepeat();
                }
                case MotionEvent.ACTION_UP -> {
                    stopDescendRepeat();
                    setShiftHeld(false);
                    view.performClick();
                }
                case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                    touchGesture[0] = false;
                    stopDescendRepeat();
                    setShiftHeld(false);
                }
                default -> { }
            }
            return true;
        });
    }

    private void handleJumpRelease() {
        if (service == null || !connected) return;
        long now = android.os.SystemClock.uptimeMillis();
        boolean shortTap = now - jumpPressedAtMillis < 280L;
        if (shortTap && abilities.canFly()
                && lastJumpTapMillis > 0L && now - lastJumpTapMillis <= 350L) {
            lastJumpTapMillis = 0L;
            service.toggleFlight();
            return;
        }
        lastJumpTapMillis = shortTap ? now : 0L;
    }

    private void startJumpRepeat() {
        stopJumpRepeat();
        jumpRepeat = repeatingControl(() -> {
            if (service != null) service.jump();
        });
        jumpRepeat.run();
    }

    private void startDescendRepeat() {
        stopDescendRepeat();
        descendRepeat = repeatingControl(() -> {
            if (service != null) service.descend();
        });
        descendRepeat.run();
    }

    private Runnable repeatingControl(Runnable action) {
        return new Runnable() {
            @Override
            public void run() {
                if ((!connected || !showingControls)
                        || this != jumpRepeat && this != descendRepeat) {
                    return;
                }
                action.run();
                movementHandler.postDelayed(this, MOVEMENT_REPEAT_MS);
            }
        };
    }

    private void stopJumpRepeat() {
        Runnable repeat = jumpRepeat;
        jumpRepeat = null;
        if (repeat != null) movementHandler.removeCallbacks(repeat);
    }

    private void stopDescendRepeat() {
        Runnable repeat = descendRepeat;
        descendRepeat = null;
        if (repeat != null) movementHandler.removeCallbacks(repeat);
    }

    private void stopHoldRepeats() {
        stopJumpRepeat();
        stopDescendRepeat();
        setJumpHeld(false);
        setShiftHeld(false);
        if (primaryActionHeld && service != null && connected) {
            service.finishLeftClickHold(true);
        }
        primaryActionHeld = false;
        stopBlockBreakAnimation();
    }

    private void setJumpHeld(boolean held) {
        if (jumpHeld == held) return;
        jumpHeld = held;
        if (service != null && connected) {
            service.setJumping(held);
        }
    }

    private void setShiftHeld(boolean held) {
        if (shiftHeld == held) return;
        shiftHeld = held;
        if (service != null && connected) {
            service.setShift(held);
        }
    }

    private void startMovementRepeat(double x, double z) {
        movementInputX = x;
        movementInputZ = z;
        if (movementRepeat != null) {
            return;
        }
        Runnable repeat = new Runnable() {
            @Override
            public void run() {
                if (movementRepeat != this || !showingControls || !connected) {
                    return;
                }
                if (service != null) {
                    service.movePlayer(movementInputX, movementInputZ);
                }
                movementHandler.postDelayed(this, MOVEMENT_REPEAT_MS);
            }
        };
        movementRepeat = repeat;
        repeat.run();
    }

    private void stopMovementRepeat() {
        movementInputX = 0D;
        movementInputZ = 0D;
        Runnable repeat = movementRepeat;
        movementRepeat = null;
        if (repeat != null) {
            movementHandler.removeCallbacks(repeat);
            if (service != null && connected) {
                service.movePlayer(0D, 0D);
            }
        }
    }

    private void scheduleContentRender() {
        if (contentRenderScheduled || !uiVisible || content == null) {
            return;
        }
        contentRenderScheduled = true;
        content.postOnAnimation(renderContentOnFrame);
    }

    private void scheduleScrollToBottom() {
        if (scrollToBottomScheduled || !uiVisible || scroll == null) {
            return;
        }
        scrollToBottomScheduled = true;
        scroll.postOnAnimation(scrollToBottom);
    }

    private void cancelPendingUiWork() {
        if (scroll != null) {
            scroll.removeCallbacks(scrollToBottom);
        }
        if (content != null) {
            content.removeCallbacks(renderContentOnFrame);
        }
        scrollToBottomScheduled = false;
        contentRenderScheduled = false;
    }

    private void addChatLine(ChatLine line) {
        int messageColor = switch (line.getKind()) {
            case LOCAL_ERROR -> R.color.danger;
            case PRESENCE -> R.color.chat_presence;
            case SYSTEM -> R.color.chat_server;
            case PLAYER -> R.color.text_primary;
        };
        TextView message = UiKit.text(this, "", 15, messageColor);
        message.setText(MinecraftChatText.format(
                ChatLineText.compose(line), getColor(messageColor)));
        message.setIncludeFontPadding(false);
        message.setLineSpacing(UiKit.dp(this, 1), 1.0f);
        content.addView(message, UiKit.matchWrap());
    }

    private void renderPlayers() {
        if (players.isEmpty()) {
            TextView empty = UiKit.text(this,
                    "표시할 접속자가 없습니다.", 14, R.color.text_secondary);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, UiKit.dp(this, 32), 0, UiKit.dp(this, 32));
            content.addView(empty, UiKit.matchWrap());
            return;
        }
        for (PlayerView player : players) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView head = new ImageView(this);
            skinHeadLoader.load(player, head);
            row.addView(head, new LinearLayout.LayoutParams(
                    UiKit.dp(this, 32), UiKit.dp(this, 32)));
            TextView name = UiKit.text(this, player.getName(), 16, R.color.text_primary);
            LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            nameParams.setMarginStart(UiKit.dp(this, 12));
            row.addView(name, nameParams);
            TextView latency = UiKit.text(this, player.getLatency() + " ms", 12,
                    player.getLatency() < 150 ? R.color.primary : R.color.text_secondary);
            row.addView(latency);
            row.setPadding(0, UiKit.dp(this, 8), 0, UiKit.dp(this, 8));
            content.addView(row, UiKit.matchWrap());
            content.addView(UiKit.divider(this));
        }
    }

    private void sendMessage() {
        String message = messageInput.getText().toString();
        if (message.trim().isEmpty() || service == null) {
            return;
        }
        service.sendChat(message);
        hideCommandSuggestions();
        messageInput.setText("");
    }

    private void scheduleSuggestionRequest() {
        suggestionHandler.removeCallbacks(suggestionRequest);
        if (!connected || showingPlayers || showingMiniMap
                || showingControls || messageInput == null) {
            hideCommandSuggestions();
            return;
        }
        int cursor = messageInput.getSelectionStart();
        String input = messageInput.getText().toString();
        if (cursor < 0 || cursor > input.length() || !input.startsWith("/")) {
            hideCommandSuggestions();
            return;
        }
        hideCommandSuggestions();
        suggestionHandler.postDelayed(suggestionRequest, 220L);
    }

    private void requestSuggestionsNow() {
        if (!connected || showingPlayers || showingMiniMap
                || showingControls || service == null) {
            return;
        }
        int cursor = messageInput.getSelectionStart();
        String input = messageInput.getText().toString();
        if (cursor >= 0 && cursor <= input.length() && input.startsWith("/")) {
            service.requestCommandSuggestions(input.substring(0, cursor));
        }
    }

    private void renderCommandSuggestions(CommandSuggestions suggestions) {
        suggestionRow.removeAllViews();
        List<String> matches = suggestions.getMatches();
        int limit = Math.min(matches.size(), 12);
        for (int index = 0; index < limit; index++) {
            String match = matches.get(index);
            Button item = UiKit.button(this, match, false);
            item.setAllCaps(false);
            item.setOnClickListener(view -> applySuggestion(suggestions, match));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (index > 0) {
                params.setMarginStart(UiKit.dp(this, 6));
            }
            suggestionRow.addView(item, params);
        }
        suggestionScroll.setVisibility(limit == 0 ? View.GONE : View.VISIBLE);
        if (limit > 0) {
            suggestionScroll.scrollTo(0, 0);
        }
    }

    private void applySuggestion(CommandSuggestions suggestions, String match) {
        Editable editable = messageInput.getText();
        int start = Math.max(0, Math.min(suggestions.getStart(), editable.length()));
        int end = Math.max(start,
                Math.min(start + suggestions.getLength(), editable.length()));
        editable.replace(start, end, match);
        int cursor = Math.min(start + match.length(), editable.length());
        messageInput.setSelection(cursor);
        hideCommandSuggestions();
        scheduleSuggestionRequest();
    }

    private void hideCommandSuggestions() {
        if (suggestionScroll != null) {
            suggestionScroll.setVisibility(View.GONE);
        }
        if (suggestionRow != null) {
            suggestionRow.removeAllViews();
        }
    }

    private void confirmDisconnectAndExit() {
        boolean active = connectionRequested
                || currentState == ConnectionState.CONNECTING
                || currentState == ConnectionState.AUTHENTICATING
                || currentState == ConnectionState.CONNECTED;
        if (!active) {
            finish();
            return;
        }
        if (exitDialogShowing) {
            return;
        }
        exitDialogShowing = true;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("서버에서 나갈까요?")
                .setMessage("현재 연결을 종료하고 서버 목록으로 돌아갑니다.")
                .setNegativeButton("계속 접속", null)
                .setPositiveButton("나가기", (ignored, which) -> disconnectAndFinish())
                .create();
        dialog.setOnDismissListener(ignored -> exitDialogShowing = false);
        dialog.show();
    }

    private void disconnectAndFinish() {
        connectionRequested = false;
        if (service != null) {
            service.disconnectAndStop();
        } else {
            startService(new Intent(this, MinecraftConnectionService.class)
                    .setAction(MinecraftConnectionService.ACTION_DISCONNECT));
        }
        finish();
    }

    @TargetApi(33)
    private void registerModernBackCallback() {
        OnBackInvokedCallback callback = this::confirmDisconnectAndExit;
        modernBackCallback = callback;
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
    }

    @TargetApi(33)
    private void unregisterModernBackCallback() {
        if (modernBackCallback instanceof OnBackInvokedCallback callback) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(callback);
            modernBackCallback = null;
        }
    }
}
