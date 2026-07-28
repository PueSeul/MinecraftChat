package com.dudal.minecraftchat.protocol;

import com.dudal.minecraftchat.auth.ConnectionIdentity;
import com.dudal.minecraftchat.auth.OnlineIdentity;
import com.dudal.minecraftchat.data.SavedServer;
import com.dudal.minecraftchat.util.BackgroundExecutors;
import com.dudal.minecraftchat.util.ErrorText;

import net.kyori.adventure.text.Component;

import org.cloudburstmc.math.vector.Vector3d;
import org.cloudburstmc.math.vector.Vector3i;
import org.geysermc.mcprotocollib.auth.GameProfile;
import org.geysermc.mcprotocollib.auth.SessionService;
import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.network.event.session.ConnectedEvent;
import org.geysermc.mcprotocollib.network.event.session.DisconnectedEvent;
import org.geysermc.mcprotocollib.network.event.session.SessionAdapter;
import org.geysermc.mcprotocollib.network.factory.ClientNetworkSessionFactory;
import org.geysermc.mcprotocollib.network.netty.DefaultPacketHandlerExecutor;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.network.session.ClientNetworkSession;
import org.geysermc.mcprotocollib.protocol.MinecraftConstants;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.HandPreference;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerAction;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PositionElement;
import org.geysermc.mcprotocollib.protocol.data.game.entity.object.Direction;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EntityEvent;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.EntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.MetadataTypes;
import org.geysermc.mcprotocollib.protocol.data.game.level.HeightmapTypes;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.value.ChestValue;
import org.geysermc.mcprotocollib.protocol.data.game.level.notify.GameEvent;
import org.geysermc.mcprotocollib.protocol.data.game.setting.ChatVisibility;
import org.geysermc.mcprotocollib.protocol.data.game.setting.ParticleStatus;
import org.geysermc.mcprotocollib.protocol.data.game.setting.SkinPart;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundPingPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundClientInformationPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundPongPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundCommandsPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundCommandSuggestionsPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundDisguisedChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundPlayerChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundPlayerInfoRemovePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundPlayerInfoUpdatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRespawnPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundSystemChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundAddEntityPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundEntityPositionSyncPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundDamageEventPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundEntityEventPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundHurtAnimationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityPosPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityPosRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveVehiclePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRemoveEntitiesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetEntityDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetPassengersPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRotateHeadPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundTeleportEntityPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundUpdateAttributesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerAbilitiesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundSetHealthPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundSetExperiencePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundUpdateRecipesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenBookPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundSetPlayerInventoryPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundForgetLevelChunkPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundGameEventPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundBlockEventPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundBlockEntityDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundBlockUpdatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundLevelChunkWithLightPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundSectionBlocksUpdatePacket;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundChatAckPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundChatCommandPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundCommandSuggestionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundAcceptTeleportationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundPlayerInputPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundMoveVehiclePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClosePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundRenameItemPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundEditBookPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundSetCreativeModeSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerButtonClickPacket;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ClickItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerActionType;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.MoveToHotbarAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ShiftClickItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundMovePlayerPosRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundMovePlayerRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundAttackPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundInteractPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPlayerAbilitiesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPlayerActionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSetCarriedItemPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSwingPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundUseItemOnPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundUseItemPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.clientbound.ClientboundLoginFinishedPacket;

import java.nio.charset.StandardCharsets;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

final class Mc26_2Connection implements ProtocolConnection {
    private static final Logger LOGGER = Logger.getLogger("MinecraftChatProtocol");
    private static final int CLIENT_VIEW_DISTANCE_CHUNKS = MiniMapSnapshot.RADIUS_CHUNKS;
    /** Vanilla walking speed (4.317 blocks/second) divided by 20 game ticks. */
    private static final double MOVEMENT_STEP_BLOCKS = 0.21585D;
    private static final long PHYSICS_TICK_MS = 50L;
    private static final double GRAVITY = 0.08D;
    private static final double AIR_DRAG = 0.98D;
    private static final double SWIM_GRAVITY = 0.02D;
    private static final double SWIM_DRAG = 0.8D;
    private static final double LAVA_DRAG = 0.5D;
    private static final double CLIMB_FALL_LIMIT = -0.15D;
    private static final double SPECIAL_ASCENT_STEP = 0.2D;
    private static final double FLIGHT_HORIZONTAL_DRAG = 0.91D;
    private static final double FLIGHT_VERTICAL_DRAG = 0.6D;
    private static final double DEFAULT_FLY_SPEED = 0.05D;
    private static final double CROSSHAIR_REACH_BLOCKS = 5D;
    private static final long WORLD_MOTION_DISPATCH_NANOS =
            TimeUnit.MILLISECONDS.toNanos(50L);

    private final SavedServer server;
    private final ConnectionIdentity identity;
    private final ConnectionListener listener;
    private final ProtocolSpec protocolSpec;
    private final PlayerTracker playerTracker = new PlayerTracker();
    private final MiniMapTracker miniMapTracker = new MiniMapTracker();
    private final PlayerInventoryTracker inventoryTracker = new PlayerInventoryTracker();
    private final ContainerInventoryTracker containerTracker =
            new ContainerInventoryTracker();
    private CrosshairTarget activeDigTarget;
    private int activeAttackEntityId = -1;
    private final PlayerVitalsTracker vitalsTracker = new PlayerVitalsTracker();
    private final PlayerMovementAttributes movementAttributes =
            new PlayerMovementAttributes();
    private final ExecutorService worldWorker =
            BackgroundExecutors.fixed("world-tracking", 1);
    private final CommandSignatureTracker commandSignatures = new CommandSignatureTracker();
    private final AtomicBoolean ready = new AtomicBoolean(false);
    private final AtomicInteger suggestionSequence = new AtomicInteger();
    private final AtomicInteger verticalSequence = new AtomicInteger();
    private final AtomicInteger entityAttackSequence = new AtomicInteger();
    private final AtomicInteger actionSequence = new AtomicInteger();
    private final AtomicInteger worldGeneration = new AtomicInteger();
    private final Map<Integer, String> suggestionRequests = new ConcurrentHashMap<>();

    private volatile ClientNetworkSession session;
    private volatile SignedChatState signedChat;
    private volatile UUID serverProfileId;
    private volatile boolean secureChatRequired;
    private volatile int latestSuggestionId;
    private volatile ScheduledExecutorService movementScheduler;
    private volatile boolean verticalMotionRunning;
    private volatile PlayerAbilitiesView abilities = PlayerAbilitiesView.defaults();
    private volatile int selfEntityId = -1;
    private volatile long locallyOpenedBookAtMillis;
    private volatile int locallyOpenedBookSlot = -1;
    private long lastWorldMotionDispatchNanos;
    private volatile boolean inputForward;
    private volatile boolean inputBackward;
    private volatile boolean inputLeft;
    private volatile boolean inputRight;
    private volatile boolean inputJump;
    private volatile boolean inputShift;
    private volatile boolean climbingLastTick;
    private volatile boolean ladderClimbPrimed;
    private volatile boolean ladderTopLandingPending;
    private volatile boolean ladderTopDescentRequested;
    private volatile double flightVelocityX;
    private volatile double flightVelocityY;
    private volatile double flightVelocityZ;

    Mc26_2Connection(SavedServer server, ConnectionIdentity identity,
                     ConnectionListener listener, ProtocolSpec protocolSpec) {
        this.server = server;
        this.identity = identity;
        this.listener = listener;
        this.protocolSpec = protocolSpec;
    }

    @Override
    public void connect() {
        if (session != null && session.isConnected()) {
            return;
        }

        BlockBreakData26_2.preload();
        DynamicRegistryIds26_2.clear();

        serverProfileId = null;
        listener.onStateChanged(ConnectionState.CONNECTING,
                server.getHost() + ":" + server.getPort() + " · "
                        + protocolSpec.getDisplayName());
        MinecraftProtocol protocol = createProtocol();
        ClientNetworkSession created = createSession(protocol);
        created.setFlag(MinecraftConstants.SESSION_SERVICE_KEY, new SessionService());
        created.addListener(new SessionAdapter() {
            @Override
            public void connected(ConnectedEvent event) {
                listener.onStateChanged(ConnectionState.AUTHENTICATING, "Minecraft 로그인 진행 중");
            }

            @Override
            public void packetReceived(Session activeSession, Packet packet) {
                handlePacket(activeSession, packet);
            }

            @Override
            public void disconnected(DisconnectedEvent event) {
                ready.set(false);
                DynamicRegistryIds26_2.clear();
                cancelJump();
                shutdownMovementScheduler();
                shutdownWorldWorker();
                signedChat = null;
                serverProfileId = null;
                suggestionRequests.clear();
                playerTracker.clear();
                listener.onInventoryChanged(inventoryTracker.clear());
                listener.onContainerChanged(containerTracker.clear());
                listener.onVitalsChanged(vitalsTracker.reset());
                abilities = PlayerAbilitiesView.defaults();
                movementAttributes.reset();
                selfEntityId = -1;
                resetPlayerInput();
                listener.onAbilitiesChanged(abilities);
                ViaTranslationRuntime.clearCommandSignatures(commandSignatures);
                listener.onPlayersChanged(java.util.List.of());
                listener.onMiniMapChanged(miniMapTracker.clear());
                String reason = event.getCause() == null
                        ? ComponentText.plain(event.getReason())
                        : ErrorText.from(event.getCause());
                listener.onStateChanged(event.getCause() == null
                                ? ConnectionState.DISCONNECTED : ConnectionState.ERROR,
                        reason.isBlank() ? "서버 연결이 종료되었습니다." : reason);
            }
        });
        session = created;
        created.connect();
    }

    @Override
    public void disconnect() {
        ClientNetworkSession active = session;
        ready.set(false);
        cancelJump();
        shutdownMovementScheduler();
        shutdownWorldWorker();
        resetPlayerInput();
        ViaTranslationRuntime.clearCommandSignatures(commandSignatures);
        if (active != null && active.isConnected()) {
            active.disconnect(Component.text("모바일 앱에서 연결 종료"));
        }
    }

    @Override
    public void sendChat(String message) throws Exception {
        ClientNetworkSession active = session;
        if (!ready.get() || active == null || !active.isConnected()) {
            throw new IllegalStateException("서버 연결이 완료되지 않았습니다.");
        }
        String trimmed = ChatInput.normalize(message);
        if (trimmed.isEmpty()) {
            return;
        }
        if (trimmed.startsWith("/")) {
            sendCommand(active, trimmed.substring(1).trim());
            return;
        }
        if (trimmed.getBytes(StandardCharsets.UTF_8).length > 256) {
            throw new IllegalArgumentException("채팅은 UTF-8 기준 256바이트 이하여야 합니다.");
        }

        ServerboundChatPacket packet;
        SignedChatState signer = signedChat;
        if (signer != null) {
            packet = signer.createPacket(trimmed);
        } else {
            if (secureChatRequired) {
                throw new IllegalStateException("이 서버는 서명 채팅을 요구하지만 Microsoft 인증서가 없습니다.");
            }
            packet = new ServerboundChatPacket(
                    trimmed,
                    Instant.now().toEpochMilli(),
                    0L,
                    null,
                    0,
                    new BitSet(20),
                    1);
        }
        active.send(packet);
    }

    @Override
    public void requestCommandSuggestions(String input) {
        ClientNetworkSession active = session;
        String normalized = ChatInput.normalize(input);
        if (!ready.get() || active == null || !active.isConnected()
                || !normalized.startsWith("/")) {
            return;
        }
        if (normalized.length() > 32500) {
            return;
        }
        int transactionId = suggestionSequence.updateAndGet(
                value -> value == Integer.MAX_VALUE ? 1 : value + 1);
        latestSuggestionId = transactionId;
        suggestionRequests.clear();
        suggestionRequests.put(transactionId, normalized);
        active.send(new ServerboundCommandSuggestionPacket(transactionId, normalized));
    }

    @Override
    public void movePlayer(MovementDirection direction) {
        movePlayer(direction.x(), direction.z());
    }

    @Override
    public void movePlayer(double x, double z) {
        ClientNetworkSession active = requireActiveSession();
        boolean moving = Math.hypot(x, z) > 0.01D;
        setMovementInput(active, x, z);
        MiniMapTracker.VehicleState mounted = miniMapTracker.mountedVehicle();
        if (mounted != null) {
            sendMountedPosition(active, miniMapTracker.snapshot(), mounted);
            listener.onMiniMapChanged(miniMapTracker.snapshot());
            return;
        }
        if (!moving) {
            boolean releasedWhileClimbing = climbingLastTick;
            climbingLastTick = false;
            ladderClimbPrimed = false;
            flightVelocityX = 0D;
            flightVelocityZ = 0D;
            boolean descendFromTop = ladderTopDescentRequested;
            ladderTopDescentRequested = false;
            MiniMapSnapshot held = descendFromTop ? null
                    : miniMapTracker.holdAtLadderTopIfClose(
                            SPECIAL_ASCENT_STEP + 0.01D);
            if (held != null) {
                // Releasing the stick just after crossing a ladder's upper
                // edge holds the player at the final ladder lip. The tracker
                // verifies that another ladder does not continue above, so
                // releasing at an ordinary rung still starts a smooth descent.
                cancelJump();
                ladderTopLandingPending = false;
                sendPosition(active, held);
                listener.onMiniMapChanged(held);
                return;
            }
            MovementEnvironment environment = miniMapTracker.movementEnvironment();
            boolean ladderBelow =
                    miniMapTracker.isClimbableImmediatelyBelow(1.05D);
            if (descendFromTop && ladderBelow) {
                cancelJump();
                startVerticalMotion(0D, false);
                return;
            }
            if (shouldSettleAtLadderTop(
                    ladderTopLandingPending, environment, ladderBelow)) {
                cancelJump();
                MiniMapSnapshot current = miniMapTracker.snapshot();
                MiniMapSnapshot landed = miniMapTracker.setSelfY(
                        current.getSelfY(), true);
                ladderTopLandingPending = false;
                sendPosition(active, landed);
                listener.onMiniMapChanged(landed);
                return;
            }
            if (environment.isClimbable()) {
                ladderTopLandingPending = false;
            }
            if (!abilities.isFlying()
                    && environment.isClimbable()
                    && !environment.isScaffolding()) {
                if (inputShift) {
                    cancelJump();
                } else {
                    // Preserve part of the last upward ladder velocity instead
                    // of switching from +0.2 straight to falling. This gives
                    // the same short coast at release that an ordinary client
                    // produces and avoids a visually abrupt drop.
                    startVerticalMotion(
                            releasedWhileClimbing
                                    ? (SPECIAL_ASCENT_STEP - GRAVITY) * AIR_DRAG
                                    : 0D,
                            false);
                }
            }
            return;
        }
        HorizontalInput worldInput = localMovementToWorld(
                x, z, miniMapTracker.snapshot().getYaw());
        x = worldInput.x();
        z = worldInput.z();
        MovementEnvironment environment = miniMapTracker.movementEnvironment();
        if (miniMapTracker.isAtLadderTopEdge(
                        SPECIAL_ASCENT_STEP + 0.01D)
                && miniMapTracker.isClimbableImmediatelyBelow(1.05D)
                && !miniMapTracker.isMovingTowardLadderBackingBelow(
                        x, z, 1.05D)) {
            ladderTopDescentRequested = true;
        }
        if (ladderTopLandingPending && !environment.isClimbable()
                && miniMapTracker.isClimbableImmediatelyBelow(1.05D)
                && !miniMapTracker.isMovingTowardLadderBackingBelow(
                        x, z, 1.05D)) {
            ladderTopLandingPending = false;
        }
        double speed = MOVEMENT_STEP_BLOCKS;
        double moveX = x;
        double moveZ = z;
        if (abilities.isFlying()) {
            double acceleration = effectiveFlySpeed(abilities.getFlySpeed());
            FlightAxisStep xStep = flightAxisStep(
                    flightVelocityX, x, acceleration,
                    FLIGHT_HORIZONTAL_DRAG);
            FlightAxisStep zStep = flightAxisStep(
                    flightVelocityZ, z, acceleration,
                    FLIGHT_HORIZONTAL_DRAG);
            flightVelocityX = xStep.retainedVelocity();
            flightVelocityZ = zStep.retainedVelocity();
            moveX = xStep.displacement();
            moveZ = zStep.displacement();
            speed = Math.hypot(moveX, moveZ);
            if (speed > 0.0001D) {
                moveX /= speed;
                moveZ /= speed;
            }
        } else if (environment.isLava()) {
            resetFlightHorizontalVelocity();
            speed *= 0.35D;
        } else if (environment.isWater()) {
            resetFlightHorizontalVelocity();
            speed *= 0.5D;
        } else if (environment.isClimbable()) {
            resetFlightHorizontalVelocity();
            speed *= 0.46D;
        } else {
            resetFlightHorizontalVelocity();
        }
        if (!abilities.isFlying()) {
            speed *= movementAttributes.walkScale();
            if (inputShift || miniMapTracker.isCrawling()) {
                speed *= 0.3D;
            }
        }
        MiniMapTracker.HorizontalMoveResult horizontal =
                miniMapTracker.moveSelfWithCollision(moveX, moveZ, speed);
        if (abilities.isFlying()) {
            if (horizontal.collidedX()) flightVelocityX = 0D;
            if (horizontal.collidedZ()) flightVelocityZ = 0D;
        }
        MiniMapSnapshot moved = horizontal.snapshot();
        MovementEnvironment movedEnvironment =
                miniMapTracker.movementEnvironment();
        boolean climbIntent = miniMapTracker.canClimbWithInput(
                x, z, horizontal.horizontalCollision());
        boolean climbing = shouldAutoClimb(
                abilities.isFlying(), inputShift, Math.hypot(x, z),
                movedEnvironment, climbIntent);
        boolean applyClimbStep = climbing && ladderClimbPrimed;
        if (climbing) {
            ladderClimbPrimed = true;
        } else {
            ladderClimbPrimed = false;
        }
        if (applyClimbStep) {
            // Vanilla first clips horizontal movement to the backing block.
            // Keep the first contact tick horizontal-only so the server first
            // accepts the clipped wall position. The following tick receives
            // the ordinary +0.2 ladder velocity.
            cancelJump();
            moved = miniMapTracker.moveSelfVerticallyThroughClimbable(
                    SPECIAL_ASCENT_STEP);
            movedEnvironment = miniMapTracker.movementEnvironment();
            climbingLastTick = true;
            if (!movedEnvironment.isClimbable()
                    && miniMapTracker.isClimbableImmediatelyBelow(1.05D)) {
                ladderTopLandingPending = true;
            }
        } else if (!climbing) {
            climbingLastTick = false;
            if (moved.isOnGround()) {
                ladderTopLandingPending = false;
            }
        }
        if (!moved.isPositionKnown()) {
            throw new IllegalStateException("플레이어 위치 정보를 아직 받지 못했습니다.");
        }
        // A vanilla client reports horizontal collision while pressing into a
        // ladder's backing wall. When the server has just corrected us a few
        // centimetres away from that wall, the local collision clip can still
        // be false even though the hit box touches the ladder. Preserve the
        // vanilla packet state for a direction-validated climb attempt.
        sendPosition(active, moved,
                horizontal.horizontalCollision() || climbing);
        listener.onMiniMapChanged(moved);
        boolean holdingLadder = inputShift && movedEnvironment.isClimbable()
                && !movedEnvironment.isScaffolding();
        if (!abilities.isFlying() && !climbing && !holdingLadder
                && (!moved.isOnGround() || movedEnvironment.isFluid())) {
            startVerticalMotion(0D, false);
        }
    }

    @Override
    public void lookPlayer(float yaw, float pitch) {
        ClientNetworkSession active = requireActiveSession();
        MiniMapSnapshot looked = miniMapTracker.setSelfRotation(yaw, pitch);
        if (!looked.isPositionKnown()) {
            throw new IllegalStateException("플레이어 위치 정보를 아직 받지 못했습니다.");
        }
        MiniMapTracker.VehicleState mounted = miniMapTracker.mountedVehicle();
        if (mounted == null) {
            sendPosition(active, looked);
        } else {
            sendMountedPosition(active, looked, mounted);
        }
        listener.onMiniMapChanged(looked);
    }

    static HorizontalInput localMovementToWorld(
            double inputX, double inputZ, float yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        return new HorizontalInput(
                inputZ * sin - inputX * cos,
                -inputZ * cos - inputX * sin);
    }

    static boolean shouldAutoClimb(
            boolean flying, boolean shiftHeld, double inputMagnitude,
            MovementEnvironment current,
            boolean climbIntent) {
        return !flying && !shiftHeld && inputMagnitude > 0.13D
                && current.isClimbable() && !current.isScaffolding()
                && climbIntent;
    }

    static boolean shouldSettleAtLadderTop(
            boolean landingPending, MovementEnvironment environment,
            boolean climbableBelow) {
        return landingPending && !environment.isFluid()
                && !environment.isClimbable() && climbableBelow;
    }

    @Override
    public void jump() {
        ClientNetworkSession active = requireActiveSession();
        beginJumpMotion(active);
    }

    private void beginJumpMotion(ClientNetworkSession active) {
        MiniMapSnapshot start = miniMapTracker.snapshot();
        if (!start.isPositionKnown()) {
            throw new IllegalStateException("플레이어 위치 정보를 아직 받지 못했습니다.");
        }
        if (abilities.isFlying()) {
            moveVerticallyNow(
                    active, nextFlightVerticalDisplacement(1D));
            return;
        }
        MovementEnvironment environment = miniMapTracker.movementEnvironment();
        if (!inputShift && !environment.isFluid()
                && !environment.isClimbable()) {
            MovementEnvironment facing =
                    miniMapTracker.movementEnvironmentFacing(0.55D);
            if (facing.isClimbable() && !facing.isScaffolding()) {
                MiniMapSnapshot approached =
                        miniMapTracker.moveSelfFacing(MOVEMENT_STEP_BLOCKS);
                sendPosition(active, approached);
                listener.onMiniMapChanged(approached);
                environment = miniMapTracker.movementEnvironment();
            }
        }
        if (environment.isFluid() || environment.isClimbable()) {
            double ascent = environment.isLava() ? 0.06D
                    : environment.isWater() ? 0.1D : SPECIAL_ASCENT_STEP;
            startVerticalMotion(ascent, false);
            return;
        }
        boolean atLadderTopEdge = miniMapTracker.isAtLadderTopEdge(
                SPECIAL_ASCENT_STEP + 0.01D);
        boolean ladderImmediatelyBelow =
                miniMapTracker.isClimbableImmediatelyBelow(1.05D);
        if (shouldJumpFromLadderTop(
                start.isOnGround(), environment,
                atLadderTopEdge, ladderImmediatelyBelow)) {
            // Releasing the stick at the upper lip intentionally leaves the
            // player airborne so gravity can resume if they do nothing. That
            // state must still accept a normal jump: otherwise the last rung
            // becomes a dead zone where neither ladder ascent nor ground
            // jumping applies.
            ladderTopLandingPending = false;
            startVerticalMotion(movementAttributes.jumpVelocity(), true);
            return;
        }
        if (!start.isOnGround()) {
            return;
        }
        startVerticalMotion(movementAttributes.jumpVelocity(), true);
    }

    static boolean shouldJumpFromLadderTop(
            boolean onGround, MovementEnvironment environment,
            boolean atLadderTopEdge, boolean climbableImmediatelyBelow) {
        return !onGround && !environment.isFluid()
                && !environment.isClimbable()
                && atLadderTopEdge && climbableImmediatelyBelow;
    }

    @Override
    public void descend() {
        ClientNetworkSession active = requireActiveSession();
        MovementEnvironment environment = miniMapTracker.movementEnvironment();
        if (environment.isClimbable() && !environment.isScaffolding()
                && !abilities.isFlying()) {
            return;
        }
        if (abilities.isFlying() || environment.isFluid()
                || environment.isClimbable() || environment.isScaffolding()) {
            if (environment.isScaffolding()) {
                MiniMapSnapshot moved =
                        miniMapTracker.moveSelfVerticallyThroughClimbable(
                                -SPECIAL_ASCENT_STEP);
                sendPosition(active, moved);
                listener.onMiniMapChanged(moved);
            } else {
                double descent = abilities.isFlying()
                        ? nextFlightVerticalDisplacement(-1D)
                        : environment.isLava() ? -0.06D
                        : environment.isWater() ? -0.1D : -0.15D;
                moveVerticallyNow(active, descent);
            }
        }
    }

    @Override
    public void setJumping(boolean jumping) {
        ClientNetworkSession active = requireActiveSession();
        synchronized (this) {
            if (inputJump == jumping) return;
            inputJump = jumping;
            sendPlayerInput(active);
        }
        if (!jumping && flightVelocityY > 0D) {
            flightVelocityY = 0D;
        }
    }

    @Override
    public void setShift(boolean shift) {
        ClientNetworkSession active = requireActiveSession();
        synchronized (this) {
            if (inputShift == shift) return;
            inputShift = shift;
            sendPlayerInput(active);
        }
        if (!shift && flightVelocityY < 0D) {
            flightVelocityY = 0D;
        }
        MovementEnvironment environment = miniMapTracker.movementEnvironment();
        if (!abilities.isFlying() && environment.isClimbable()
                && !environment.isScaffolding()) {
            if (shift) {
                cancelJump();
            } else {
                startVerticalMotion(inputJump ? SPECIAL_ASCENT_STEP : 0D, false);
            }
        }
    }

    @Override
    public void toggleFlight() {
        ClientNetworkSession active = requireActiveSession();
        PlayerAbilitiesView current = abilities;
        if (!current.canFly()) return;
        boolean flying = !current.isFlying();
        abilities = current.withFlying(flying);
        active.send(new ServerboundPlayerAbilitiesPacket(flying));
        cancelJump();
        resetFlightVelocity();
        if (!flying) {
            startVerticalMotion(0D, true);
        }
        listener.onAbilitiesChanged(abilities);
    }

    @Override
    public void leftClick() {
        ClientNetworkSession active = requireActiveSession();
        CrosshairTarget target =
                miniMapTracker.crosshairTarget(CROSSHAIR_REACH_BLOCKS);
        if (target.kind() == CrosshairTarget.Kind.ENTITY) {
            active.send(new ServerboundAttackPacket(target.entityId()));
            listener.onMiniMapChanged(miniMapTracker.animateMinecartHit(
                    target.entityId(), System.currentTimeMillis()));
        } else if (target.kind() == CrosshairTarget.Kind.BLOCK) {
            active.send(new ServerboundPlayerActionPacket(
                    PlayerAction.START_DIGGING,
                    Vector3i.from(
                            target.blockX(),
                            target.blockY(),
                            target.blockZ()),
                    target.face(),
                    nextActionSequence()));
        }
        active.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
    }

    @Override
    public synchronized long estimateLeftClickHoldDurationMillis() {
        CrosshairTarget target =
                miniMapTracker.crosshairTarget(CROSSHAIR_REACH_BLOCKS);
        if (target.kind() != CrosshairTarget.Kind.BLOCK) return 0L;
        MiniMapSnapshot position = miniMapTracker.snapshot();
        int stateId = position.getBlockState(
                target.blockX(), target.blockY(), target.blockZ());
        PlayerInventorySnapshot inventory = inventoryTracker.snapshot();
        int selected = inventory.getSelectedHotbarSlot();
        String itemIdentifier = inventory.getHotbar().get(selected)
                .getIdentifier();
        return BlockBreakData26_2.durationMillis(
                stateId, itemIdentifier,
                position.isOnGround(), miniMapTracker.isEyeInWater());
    }

    @Override
    public synchronized void startLeftClickHold() {
        ClientNetworkSession active = requireActiveSession();
        CrosshairTarget target =
                miniMapTracker.crosshairTarget(CROSSHAIR_REACH_BLOCKS);
        activeDigTarget = null;
        activeAttackEntityId = -1;
        int attackSequence = entityAttackSequence.incrementAndGet();
        if (target.kind() == CrosshairTarget.Kind.ENTITY) {
            activeAttackEntityId = target.entityId();
            active.send(new ServerboundAttackPacket(target.entityId()));
            listener.onMiniMapChanged(miniMapTracker.animateMinecartHit(
                    target.entityId(), System.currentTimeMillis()));
            scheduleHeldEntityAttack(attackSequence, target.entityId());
        } else if (target.kind() == CrosshairTarget.Kind.BLOCK) {
            activeDigTarget = target;
            sendDigAction(active, PlayerAction.START_DIGGING, target);
        }
        active.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
    }

    @Override
    public synchronized void finishLeftClickHold(boolean cancelled) {
        entityAttackSequence.incrementAndGet();
        activeAttackEntityId = -1;
        CrosshairTarget target = activeDigTarget;
        if (target == null || target.kind() != CrosshairTarget.Kind.BLOCK) {
            return;
        }
        if (cancelled) activeDigTarget = null;
        ClientNetworkSession active = requireActiveSession();
        sendDigAction(active, cancelled
                ? PlayerAction.CANCEL_DIGGING
                : PlayerAction.FINISH_DIGGING, target);
        if (!cancelled) {
            active.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
        }
    }

    @Override
    public synchronized boolean isLeftClickHoldTargetStillAimed() {
        if (activeAttackEntityId >= 0) {
            CrosshairTarget current =
                    miniMapTracker.crosshairTarget(CROSSHAIR_REACH_BLOCKS);
            return current.kind() == CrosshairTarget.Kind.ENTITY
                    && current.entityId() == activeAttackEntityId;
        }
        CrosshairTarget original = activeDigTarget;
        if (original == null || original.kind() != CrosshairTarget.Kind.BLOCK) {
            return false;
        }
        CrosshairTarget current =
                miniMapTracker.crosshairTarget(CROSSHAIR_REACH_BLOCKS);
        return current.kind() == CrosshairTarget.Kind.BLOCK
                && current.blockX() == original.blockX()
                && current.blockY() == original.blockY()
                && current.blockZ() == original.blockZ();
    }

    private void scheduleHeldEntityAttack(int sequence, int entityId) {
        movementScheduler().schedule(() -> {
            ClientNetworkSession active = session;
            synchronized (this) {
                if (entityAttackSequence.get() != sequence
                        || activeAttackEntityId != entityId
                        || active == null || !active.isConnected()) return;
                CrosshairTarget current = miniMapTracker.crosshairTarget(
                        CROSSHAIR_REACH_BLOCKS);
                if (current.kind() != CrosshairTarget.Kind.ENTITY
                        || current.entityId() != entityId) {
                    activeAttackEntityId = -1;
                    entityAttackSequence.incrementAndGet();
                    return;
                }
                active.send(new ServerboundAttackPacket(entityId));
                active.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
                listener.onMiniMapChanged(miniMapTracker.animateMinecartHit(
                        entityId, System.currentTimeMillis()));
            }
            scheduleHeldEntityAttack(sequence, entityId);
        }, 250L, TimeUnit.MILLISECONDS);
    }

    private void sendDigAction(
            ClientNetworkSession active, PlayerAction action,
            CrosshairTarget target) {
        active.send(new ServerboundPlayerActionPacket(
                action,
                Vector3i.from(target.blockX(), target.blockY(),
                        target.blockZ()),
                target.face(), nextActionSequence()));
    }

    @Override
    public void rightClick() {
        ClientNetworkSession active = requireActiveSession();
        MiniMapSnapshot position = miniMapTracker.snapshot();
        CrosshairTarget target =
                miniMapTracker.crosshairTarget(CROSSHAIR_REACH_BLOCKS);
        PlayerInventorySnapshot inventory = inventoryTracker.snapshot();
        InventorySlotView selectedItem = inventory.getHotbar().get(
                inventory.getSelectedHotbarSlot());
        // Books use the held item itself. Sending a block-use packet while
        // the crosshair happens to cover terrain prevents the server from
        // opening the book screen, so route books through UseItem directly.
        BookView heldBook = inventoryTracker.book(Hand.MAIN_HAND);
        Hand bookHand = Hand.MAIN_HAND;
        if (heldBook == null) {
            heldBook = inventoryTracker.book(Hand.OFF_HAND);
            bookHand = Hand.OFF_HAND;
        }
        if (target.kind() != CrosshairTarget.Kind.ENTITY
                && selectedItem.getIdentifier().contains("minecart")) {
            CrosshairTarget rail = miniMapTracker.crosshairRailTarget(
                    CROSSHAIR_REACH_BLOCKS);
            if (rail.kind() == CrosshairTarget.Kind.BLOCK
                    && (target.kind() != CrosshairTarget.Kind.BLOCK
                    || rail.distance() <= target.distance() + 0.5D)) {
                target = rail;
            }
        }
        if (target.kind() == CrosshairTarget.Kind.ENTITY) {
            active.send(new ServerboundInteractPacket(
                    target.entityId(),
                    Vector3d.from(
                            target.hitX() - target.entityX(),
                            target.hitY() - target.entityY(),
                            target.hitZ() - target.entityZ()),
                    inputShift));
            active.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
            return;
        }
        if (heldBook != null && target.kind() == CrosshairTarget.Kind.BLOCK
                && isInteractiveBlock(position.getBlockState(
                target.blockX(), target.blockY(), target.blockZ()))) {
            sendUseItemOn(active, target, Hand.MAIN_HAND,
                    nextActionSequence());
            active.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
            return;
        }
        if (heldBook != null) {
            active.send(new ServerboundUseItemPacket(
                    bookHand, nextActionSequence(),
                    position.getYaw(), position.getPitch()));
            locallyOpenedBookAtMillis = System.currentTimeMillis();
            locallyOpenedBookSlot = heldBook.getInventorySlot();
            // Vanilla asks the server to open the screen. Mirror that screen
            // locally as well so high-latency and ViaVersion servers cannot
            // swallow the UI while the authoritative edit packet still goes
            // back to the server on Done/Sign.
            listener.onBookOpened(heldBook);
            return;
        }
        int sequence = nextActionSequence();
        if (target.kind() == CrosshairTarget.Kind.BLOCK) {
            sendUseItemOn(active, target, Hand.MAIN_HAND, sequence);
            active.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
            return;
        }
        active.send(new ServerboundUseItemPacket(
                Hand.MAIN_HAND, sequence,
                position.getYaw(), position.getPitch()));
    }

    private static void sendUseItemOn(
            ClientNetworkSession active, CrosshairTarget target,
            Hand hand, int sequence) {
        active.send(new ServerboundUseItemOnPacket(
                Vector3i.from(
                        target.blockX(), target.blockY(), target.blockZ()),
                target.face(), hand,
                blockCursor(target.hitX(), target.blockX()),
                blockCursor(target.hitY(), target.blockY()),
                blockCursor(target.hitZ(), target.blockZ()),
                target.distance() < 0.0001D,
                false, sequence));
    }

    static boolean isInteractiveBlock(int stateId) {
        String identifier = BlockStateTerrainColors.identifier(stateId);
        int namespace = identifier.indexOf(':');
        String path = namespace < 0
                ? identifier : identifier.substring(namespace + 1);
        if (path.endsWith("_door") || path.endsWith("_trapdoor")
                || path.endsWith("_fence_gate")
                || path.endsWith("_button")
                || path.endsWith("_bed")
                || path.endsWith("_shulker_box")
                || path.endsWith("_shelf")
                || path.endsWith("_sign")
                || path.endsWith("_hanging_sign")) {
            return true;
        }
        return switch (path) {
            case "crafting_table", "cartography_table", "smithing_table",
                    "stonecutter", "loom", "grindstone", "anvil",
                    "chipped_anvil", "damaged_anvil", "enchanting_table",
                    "chest", "trapped_chest", "ender_chest", "barrel",
                    "furnace", "blast_furnace", "smoker", "brewing_stand",
                    "beacon", "hopper", "dispenser", "dropper", "crafter",
                    "lectern", "chiseled_bookshelf", "lever", "note_block",
                    "repeater", "comparator", "jukebox", "bell", "cake",
                    "composter", "beehive", "bee_nest", "decorated_pot",
                    "respawn_anchor", "daylight_detector", "command_block",
                    "chain_command_block", "repeating_command_block",
                    "structure_block", "jigsaw", "shelf" -> true;
            default -> false;
        };
    }

    @Override
    public void editBook(
            int inventorySlot, List<String> pages, String title) {
        if ((inventorySlot < 0 || inventorySlot > 8)
                && inventorySlot != 40) {
            return;
        }
        List<String> safePages = pages == null ? List.of("")
                : pages.stream()
                .limit(BookView.MAX_PAGES)
                .map(page -> page == null ? "" : page.substring(
                        0, Math.min(page.length(),
                                BookView.MAX_PAGE_LENGTH)))
                .toList();
        if (safePages.isEmpty()) safePages = List.of("");
        String safeTitle = title;
        if (safeTitle != null) {
            safeTitle = safeTitle.strip();
            if (safeTitle.length() > BookView.MAX_TITLE_LENGTH) {
                safeTitle = safeTitle.substring(
                        0, BookView.MAX_TITLE_LENGTH);
            }
            if (safeTitle.isEmpty()) return;
        }
        requireActiveSession().send(new ServerboundEditBookPacket(
                inventorySlot, safePages, safeTitle));
    }

    @Override
    public void moveInventoryItem(
            int containerId, int sourceSlot, int targetSlot) {
        if (sourceSlot < 0 || targetSlot < 0 || sourceSlot == targetSlot) {
            return;
        }
        ClientNetworkSession active = requireActiveSession();
        int stateId;
        ItemStack target;
        if (containerId == 0) {
            stateId = inventoryTracker.snapshot().getStateId();
            target = inventoryTracker.itemAt(targetSlot);
        } else {
            stateId = containerTracker.stateId(containerId);
            target = containerTracker.itemAt(containerId, targetSlot);
        }
        sendInventoryLeftClick(active, containerId, stateId, sourceSlot);
        sendInventoryLeftClick(active, containerId, stateId, targetSlot);
        if (target != null) {
            // For different items this completes a swap. For equal items it
            // returns only an over-limit remainder to the original slot;
            // otherwise the stacks stay merged at the requested target.
            sendInventoryLeftClick(active, containerId, stateId, sourceSlot);
        }
    }

    @Override
    public void moveInventoryItemAmount(
            int containerId, int sourceSlot, int targetSlot, int amount) {
        if (sourceSlot < 0 || targetSlot < 0 || sourceSlot == targetSlot
                || amount <= 0) {
            return;
        }
        ClientNetworkSession active = requireActiveSession();
        int stateId = containerId == 0
                ? inventoryTracker.snapshot().getStateId()
                : containerTracker.stateId(containerId);
        ItemStack source = containerId == 0
                ? inventoryTracker.itemAt(sourceSlot)
                : containerTracker.itemAt(containerId, sourceSlot);
        ItemStack target = containerId == 0
                ? inventoryTracker.itemAt(targetSlot)
                : containerTracker.itemAt(containerId, targetSlot);
        if (source == null) return;
        int selected = Math.min(amount, source.getAmount());
        if (selected >= source.getAmount()) {
            moveInventoryItem(containerId, sourceSlot, targetSlot);
            return;
        }
        if (target != null && !ItemStackRules26_2.sameItem(source, target)) {
            return;
        }
        int targetAmount = target == null ? 0 : target.getAmount();
        if (targetAmount + selected > ItemStackRules26_2.maxStackSize(source)) {
            return;
        }
        sendInventoryClick(active, containerId, stateId,
                sourceSlot, ClickItemAction.LEFT_CLICK);
        int returnToSource = source.getAmount() - selected;
        for (int count = 0; count < returnToSource; count++) {
            sendInventoryClick(active, containerId, stateId,
                    sourceSlot, ClickItemAction.RIGHT_CLICK);
        }
        sendInventoryClick(active, containerId, stateId,
                targetSlot, ClickItemAction.LEFT_CLICK);
    }

    private static void sendInventoryLeftClick(
            ClientNetworkSession active, int containerId,
            int stateId, int slot) {
        sendInventoryClick(active, containerId, stateId,
                slot, ClickItemAction.LEFT_CLICK);
    }

    private static void sendInventoryClick(
            ClientNetworkSession active, int containerId,
            int stateId, int slot, ClickItemAction action) {
        active.send(new ServerboundContainerClickPacket(
                containerId, stateId, slot,
                ContainerActionType.CLICK_ITEM,
                action,
                null, Map.of()));
    }

    @Override
    public void quickMoveInventoryItem(int containerId, int slot) {
        if (containerId < 0 || slot < 0) return;
        ClientNetworkSession active = requireActiveSession();
        int stateId = containerId == 0
                ? inventoryTracker.snapshot().getStateId()
                : containerTracker.stateId(containerId);
        ItemStack item = containerId == 0
                ? inventoryTracker.itemAt(slot)
                : containerTracker.itemAt(containerId, slot);
        if (item == null) return;
        active.send(new ServerboundContainerClickPacket(
                containerId, stateId, slot,
                ContainerActionType.SHIFT_CLICK_ITEM,
                ShiftClickItemAction.LEFT_CLICK,
                null, Map.of()));
    }

    @Override
    public void craftInventoryItemOnce(int containerId, int slot) {
        if (containerId <= 0 || slot < 0) return;
        ClientNetworkSession active = requireActiveSession();
        ItemStack result = containerTracker.itemAt(containerId, slot);
        if (result == null) return;
        int destination = containerTracker.firstPlayerDestination(
                containerId, result);
        if (destination < 0) return;
        int stateId = containerTracker.stateId(containerId);
        sendInventoryLeftClick(active, containerId, stateId, slot);
        sendInventoryLeftClick(active, containerId, stateId, destination);
    }

    @Override
    public void renameAnvilItem(int containerId, String name) {
        if (containerId <= 0) return;
        ContainerInventorySnapshot open = containerTracker.snapshot();
        if (!open.isOpen() || !open.isAnvil()
                || open.getContainerId() != containerId) {
            return;
        }
        String safeName = name == null ? "" : name;
        if (safeName.length() > 50) safeName = safeName.substring(0, 50);
        requireActiveSession().send(new ServerboundRenameItemPacket(safeName));
    }

    @Override
    public void closeContainer(int containerId) {
        ClientNetworkSession active = requireActiveSession();
        active.send(new ServerboundContainerClosePacket(containerId));
        listener.onContainerChanged(containerTracker.close(containerId));
    }

    private int nextActionSequence() {
        return actionSequence.updateAndGet(
                value -> value == Integer.MAX_VALUE ? 0 : value + 1);
    }

    private static float blockCursor(double hit, int blockCoordinate) {
        return (float) Math.max(0D, Math.min(1D, hit - blockCoordinate));
    }

    @Override
    public void selectHotbarSlot(int slot) {
        ClientNetworkSession active = requireActiveSession();
        selectHotbarSlot(active, slot);
    }

    @Override
    public void dropHotbarItem(int slot) {
        ClientNetworkSession active = requireActiveSession();
        if (slot < 0 || slot >= PlayerInventorySnapshot.HOTBAR_SIZE
                || inventoryTracker.itemAt(
                        PlayerInventorySnapshot.HOTBAR_START + slot) == null) {
            return;
        }
        selectHotbarSlot(active, slot);
        PlayerInventorySnapshot remaining =
                inventoryTracker.dropOneFromHotbar(slot);
        active.send(new ServerboundPlayerActionPacket(
                PlayerAction.DROP_ITEM,
                Vector3i.ZERO, Direction.DOWN,
                nextActionSequence()));
        listener.onInventoryChanged(remaining);
    }

    @Override
    public void equipHotbarItem(int slot) {
        if (slot < 0 || slot >= PlayerInventorySnapshot.HOTBAR_SIZE
                || inventoryTracker.itemAt(
                        PlayerInventorySnapshot.HOTBAR_START + slot) == null) {
            return;
        }
        equipInventoryItem(0, PlayerInventorySnapshot.HOTBAR_START + slot);
    }

    @Override
    public void equipInventoryItem(int containerId, int slot) {
        ClientNetworkSession active = requireActiveSession();
        ItemStack item = containerId == 0
                ? inventoryTracker.itemAt(slot)
                : containerTracker.itemAt(containerId, slot);
        if (item == null) return;
        String identifier = ItemIdentifiers26_2.identifier(item.getId());
        int equipmentSlot = InventorySlotView.playerEquipmentSlot(identifier);
        if (equipmentSlot < 0) return;
        if (containerId == 0) {
            moveInventoryItem(0, slot, equipmentSlot);
            return;
        }
        int selected = inventoryTracker.snapshot().getSelectedHotbarSlot();
        MoveToHotbarAction hotbarAction = MoveToHotbarAction.values()[selected];
        active.send(new ServerboundContainerClickPacket(
                containerId, containerTracker.stateId(containerId), slot,
                ContainerActionType.MOVE_TO_HOTBAR_SLOT,
                hotbarAction, null, Map.of()));
        MiniMapSnapshot position = miniMapTracker.snapshot();
        active.send(new ServerboundUseItemPacket(
                Hand.MAIN_HAND, nextActionSequence(),
                position.getYaw(), position.getPitch()));
    }

    @Override
    public void placeCreativeItem(
            InventorySlotView item, int hotbarSlot) {
        if (item == null) return;
        int itemId = item.getItemId();
        if (itemId < 0 || itemId >= ItemIdentifiers26_2.size()
                || hotbarSlot < 0
                || hotbarSlot >= PlayerInventorySnapshot.HOTBAR_SIZE) {
            return;
        }
        ClientNetworkSession active = requireActiveSession();
        int targetSlot = PlayerInventorySnapshot.HOTBAR_START + hotbarSlot;
        int amount = ItemStackRules26_2.creativePickAmount(
                ItemIdentifiers26_2.identifier(itemId));
        ItemStack picked = item.toCreativeItemStack(amount);
        active.send(new ServerboundSetCreativeModeSlotPacket(
                (short) targetSlot, picked));
        listener.onInventoryChanged(
                inventoryTracker.setCreativeHotbarItem(hotbarSlot, picked));
    }

    @Override
    public void deleteCreativeInventoryItem(int menuSlot) {
        if (menuSlot < 5 || menuSlot > 45) return;
        ClientNetworkSession active = requireActiveSession();
        active.send(new ServerboundSetCreativeModeSlotPacket(
                (short) menuSlot, null));
        listener.onInventoryChanged(
                inventoryTracker.setCreativeMenuSlot(menuSlot, null));
    }

    @Override
    public void selectStonecutterRecipe(int containerId, int buttonId) {
        ContainerInventorySnapshot open = containerTracker.snapshot();
        if (!open.isOpen() || open.getContainerId() != containerId
                || !"STONECUTTER".equals(open.getMenuType())
                || buttonId < 0
                || buttonId >= open.getStonecutterChoices().size()) return;
        requireActiveSession().send(
                new ServerboundContainerButtonClickPacket(
                        containerId, buttonId));
    }

    @Override
    public void selectLoomPattern(int containerId, int buttonId) {
        ContainerInventorySnapshot open = containerTracker.snapshot();
        if (!open.isOpen() || open.getContainerId() != containerId
                || !"LOOM".equals(open.getMenuType())
                || buttonId < 0
                || buttonId >= open.getLoomPatternChoices().size()) return;
        requireActiveSession().send(
                new ServerboundContainerButtonClickPacket(
                        containerId, buttonId));
    }

    private void selectHotbarSlot(
            ClientNetworkSession active, int slot) {
        if (slot < 0 || slot >= PlayerInventorySnapshot.HOTBAR_SIZE) {
            return;
        }
        active.send(new ServerboundSetCarriedItemPacket(slot));
        listener.onInventoryChanged(inventoryTracker.select(slot));
    }

    @Override
    public boolean isConnected() {
        ClientNetworkSession active = session;
        return ready.get() && active != null && active.isConnected();
    }

    private MinecraftProtocol createProtocol() {
        if (identity.isOnline()) {
            OnlineIdentity online = identity.getOnlineIdentity();
            return new MinecraftProtocol(
                    new GameProfile(online.getProfileId(), online.getProfileName()),
                    online.getAccessToken());
        }

        String username = identity.getOfflineNickname();
        UUID offlineId = UUID.nameUUIDFromBytes(("OfflinePlayer:" + username)
                .getBytes(StandardCharsets.UTF_8));
        return new MinecraftProtocol(new GameProfile(offlineId, username), null);
    }

    private ClientNetworkSession createSession(MinecraftProtocol protocol) {
        if (protocolSpec.getProtocolNumber()
                == ProtocolRegistry.JAVA_26_2.getProtocolNumber()) {
            return ClientNetworkSessionFactory.factory()
                    .setAddress(server.getHost(), server.getPort())
                    .setProtocol(protocol)
                    .create();
        }

        ViaTranslationRuntime.awaitReady();
        ViaTranslationRuntime.useCommandSignatures(commandSignatures);
        return new TranslatedClientNetworkSession(
                InetSocketAddress.createUnresolved(server.getHost(), server.getPort()),
                protocol,
                DefaultPacketHandlerExecutor.createExecutor(),
                null,
                null,
                protocolSpec);
    }

    private void sendCommand(ClientNetworkSession active, String command) throws Exception {
        if (command.isEmpty()) {
            return;
        }
        if (command.length() > 32500) {
            throw new IllegalArgumentException("명령어는 32,500자 이하여야 합니다.");
        }
        SignedChatState signer = signedChat;
        if (signer == null) {
            active.send(new ServerboundChatCommandPacket(command));
            return;
        }
        List<CommandArgument> arguments = commandSignatures.signableArguments(command);
        active.send(signer.createCommandPacket(command, arguments));
    }

    private void handlePacket(Session activeSession, Packet packet) {
        if (packet instanceof ClientboundRegistryDataPacket registry) {
            DynamicRegistryIds26_2.update(
                    registry.getRegistry().asString(), registry.getEntries());
        } else if (packet instanceof ClientboundLoginFinishedPacket loginFinished) {
            serverProfileId = loginFinished.getProfile().getId();
            if (identity.isOnline()) {
                UUID authenticatedId = identity.getOnlineIdentity().getProfileId();
                LOGGER.info("Login profile UUID match="
                        + ProfileKeyPolicy.canUseCertificates(
                                authenticatedId, serverProfileId));
            }
            activeSession.send(clientInformation());
        } else if (packet instanceof ClientboundLoginPacket login) {
            worldGeneration.incrementAndGet();
            resetPlayerInput();
            secureChatRequired = login.isEnforcesSecureChat();
            selfEntityId = login.getEntityId();
            movementAttributes.reset();
            listener.onInventoryChanged(inventoryTracker.clear());
            listener.onContainerChanged(containerTracker.clear());
            listener.onVitalsChanged(vitalsTracker.reset());
            listener.onGameModeChanged(PlayerGameModeView.fromProtocol(
                    login.getCommonPlayerSpawnInfo().getGameMode()));
            abilities = PlayerAbilitiesView.defaults();
            listener.onAbilitiesChanged(abilities);
            listener.onMiniMapChanged(miniMapTracker.reset(
                    login.getEntityId(), serverProfileId));
            // ViaVersion synthesizes the modern configuration phase for old
            // servers. Repeat settings in PLAY so legacy servers always get
            // chat visibility and skin-part preferences.
            activeSession.send(clientInformation());
            if (identity.isOnline()) {
                OnlineIdentity online = identity.getOnlineIdentity();
                if (ProfileKeyPolicy.canUseCertificates(
                        online.getProfileId(), serverProfileId)) {
                    SignedChatState state = new SignedChatState(
                            online.getProfileId(), online.getCertificates());
                    LOGGER.info("Sending 26.2 profile key: v2="
                            + signatureLength(online.getCertificates().getPublicKeySignature())
                            + ", legacy="
                            + signatureLength(online.getCertificates()
                                    .getLegacyPublicKeySignature()));
                    signedChat = state;
                    activeSession.send(state.sessionUpdatePacket());
                } else {
                    // Offline-mode/proxy servers can assign a UUID different
                    // from the authenticated Microsoft profile. That profile
                    // key cannot validate for the server UUID, so the official
                    // client deliberately omits the chat session update too.
                    signedChat = null;
                    LOGGER.info("Skipping profile key for server-assigned UUID");
                }
            }
        } else if (packet instanceof ClientboundRespawnPacket respawn) {
            worldGeneration.incrementAndGet();
            resetPlayerInput();
            cancelJump();
            movementAttributes.reset();
            listener.onInventoryChanged(inventoryTracker.clear());
            listener.onContainerChanged(containerTracker.clear());
            listener.onVitalsChanged(vitalsTracker.reset());
            listener.onGameModeChanged(PlayerGameModeView.fromProtocol(
                    respawn.getCommonPlayerSpawnInfo().getGameMode()));
            listener.onMiniMapChanged(miniMapTracker.clearWorld());
        } else if (packet instanceof ClientboundPlayerPositionPacket position) {
            listener.onMiniMapChanged(miniMapTracker.correctSelfPosition(
                    position.getPosition().getX(),
                    position.getPosition().getY(),
                    position.getPosition().getZ(),
                    position.getYRot(),
                    position.getXRot(),
                    position.getRelatives()));
            activeSession.send(new ServerboundAcceptTeleportationPacket(position.getId()));
            if (ready.compareAndSet(false, true)) {
                listener.onStateChanged(ConnectionState.CONNECTED,
                        secureChatRequired
                                ? "서명 채팅 사용 · " + protocolSpec.getDisplayName()
                                : protocolSpec.getDisplayName());
            }
        } else if (packet instanceof ClientboundPingPacket ping) {
            activeSession.send(new ServerboundPongPacket(ping.getId()));
        } else if (packet instanceof ClientboundCommandsPacket commands) {
            commandSignatures.update(commands);
        } else if (packet instanceof ClientboundCommandSuggestionsPacket suggestions) {
            String requestText = suggestionRequests.remove(suggestions.getTransactionId());
            if (requestText != null && suggestions.getTransactionId() == latestSuggestionId) {
                listener.onCommandSuggestions(new CommandSuggestions(
                        requestText,
                        suggestions.getStart(),
                        suggestions.getLength(),
                        Arrays.asList(suggestions.getMatches())));
            }
        } else if (packet instanceof ClientboundPlayerAbilitiesPacket packetAbilities) {
            abilities = new PlayerAbilitiesView(
                    packetAbilities.isInvincible(),
                    packetAbilities.isCanFly(),
                    packetAbilities.isFlying(),
                    packetAbilities.isCreative(),
                    packetAbilities.getFlySpeed(),
                    packetAbilities.getWalkSpeed());
            resetFlightVelocity();
            if (abilities.isFlying()) {
                cancelJump();
            }
            listener.onAbilitiesChanged(abilities);
        } else if (packet instanceof ClientboundGameEventPacket gameEvent
                && gameEvent.getNotification() == GameEvent.CHANGE_GAME_MODE
                && gameEvent.getValue() instanceof GameMode gameMode) {
            listener.onGameModeChanged(
                    PlayerGameModeView.fromProtocol(gameMode));
        } else if (packet instanceof ClientboundUpdateAttributesPacket attributes
                && attributes.getEntityId() == selfEntityId) {
            movementAttributes.apply(attributes.getAttributes());
            listener.onVitalsChanged(
                    vitalsTracker.applyAttributes(attributes.getAttributes()));
        } else if (packet instanceof ClientboundSetHealthPacket health) {
            listener.onVitalsChanged(vitalsTracker.apply(health));
        } else if (packet instanceof ClientboundSetExperiencePacket experience) {
            listener.onContainerChanged(containerTracker.setExperienceLevel(
                    experience.getLevel()));
        } else if (packet instanceof ClientboundUpdateRecipesPacket recipes) {
            listener.onContainerChanged(containerTracker.apply(recipes));
        } else if (packet instanceof ClientboundOpenScreenPacket screen) {
            listener.onContainerChanged(containerTracker.open(screen));
        } else if (packet instanceof ClientboundOpenBookPacket openBook) {
            BookView book = inventoryTracker.book(openBook.getHand());
            if (book != null) {
                long now = System.currentTimeMillis();
                boolean alreadyOpenedLocally = locallyOpenedBookSlot
                        == book.getInventorySlot()
                        && now - locallyOpenedBookAtMillis < 1_500L;
                locallyOpenedBookAtMillis = 0L;
                locallyOpenedBookSlot = -1;
                if (!alreadyOpenedLocally) listener.onBookOpened(book);
            }
        } else if (packet instanceof ClientboundContainerClosePacket close) {
            listener.onContainerChanged(containerTracker.close(close));
        } else if (packet instanceof ClientboundContainerSetDataPacket data) {
            listener.onContainerChanged(containerTracker.apply(data));
        } else if (packet instanceof ClientboundContainerSetContentPacket inventory) {
            ContainerInventorySnapshot container =
                    containerTracker.apply(inventory);
            PlayerInventorySnapshot playerInventory =
                    inventory.getContainerId() == 0
                            ? inventoryTracker.apply(inventory)
                            : inventoryTracker.applyOpenContainer(
                                    inventory,
                                    containerTracker.containerSlotCount(
                                            inventory.getContainerId()));
            listener.onInventoryChanged(playerInventory);
            listener.onContainerChanged(container);
        } else if (packet instanceof ClientboundContainerSetSlotPacket slot) {
            ContainerInventorySnapshot container =
                    containerTracker.apply(slot);
            PlayerInventorySnapshot playerInventory =
                    slot.getContainerId() == 0
                            || slot.getContainerId() == -2
                            ? inventoryTracker.apply(slot)
                            : inventoryTracker.applyOpenContainer(
                                    slot,
                                    containerTracker.containerSlotCount(
                                            slot.getContainerId()));
            listener.onInventoryChanged(playerInventory);
            listener.onContainerChanged(container);
        } else if (packet instanceof ClientboundSetPlayerInventoryPacket slot) {
            listener.onInventoryChanged(inventoryTracker.apply(slot));
        } else if (packet instanceof ClientboundPlayerInfoUpdatePacket update) {
            List<PlayerView> updatedPlayers = playerTracker.apply(update);
            listener.onPlayersChanged(updatedPlayers);
            List<PlayerView> worldPlayers = List.copyOf(updatedPlayers);
            submitWorldUpdate(() -> miniMapTracker.updatePlayers(worldPlayers));
        } else if (packet instanceof ClientboundPlayerInfoRemovePacket remove) {
            List<PlayerView> updatedPlayers = playerTracker.apply(remove);
            listener.onPlayersChanged(updatedPlayers);
            List<PlayerView> worldPlayers = List.copyOf(updatedPlayers);
            submitWorldUpdate(() -> miniMapTracker.updatePlayers(worldPlayers));
        } else if (packet instanceof ClientboundLevelChunkWithLightPacket chunk) {
            int chunkX = chunk.getX();
            int chunkZ = chunk.getZ();
            byte[] chunkData = chunk.getChunkData().clone();
            long[] heightmap = chunk.getHeightMaps().get(HeightmapTypes.WORLD_SURFACE);
            if (heightmap == null) {
                heightmap = chunk.getHeightMaps().get(HeightmapTypes.MOTION_BLOCKING);
            }
            long[] surfaceHeightmap = heightmap == null ? null : heightmap.clone();
            var blockEntities = chunk.getBlockEntities().clone();
            submitWorldUpdate(() -> {
                miniMapTracker.addChunk(
                        chunkX, chunkZ, chunkData, surfaceHeightmap);
                return miniMapTracker.updateChunkBlockEntities(
                        chunkX, chunkZ, blockEntities);
            });
        } else if (packet instanceof ClientboundForgetLevelChunkPacket chunk) {
            int chunkX = chunk.getX();
            int chunkZ = chunk.getZ();
            submitWorldUpdate(() -> miniMapTracker.removeChunk(chunkX, chunkZ));
        } else if (packet instanceof ClientboundBlockUpdatePacket update) {
            var entry = update.getEntry();
            submitWorldUpdate(
                    () -> miniMapTracker.updateBlock(entry), true);
        } else if (packet instanceof ClientboundSectionBlocksUpdatePacket updates) {
            var entries = updates.getEntries().clone();
            submitWorldUpdate(
                    () -> miniMapTracker.updateBlocks(entries), true);
        } else if (packet instanceof ClientboundBlockEntityDataPacket data) {
            int blockX = data.getPosition().getX();
            int blockY = data.getPosition().getY();
            int blockZ = data.getPosition().getZ();
            submitWorldUpdate(() -> miniMapTracker.updateBlockEntity(
                    blockX, blockY, blockZ,
                    data.getType(), data.getNbt()), true);
        } else if (packet instanceof ClientboundBlockEventPacket event
                && event.getValue() instanceof ChestValue chest) {
            int blockX = event.getPosition().getX();
            int blockY = event.getPosition().getY();
            int blockZ = event.getPosition().getZ();
            int viewers = chest.getViewers();
            submitWorldUpdate(() -> miniMapTracker.updateChestViewers(
                    blockX, blockY, blockZ, viewers));
        } else if (packet instanceof ClientboundHurtAnimationPacket hurt) {
            int entityId = hurt.getId();
            long now = System.currentTimeMillis();
            submitWorldUpdate(() -> miniMapTracker.animateEntityHurt(
                    entityId, now), true);
        } else if (packet instanceof ClientboundDamageEventPacket damage) {
            int entityId = damage.getEntityId();
            long now = System.currentTimeMillis();
            submitWorldUpdate(() -> miniMapTracker.animateEntityHurt(
                    entityId, now), true);
        } else if (packet instanceof ClientboundEntityEventPacket event
                && isHurtEvent(event.getEvent())) {
            int entityId = event.getEntityId();
            long now = System.currentTimeMillis();
            submitWorldUpdate(() -> miniMapTracker.animateEntityHurt(
                    entityId, now), true);
        } else if (packet instanceof ClientboundAddEntityPacket entity) {
            int entityId = entity.getEntityId();
            double x = entity.getX();
            double y = entity.getY();
            double z = entity.getZ();
            float entityYaw = entity.getYaw();
            if (entity.getType() == EntityType.PLAYER) {
                UUID entityUuid = entity.getUuid();
                submitWorldUpdate(() -> miniMapTracker.addPlayer(
                        entityId, entityUuid, x, y, z, entityYaw));
            } else {
                String typeIdentifier = entity.getType().name().toLowerCase();
                MiniMapEntity.Kind kind = MiniMapEntity.classify(
                        typeIdentifier, entity.getType().isProjectile());
                submitWorldUpdate(() -> miniMapTracker.addEntity(
                        entityId, kind, typeIdentifier,
                        x, y, z, entityYaw));
            }
        } else if (packet instanceof ClientboundSetEntityDataPacket data) {
            int entityId = data.getEntityId();
            for (EntityMetadata<?, ?> metadata : data.getMetadata()) {
                Object value = metadata.getValue();
                if (metadata.getType() == MetadataTypes.ITEM_STACK
                        && value instanceof ItemStack item) {
                    int itemId = item.getId();
                    submitWorldUpdate(() ->
                            miniMapTracker.updateEntityItem(entityId, itemId));
                    break;
                }
            }
        } else if (packet instanceof ClientboundSetPassengersPacket passengers) {
            int vehicleId = passengers.getEntityId();
            int[] passengerIds = passengers.getPassengerIds().clone();
            submitWorldUpdate(() -> miniMapTracker.setPassengers(
                    vehicleId, passengerIds), true);
        } else if (packet instanceof ClientboundMoveVehiclePacket vehicle) {
            double x = vehicle.getPosition().getX();
            double y = vehicle.getPosition().getY();
            double z = vehicle.getPosition().getZ();
            float vehicleYaw = vehicle.getYRot();
            submitWorldMotion(() -> miniMapTracker.moveControlledVehicle(
                    x, y, z, vehicleYaw));
        } else if (packet instanceof ClientboundMoveEntityPosRotPacket movement) {
            int entityId = movement.getEntityId();
            double x = movement.getMoveX();
            double y = movement.getMoveY();
            double z = movement.getMoveZ();
            float entityYaw = movement.getYaw();
            submitWorldMotion(() -> miniMapTracker.moveEntityAndRotate(
                    entityId, x, y, z, entityYaw));
        } else if (packet instanceof ClientboundMoveEntityPosPacket movement) {
            int entityId = movement.getEntityId();
            double x = movement.getMoveX();
            double y = movement.getMoveY();
            double z = movement.getMoveZ();
            submitWorldMotion(() -> miniMapTracker.moveEntity(entityId, x, y, z));
        } else if (packet instanceof ClientboundMoveEntityRotPacket rotation) {
            int entityId = rotation.getEntityId();
            float entityYaw = rotation.getYaw();
            submitWorldMotion(() -> miniMapTracker.rotateEntity(
                    entityId, entityYaw));
        } else if (packet instanceof ClientboundRotateHeadPacket rotation) {
            int entityId = rotation.getEntityId();
            float entityYaw = rotation.getHeadYaw();
            submitWorldMotion(() -> miniMapTracker.rotateEntity(
                    entityId, entityYaw));
        } else if (packet instanceof ClientboundEntityPositionSyncPacket synced) {
            int entityId = synced.getId();
            double x = synced.getPosition().getX();
            double y = synced.getPosition().getY();
            double z = synced.getPosition().getZ();
            float entityYaw = synced.getYRot();
            boolean onGround = synced.isOnGround();
            submitWorldMotion(() -> miniMapTracker.setEntityPosition(
                    entityId, x, y, z, entityYaw, onGround));
        } else if (packet instanceof ClientboundTeleportEntityPacket teleport) {
            int entityId = teleport.getId();
            double x = teleport.getPosition().getX();
            double y = teleport.getPosition().getY();
            double z = teleport.getPosition().getZ();
            float entityYaw = teleport.getYRot();
            List<PositionElement> relativeElements = teleport.getRelatives();
            List<PositionElement> relatives = relativeElements == null
                    ? List.of() : List.copyOf(relativeElements);
            boolean onGround = teleport.isOnGround();
            submitWorldMotion(() -> miniMapTracker.teleportEntity(
                    entityId, x, y, z, entityYaw, relatives, onGround));
        } else if (packet instanceof ClientboundRemoveEntitiesPacket removed) {
            int[] entityIds = removed.getEntityIds().clone();
            submitWorldUpdate(() -> miniMapTracker.removeEntities(entityIds));
        } else if (packet instanceof ClientboundPlayerChatPacket chat) {
            SignedChatState signer = signedChat;
            if (signer != null) {
                signer.observe(chat.getMessageSignature());
                int count = signer.takePendingAckCountIfRequired();
                if (count > 0) {
                    activeSession.send(new ServerboundChatAckPacket(count));
                }
            }
            String content = chat.getUnsignedContent() != null
                    ? ComponentText.legacy(chat.getUnsignedContent()) : chat.getContent();
            listener.onChat(new ChatLine(
                    chat.getTimeStamp(),
                    ChatLine.Kind.PLAYER,
                    ComponentText.legacy(chat.getName()),
                    content));
        } else if (packet instanceof ClientboundDisguisedChatPacket chat) {
            listener.onChat(new ChatLine(
                    System.currentTimeMillis(),
                    ChatLine.Kind.PLAYER,
                    ComponentText.legacy(chat.getName()),
                    ComponentText.legacy(chat.getMessage())));
        } else if (packet instanceof ClientboundSystemChatPacket chat
                && !chat.isOverlay()) {
            String message = SystemChatFilter.displayText(chat.getContent());
            if (message != null) {
                listener.onChat(new ChatLine(
                        System.currentTimeMillis(),
                        SystemChatFilter.isPlayerPresence(chat.getContent())
                                ? ChatLine.Kind.PRESENCE : ChatLine.Kind.SYSTEM,
                        "서버",
                        message));
            }
        }
    }

    private static boolean isHurtEvent(EntityEvent event) {
        return event == EntityEvent.LIVING_HURT
                || event == EntityEvent.LIVING_HURT_THORNS
                || event == EntityEvent.LIVING_DROWN
                || event == EntityEvent.LIVING_BURN
                || event == EntityEvent.LIVING_HURT_SWEET_BERRY_BUSH
                || event == EntityEvent.LIVING_FREEZE
                || event == EntityEvent.ARMOR_STAND_HIT;
    }

    private void submitWorldUpdate(WorldUpdate update) {
        submitWorldUpdate(update, false);
    }

    private void submitWorldUpdate(
            WorldUpdate update, boolean refreshGroundSupport) {
        int generation = worldGeneration.get();
        try {
            worldWorker.execute(() -> {
                if (generation != worldGeneration.get()) return;
                MiniMapSnapshot updated = update.run();
                boolean lostGround = refreshGroundSupport
                        && miniMapTracker.loseGroundIfUnsupported();
                if (lostGround) {
                    updated = miniMapTracker.snapshot();
                }
                if (generation == worldGeneration.get()) {
                    listener.onMiniMapChanged(updated);
                    if (lostGround && !abilities.isFlying()) {
                        startVerticalMotion(0D, false);
                    }
                }
            });
        } catch (RejectedExecutionException ignored) {
            // The connection is already shutting down.
        }
    }

    private void submitWorldMotion(Runnable update) {
        int generation = worldGeneration.get();
        try {
            worldWorker.execute(() -> {
                if (generation != worldGeneration.get()) return;
                miniMapTracker.runWithoutSnapshot(update);
                long now = System.nanoTime();
                if (generation == worldGeneration.get()
                        && now - lastWorldMotionDispatchNanos
                        >= WORLD_MOTION_DISPATCH_NANOS) {
                    lastWorldMotionDispatchNanos = now;
                    listener.onMiniMapChanged(miniMapTracker.snapshot());
                }
            });
        } catch (RejectedExecutionException ignored) {
            // The connection is already shutting down.
        }
    }

    private void shutdownWorldWorker() {
        worldGeneration.incrementAndGet();
        worldWorker.shutdownNow();
    }

    private static int signatureLength(byte[] signature) {
        return signature == null ? 0 : signature.length;
    }

    private ClientNetworkSession requireActiveSession() {
        ClientNetworkSession active = session;
        if (!ready.get() || active == null || !active.isConnected()) {
            throw new IllegalStateException("서버 연결이 완료되지 않았습니다.");
        }
        return active;
    }

    private void setMovementInput(
            ClientNetworkSession active, double x, double z) {
        boolean forward = z < -0.13D;
        boolean backward = z > 0.13D;
        boolean left = x > 0.13D;
        boolean right = x < -0.13D;
        synchronized (this) {
            if (inputForward == forward
                    && inputBackward == backward
                    && inputLeft == left
                    && inputRight == right) return;
            inputForward = forward;
            inputBackward = backward;
            inputLeft = left;
            inputRight = right;
            sendPlayerInput(active);
        }
    }

    private void sendPlayerInput(ClientNetworkSession active) {
        active.send(new ServerboundPlayerInputPacket(
                inputForward,
                inputBackward,
                inputLeft,
                inputRight,
                inputJump,
                inputShift,
                false));
    }

    private synchronized void resetPlayerInput() {
        entityAttackSequence.incrementAndGet();
        activeAttackEntityId = -1;
        activeDigTarget = null;
        inputForward = false;
        inputBackward = false;
        inputLeft = false;
        inputRight = false;
        inputJump = false;
        inputShift = false;
        climbingLastTick = false;
        ladderClimbPrimed = false;
        ladderTopLandingPending = false;
        ladderTopDescentRequested = false;
        resetFlightVelocity();
    }

    private static void sendPosition(ClientNetworkSession active, MiniMapSnapshot position) {
        sendPosition(active, position, false);
    }

    private static void sendPosition(
            ClientNetworkSession active, MiniMapSnapshot position,
            boolean horizontalCollision) {
        active.send(new ServerboundMovePlayerPosRotPacket(
                position.isOnGround(),
                horizontalCollision,
                position.getSelfX(),
                position.getSelfY(),
                position.getSelfZ(),
                position.getYaw(),
                position.getPitch()));
    }

    private static void sendMountedPosition(
            ClientNetworkSession active, MiniMapSnapshot rider,
            MiniMapTracker.VehicleState vehicle) {
        // Vanilla sends only the rider's rotation while mounted. Sending the
        // rider coordinates here makes a remote observer see the player body
        // move independently even though the passenger relationship remains.
        active.send(new ServerboundMovePlayerRotPacket(
                rider.isOnGround(), false,
                rider.getYaw(), rider.getPitch()));
        active.send(new ServerboundMoveVehiclePacket(
                Vector3d.from(vehicle.x(), vehicle.y(), vehicle.z()),
                vehicle.yaw(), 0F, vehicle.onGround()));
    }

    private void moveVerticallyNow(ClientNetworkSession active, double deltaY) {
        boolean wasFlying = abilities.isFlying();
        MiniMapSnapshot moved = miniMapTracker.moveSelfVertically(deltaY);
        sendPosition(active, moved);
        listener.onMiniMapChanged(moved);
        if (shouldStopFlyingAfterDescent(
                wasFlying, deltaY, moved.isOnGround())) {
            abilities = abilities.withFlying(false);
            active.send(new ServerboundPlayerAbilitiesPacket(false));
            cancelJump();
            resetFlightVelocity();
            listener.onAbilitiesChanged(abilities);
        }
    }

    static double effectiveFlySpeed(float flySpeed) {
        return flySpeed > 0F ? flySpeed : DEFAULT_FLY_SPEED;
    }

    static FlightAxisStep flightAxisStep(
            double retainedVelocity, double input,
            double acceleration, double drag) {
        double displacement = retainedVelocity + input * acceleration;
        return new FlightAxisStep(displacement, displacement * drag);
    }

    private double nextFlightVerticalDisplacement(double direction) {
        FlightAxisStep step = flightAxisStep(
                flightVelocityY, direction,
                effectiveFlySpeed(abilities.getFlySpeed()) * 3D,
                FLIGHT_VERTICAL_DRAG);
        flightVelocityY = step.retainedVelocity();
        return step.displacement();
    }

    private void resetFlightHorizontalVelocity() {
        flightVelocityX = 0D;
        flightVelocityZ = 0D;
    }

    private void resetFlightVelocity() {
        flightVelocityX = 0D;
        flightVelocityY = 0D;
        flightVelocityZ = 0D;
    }

    static boolean shouldStopFlyingAfterDescent(
            boolean flying, double deltaY, boolean onGround) {
        return flying && deltaY < 0D && onGround;
    }

    private synchronized ScheduledExecutorService movementScheduler() {
        if (movementScheduler == null || movementScheduler.isShutdown()) {
            movementScheduler = BackgroundExecutors.scheduled("player-movement");
        }
        return movementScheduler;
    }

    private synchronized void startVerticalMotion(double initialVelocity, boolean replace) {
        if (verticalMotionRunning && !replace) return;
        int sequence = verticalSequence.incrementAndGet();
        verticalMotionRunning = true;
        scheduleVerticalTick(sequence, initialVelocity);
    }

    private void scheduleVerticalTick(int sequence, double velocity) {
        movementScheduler().schedule(() -> {
            ClientNetworkSession current = session;
            if (verticalSequence.get() != sequence || current == null
                    || !current.isConnected()) {
                finishVerticalMotion(sequence);
                return;
            }
            MiniMapSnapshot before =
                    miniMapTracker.settleOnSupportIfClose(0.1D);
            MovementEnvironment environment = miniMapTracker.movementEnvironment();
            boolean ladderBelow =
                    miniMapTracker.isClimbableImmediatelyBelow(1.05D);
            if (shouldSettleAtLadderTop(
                    ladderTopLandingPending, environment, ladderBelow)) {
                MiniMapSnapshot landed =
                        miniMapTracker.setSelfY(before.getSelfY(), true);
                ladderTopLandingPending = false;
                sendPosition(current, landed);
                listener.onMiniMapChanged(landed);
                finishVerticalMotion(sequence);
                return;
            }
            MovementEnvironment verticalEnvironment = environment;
            if (velocity <= 0D && !environment.isFluid()
                    && !environment.isClimbable()
                    && ladderBelow) {
                // At the upper edge a player's feet can be just above the
                // last ladder block, so the ordinary body probe temporarily
                // reports air. Treat that short entry region as ladder too;
                // otherwise normal gravity builds up and causes one large
                // downward step before the ladder is detected again.
                verticalEnvironment =
                        new MovementEnvironment(false, false, true, false);
            }
            if (abilities.isFlying()) {
                finishVerticalMotion(sequence);
                return;
            }
            if (inputShift && verticalEnvironment.isClimbable()
                    && !verticalEnvironment.isScaffolding()) {
                finishVerticalMotion(sequence);
                return;
            }
            if (before.isOnGround() && velocity <= 0D
                    && !verticalEnvironment.isFluid()
                    && (!verticalEnvironment.isClimbable() || !inputJump)) {
                finishVerticalMotion(sequence);
                return;
            }
            if (!environment.isClimbable()
                    && verticalEnvironment.isClimbable()) {
                MiniMapSnapshot aligned =
                        miniMapTracker.alignForLadderTopDescent(1.05D, 0.12D);
                if (Math.hypot(
                        aligned.getSelfX() - before.getSelfX(),
                        aligned.getSelfZ() - before.getSelfZ()) > 0.001D) {
                    sendPosition(current, aligned);
                    listener.onMiniMapChanged(aligned);
                    scheduleVerticalTick(
                            sequence,
                            limitVerticalVelocity(
                                    verticalEnvironment, velocity));
                    return;
                }
            }
            double appliedVelocity =
                    limitVerticalVelocity(verticalEnvironment, velocity);
            MiniMapSnapshot moved =
                    miniMapTracker.moveSelfVertically(appliedVelocity);
            sendPosition(current, moved);
            listener.onMiniMapChanged(moved);
            if (moved.isOnGround() && appliedVelocity <= 0D
                    && !verticalEnvironment.isFluid()
                    && (!verticalEnvironment.isClimbable() || !inputJump)) {
                finishVerticalMotion(sequence);
                return;
            }
            double nextVelocity =
                    nextVerticalVelocity(
                            verticalEnvironment, appliedVelocity,
                            inputJump, inputShift);
            scheduleVerticalTick(sequence, nextVelocity);
        }, PHYSICS_TICK_MS, TimeUnit.MILLISECONDS);
    }

    static double limitVerticalVelocity(
            MovementEnvironment environment, double velocity) {
        if (environment.isClimbable() && !environment.isScaffolding()) {
            return Math.max(CLIMB_FALL_LIMIT, velocity);
        }
        return velocity;
    }

    static double nextVerticalVelocity(
            MovementEnvironment environment, double velocity,
            boolean jumpHeld, boolean shiftHeld) {
        if (environment.isLava()) {
            return jumpHeld ? 0.06D : (velocity - SWIM_GRAVITY) * LAVA_DRAG;
        }
        if (environment.isWater()) {
            return jumpHeld ? 0.1D : (velocity - SWIM_GRAVITY) * SWIM_DRAG;
        }
        if (environment.isClimbable()) {
            if (shiftHeld) return 0D;
            return jumpHeld
                    ? SPECIAL_ASCENT_STEP
                    : Math.max(CLIMB_FALL_LIMIT,
                            (velocity - GRAVITY) * AIR_DRAG);
        }
        return (velocity - GRAVITY) * AIR_DRAG;
    }

    private synchronized void finishVerticalMotion(int sequence) {
        if (verticalSequence.get() == sequence) {
            verticalMotionRunning = false;
        }
    }

    private void cancelJump() {
        verticalSequence.incrementAndGet();
        verticalMotionRunning = false;
    }

    private synchronized void shutdownMovementScheduler() {
        ScheduledExecutorService scheduler = movementScheduler;
        movementScheduler = null;
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    private static ServerboundClientInformationPacket clientInformation() {
        return new ServerboundClientInformationPacket(
                "ko_kr",
                CLIENT_VIEW_DISTANCE_CHUNKS,
                ChatVisibility.FULL,
                true,
                Arrays.asList(SkinPart.values()),
                HandPreference.RIGHT_HAND,
                false,
                true,
                ParticleStatus.MINIMAL);
    }

    @FunctionalInterface
    private interface WorldUpdate {
        MiniMapSnapshot run();
    }

    record FlightAxisStep(double displacement, double retainedVelocity) { }

    record HorizontalInput(double x, double z) { }

}
