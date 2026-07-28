package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import com.dudal.minecraftchat.protocol.BlockRenderShape26_2;
import com.dudal.minecraftchat.protocol.CommonBlockRenderState26_2;
import com.dudal.minecraftchat.protocol.EntityDimensions26_2;
import com.dudal.minecraftchat.protocol.MiniMapEntity;
import com.dudal.minecraftchat.protocol.MiniMapPlayer;
import com.dudal.minecraftchat.protocol.MiniMapSnapshot;
import com.dudal.minecraftchat.protocol.OfficialBlockModels26_2;
import com.dudal.minecraftchat.protocol.RedstoneRenderState26_2;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Small on-demand voxel renderer for the player's current first-person view.
 *
 * <p>It intentionally uses flat block colors instead of texture atlases and
 * only rebuilds nearby exposed faces when terrain or the mesh origin changes.
 * Static scenes consume no continuous render loop.</p>
 */
public final class FirstPersonWorldView extends GLSurfaceView {
    private static final int RENDER_SCALE_DIVISOR = 2;
    private static final float LOOK_SENSITIVITY = 0.20F;
    private static final long LOOK_PACKET_INTERVAL_MS = 45L;
    private static final long ENTITY_MESH_INTERVAL_MS = 125L;
    private static final long MINECART_MESH_INTERVAL_MS = 32L;
    private static final int BREAK_STAGE_COUNT = 10;
    private final WorldRenderer worldRenderer;
    private final MinecraftItemIconLoader itemIconLoader;
    private final Set<String> requestedEntityIcons = new HashSet<>();
    private final float touchSlop;
    private OnLookChangeListener lookChangeListener;
    private float cameraYaw;
    private float cameraPitch;
    private float downX;
    private float downY;
    private float lastTouchX;
    private float lastTouchY;
    private long lastLookDispatchMillis;
    private long holdCameraUntilMillis;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private boolean cameraInitialized;
    private boolean touchActive;
    private boolean draggingLook;
    private boolean renderFrameScheduled;
    private long scheduledRenderAtMillis;
    private final Runnable scheduledRender = () -> {
        synchronized (FirstPersonWorldView.this) {
            renderFrameScheduled = false;
            scheduledRenderAtMillis = 0L;
        }
        if (getWindowToken() != null && getVisibility() == VISIBLE) {
            requestRender();
        }
    };

    public FirstPersonWorldView(Context context) {
        super(context);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setEGLContextClientVersion(2);
        setEGLConfigChooser(5, 6, 5, 0, 16, 0);
        // The controls tab creates a fresh renderer when reopened. Keeping a
        // discarded tab's EGL context alive only retains its GL allocations.
        setPreserveEGLContextOnPause(false);
        setClickable(true);
        worldRenderer = new WorldRenderer();
        itemIconLoader = MinecraftItemIconLoader.get(context);
        setRenderer(worldRenderer);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
        MinecraftGuiTextureLoader textureLoader =
                MinecraftGuiTextureLoader.get(context);
        for (int stage = 0; stage < BREAK_STAGE_COUNT; stage++) {
            int breakStage = stage;
            textureLoader.load(
                    "block/destroy_stage_" + stage + ".png",
                    (path, bitmap) -> {
                        worldRenderer.setBreakBitmap(breakStage, bitmap);
                        requestRender();
                    });
        }
    }

    public void setOnLookChangeListener(OnLookChangeListener listener) {
        lookChangeListener = listener;
    }

    public void setSnapshot(MiniMapSnapshot snapshot) {
        MiniMapSnapshot safe =
                snapshot == null ? MiniMapSnapshot.empty() : snapshot;
        long now = SystemClock.uptimeMillis();
        if (safe.isPositionKnown()
                && (!cameraInitialized
                || !touchActive && now >= holdCameraUntilMillis)) {
            cameraYaw = safe.getYaw();
            cameraPitch = safe.getPitch();
            cameraInitialized = true;
        }
        worldRenderer.setSnapshot(safe);
        requestWorldItemIcons(safe);
        worldRenderer.setCameraRotation(cameraYaw, cameraPitch);
        requestRender();
    }

    private void requestWorldItemIcons(MiniMapSnapshot snapshot) {
        HashSet<String> identifiers = new HashSet<>(
                snapshot.getDisplayedBlockEntityItemIdentifiers());
        for (MiniMapEntity entity : snapshot.getEntities()) {
            if (entity.getKind() != MiniMapEntity.Kind.ITEM) continue;
            identifiers.add(entity.getItemIdentifier());
        }
        for (String rawIdentifier : identifiers) {
            String identifier = MinecraftItemIconLoader.normalizeIdentifier(
                    rawIdentifier);
            if (identifier == null
                    || worldRenderer.hasItemBitmap(identifier)
                    || !requestedEntityIcons.add(identifier)) {
                continue;
            }
            itemIconLoader.load(identifier, (loadedIdentifier, bitmap) -> {
                requestedEntityIcons.remove(loadedIdentifier);
                if (bitmap != null && !bitmap.isRecycled()) {
                    worldRenderer.setItemBitmap(loadedIdentifier, bitmap);
                    requestRender();
                }
            });
        }
    }

    public void setBreakingProgress(float progress) {
        worldRenderer.setBreakingProgress(
                Math.max(0F, Math.min(1F, progress)));
        requestRender();
    }

    private synchronized void scheduleRenderFrame(long delayMillis) {
        long due = SystemClock.uptimeMillis() + Math.max(1L, delayMillis);
        if (renderFrameScheduled && due >= scheduledRenderAtMillis) return;
        if (renderFrameScheduled) removeCallbacks(scheduledRender);
        renderFrameScheduled = true;
        scheduledRenderAtMillis = due;
        postDelayed(scheduledRender,
                Math.max(1L, due - SystemClock.uptimeMillis()));
    }

    private synchronized void cancelRenderFrame() {
        if (renderFrameScheduled) removeCallbacks(scheduledRender);
        renderFrameScheduled = false;
        scheduledRenderAtMillis = 0L;
    }

    @Override
    public void onPause() {
        cancelRenderFrame();
        super.onPause();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelRenderFrame();
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0);
                downX = lastTouchX = event.getX();
                downY = lastTouchY = event.getY();
                touchActive = true;
                draggingLook = false;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                int pointerIndex = event.findPointerIndex(activePointerId);
                if (pointerIndex < 0) return true;
                float x = event.getX(pointerIndex);
                float y = event.getY(pointerIndex);
                if (!draggingLook
                        && Math.hypot(x - downX, y - downY) >= touchSlop) {
                    draggingLook = true;
                }
                if (draggingLook) {
                    rotateCamera(
                            (x - lastTouchX) * LOOK_SENSITIVITY,
                            (y - lastTouchY) * LOOK_SENSITIVITY,
                            false);
                }
                lastTouchX = x;
                lastTouchY = y;
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                if (draggingLook) {
                    dispatchLook(true);
                } else {
                    // A short tap is intentionally left action-free. It is
                    // reserved for the future block placement gesture.
                    performClick();
                }
                finishTouch();
                return true;
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                finishTouch();
                return true;
            }
            default -> {
                return true;
            }
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void rotateCamera(float deltaYaw, float deltaPitch, boolean forceSend) {
        if (!cameraInitialized) return;
        cameraYaw = wrapYaw(cameraYaw + deltaYaw);
        cameraPitch = Math.max(-89.9F,
                Math.min(89.9F, cameraPitch + deltaPitch));
        holdCameraUntilMillis = SystemClock.uptimeMillis() + 300L;
        worldRenderer.setCameraRotation(cameraYaw, cameraPitch);
        requestRender();
        dispatchLook(forceSend);
    }

    private void dispatchLook(boolean force) {
        OnLookChangeListener listener = lookChangeListener;
        if (listener == null || !cameraInitialized) return;
        long now = SystemClock.uptimeMillis();
        if (!force && now - lastLookDispatchMillis < LOOK_PACKET_INTERVAL_MS) {
            return;
        }
        lastLookDispatchMillis = now;
        listener.onLookChanged(cameraYaw, cameraPitch);
    }

    private void finishTouch() {
        touchActive = false;
        draggingLook = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        holdCameraUntilMillis = SystemClock.uptimeMillis() + 300L;
        getParent().requestDisallowInterceptTouchEvent(false);
    }

    private static float wrapYaw(float value) {
        float wrapped = value % 360F;
        if (wrapped <= -180F) wrapped += 360F;
        if (wrapped > 180F) wrapped -= 360F;
        return wrapped;
    }

    @Override
    protected void onSizeChanged(int width, int height,
                                 int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width > 0 && height > 0) {
            getHolder().setFixedSize(
                    Math.max(1, width / RENDER_SCALE_DIVISOR),
                    Math.max(1, height / RENDER_SCALE_DIVISOR));
        }
    }

    public interface OnLookChangeListener {
        void onLookChanged(float yaw, float pitch);
    }

    private final class WorldRenderer implements Renderer {
        private static final int HORIZONTAL_RADIUS = 18;
        private static final int VERTICAL_RADIUS_DOWN = 14;
        private static final int VERTICAL_RADIUS_UP = 12;
        private static final int ORIGIN_GRID = 4;
        private static final int FLOATS_PER_VERTEX = 6;
        private static final int BYTES_PER_FLOAT = 4;
        private static final int STRIDE =
                FLOATS_PER_VERTEX * BYTES_PER_FLOAT;
        private static final int BREAK_FLOATS_PER_VERTEX = 5;
        private static final int BREAK_STRIDE =
                BREAK_FLOATS_PER_VERTEX * BYTES_PER_FLOAT;
        private static final float EYE_HEIGHT = 1.62F;
        private static final long CHEST_ANIMATION_MILLIS = 280L;
        /** Vanilla LivingEntity hurtTime lasts ten 20 Hz game ticks. */
        private static final long HURT_FLASH_MILLIS = 500L;
        private static final int[][] OFFICIAL_CUBE_FACES = {
                {3, 7, 6, 2}, // top
                {0, 1, 5, 4}, // bottom
                {0, 3, 2, 1}, // north
                {4, 5, 6, 7}, // south
                {0, 4, 7, 3}, // west
                {1, 2, 6, 5}  // east
        };
        private static final float[] OFFICIAL_FACE_SHADE = {
                1.08F, 0.64F, 0.86F, 0.93F, 0.76F, 0.82F
        };
        private static final float[] SKY = {
                0.43F, 0.56F, 0.70F, 1F
        };

        private static final String VERTEX_SHADER = """
                uniform mat4 uMvp;
                uniform vec3 uEye;
                attribute vec3 aPosition;
                attribute vec3 aColor;
                varying vec3 vColor;
                varying float vDistance;
                void main() {
                    gl_Position = uMvp * vec4(aPosition, 1.0);
                    vColor = aColor;
                    vDistance = distance(aPosition, uEye);
                }
                """;

        private static final String FRAGMENT_SHADER = """
                precision mediump float;
                uniform vec3 uSky;
                varying vec3 vColor;
                varying float vDistance;
                void main() {
                    float fog = smoothstep(13.0, 25.0, vDistance);
                    gl_FragColor = vec4(mix(vColor, uSky, fog), 1.0);
                }
                """;

        private static final String BREAK_VERTEX_SHADER = """
                uniform mat4 uMvp;
                attribute vec3 aPosition;
                attribute vec2 aTexCoord;
                varying vec2 vTexCoord;
                void main() {
                    gl_Position = uMvp * vec4(aPosition, 1.0);
                    vTexCoord = aTexCoord;
                }
                """;

        private static final String BREAK_FRAGMENT_SHADER = """
                precision mediump float;
                uniform sampler2D uTexture;
                varying vec2 vTexCoord;
                void main() {
                    vec4 sampleColor = texture2D(uTexture, vTexCoord);
                    gl_FragColor = vec4(0.08, 0.07, 0.06,
                            sampleColor.a * 0.82);
                }
                """;

        private static final String ITEM_FRAGMENT_SHADER = """
                precision mediump float;
                uniform sampler2D uTexture;
                varying vec2 vTexCoord;
                void main() {
                    vec4 color = texture2D(uTexture, vTexCoord);
                    if (color.a < 0.02) discard;
                    gl_FragColor = color;
                }
                """;

        private volatile MiniMapSnapshot latest = MiniMapSnapshot.empty();
        private MiniMapSnapshot playerMeshSnapshot;
        private FloatBuffer terrainVertices;
        private int terrainVertexCount;
        private FloatBuffer playerVertices;
        private int playerVertexCount;
        private long lastPlayerMeshBuildMillis;
        private FloatBuffer breakVertices;
        private int breakVertexCount;
        private final Bitmap[] breakBitmaps =
                new Bitmap[BREAK_STAGE_COUNT];
        private final int[] breakTextures = new int[BREAK_STAGE_COUNT];
        private int breakProgram;
        private int breakPositionHandle;
        private int breakTextureCoordinateHandle;
        private int breakMvpHandle;
        private int breakSamplerHandle;
        private int itemProgram;
        private int itemPositionHandle;
        private int itemTextureCoordinateHandle;
        private int itemMvpHandle;
        private int itemSamplerHandle;
        private final Map<String, Bitmap> itemBitmaps = new HashMap<>();
        private final Map<String, Integer> itemTextures = new HashMap<>();
        private int breakMeshX = Integer.MIN_VALUE;
        private int breakMeshY = Integer.MIN_VALUE;
        private int breakMeshZ = Integer.MIN_VALUE;
        private int breakMeshState = Integer.MIN_VALUE;
        private int breakHoldX = Integer.MIN_VALUE;
        private int breakHoldY = Integer.MIN_VALUE;
        private int breakHoldZ = Integer.MIN_VALUE;
        private int breakMeshStage = -1;
        private int breakMeshOriginX = Integer.MIN_VALUE;
        private int breakMeshOriginY = Integer.MIN_VALUE;
        private int breakMeshOriginZ = Integer.MIN_VALUE;
        private int program;
        private int positionHandle;
        private int colorHandle;
        private int mvpHandle;
        private int eyeHandle;
        private int skyHandle;
        private int width = 1;
        private int height = 1;
        private int meshOriginX = Integer.MIN_VALUE;
        private int meshOriginY = Integer.MIN_VALUE;
        private int meshOriginZ = Integer.MIN_VALUE;
        private int terrainRevision = Integer.MIN_VALUE;
        private int blockAnimationRevision = Integer.MIN_VALUE;
        private boolean chestAnimationActive;
        private long meshAnimationTimeMillis;
        private final Map<Long, LidAnimation> lidAnimations = new HashMap<>();
        private volatile float cameraYaw;
        private volatile float cameraPitch;
        private volatile float breakingProgress;
        private final float[] projection = new float[16];
        private final float[] view = new float[16];
        private final float[] mvp = new float[16];

        void setSnapshot(MiniMapSnapshot snapshot) {
            latest = snapshot;
        }

        void setCameraRotation(float yaw, float pitch) {
            cameraYaw = yaw;
            cameraPitch = pitch;
        }

        void setBreakingProgress(float progress) {
            breakingProgress = progress;
            if (progress <= 0F) {
                clearBreakMesh();
                breakHoldX = Integer.MIN_VALUE;
                breakHoldY = Integer.MIN_VALUE;
                breakHoldZ = Integer.MIN_VALUE;
            }
        }

        synchronized void setBreakBitmap(int stage, Bitmap bitmap) {
            if (stage < 0 || stage >= breakBitmaps.length
                    || bitmap == null || bitmap.isRecycled()) {
                return;
            }
            breakBitmaps[stage] = bitmap;
        }

        synchronized boolean hasItemBitmap(String identifier) {
            Bitmap bitmap = itemBitmaps.get(identifier);
            return bitmap != null && !bitmap.isRecycled();
        }

        synchronized void setItemBitmap(String identifier, Bitmap bitmap) {
            if (identifier == null || bitmap == null || bitmap.isRecycled()) {
                return;
            }
            itemBitmaps.put(identifier, bitmap);
        }

        @Override
        public void onSurfaceCreated(GL10 gl, EGLConfig config) {
            program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
            positionHandle = GLES20.glGetAttribLocation(program, "aPosition");
            colorHandle = GLES20.glGetAttribLocation(program, "aColor");
            mvpHandle = GLES20.glGetUniformLocation(program, "uMvp");
            eyeHandle = GLES20.glGetUniformLocation(program, "uEye");
            skyHandle = GLES20.glGetUniformLocation(program, "uSky");
            breakProgram = createProgram(
                    BREAK_VERTEX_SHADER, BREAK_FRAGMENT_SHADER);
            breakPositionHandle = GLES20.glGetAttribLocation(
                    breakProgram, "aPosition");
            breakTextureCoordinateHandle = GLES20.glGetAttribLocation(
                    breakProgram, "aTexCoord");
            breakMvpHandle = GLES20.glGetUniformLocation(
                    breakProgram, "uMvp");
            breakSamplerHandle = GLES20.glGetUniformLocation(
                    breakProgram, "uTexture");
            itemProgram = createProgram(
                    BREAK_VERTEX_SHADER, ITEM_FRAGMENT_SHADER);
            itemPositionHandle = GLES20.glGetAttribLocation(
                    itemProgram, "aPosition");
            itemTextureCoordinateHandle = GLES20.glGetAttribLocation(
                    itemProgram, "aTexCoord");
            itemMvpHandle = GLES20.glGetUniformLocation(
                    itemProgram, "uMvp");
            itemSamplerHandle = GLES20.glGetUniformLocation(
                    itemProgram, "uTexture");
            java.util.Arrays.fill(breakTextures, 0);
            itemTextures.clear();
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            GLES20.glClearColor(SKY[0], SKY[1], SKY[2], SKY[3]);
        }

        @Override
        public void onSurfaceChanged(GL10 gl, int width, int height) {
            this.width = Math.max(1, width);
            this.height = Math.max(1, height);
            GLES20.glViewport(0, 0, this.width, this.height);
        }

        @Override
        public void onDrawFrame(GL10 gl) {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT
                    | GLES20.GL_DEPTH_BUFFER_BIT);
            MiniMapSnapshot snapshot = latest;
            if (!snapshot.isPositionKnown() || program == 0) return;

            ensureTerrainMesh(snapshot);
            long animationTimeMillis = System.currentTimeMillis();
            boolean minecartAnimationActive =
                    hasActiveMinecartAnimation(snapshot, animationTimeMillis);
            boolean entityAnimationActive =
                    hasActiveEntityAnimation(snapshot, animationTimeMillis);
            ensurePlayerMesh(snapshot, animationTimeMillis,
                    minecartAnimationActive, entityAnimationActive);

            float eyeX = (float) (snapshot.getSelfX() - meshOriginX);
            float eyeHeight = snapshot.isCrawling() ? 0.42F : EYE_HEIGHT;
            float eyeY = (float) (snapshot.getSelfY()
                    + eyeHeight - meshOriginY);
            float eyeZ = (float) (snapshot.getSelfZ() - meshOriginZ);
            float yaw = (float) Math.toRadians(cameraYaw);
            float pitch = (float) Math.toRadians(
                    Math.max(-89F, Math.min(89F, cameraPitch)));
            float horizontal = (float) Math.cos(pitch);
            float directionX = (float) -Math.sin(yaw) * horizontal;
            float directionY = (float) -Math.sin(pitch);
            float directionZ = (float) Math.cos(yaw) * horizontal;

            Matrix.perspectiveM(projection, 0, 70F,
                    width / (float) height, 0.08F, 29F);
            Matrix.setLookAtM(view, 0,
                    eyeX, eyeY, eyeZ,
                    eyeX + directionX,
                    eyeY + directionY,
                    eyeZ + directionZ,
                    0F, 1F, 0F);
            Matrix.multiplyMM(mvp, 0, projection, 0, view, 0);

            GLES20.glUseProgram(program);
            GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvp, 0);
            GLES20.glUniform3f(eyeHandle, eyeX, eyeY, eyeZ);
            GLES20.glUniform3f(skyHandle, SKY[0], SKY[1], SKY[2]);
            drawBuffer(terrainVertices, terrainVertexCount);
            drawBuffer(playerVertices, playerVertexCount);
            ensureBreakMesh(snapshot, directionX, directionY, directionZ);
            if (breakVertexCount > 0) {
                drawBreakOverlay();
            }
            drawDroppedItems(snapshot, yaw);
            drawBlockEntityItems(snapshot);
            drawPlayerNameTags(snapshot, yaw, pitch);
            GLES20.glDisableVertexAttribArray(positionHandle);
            GLES20.glDisableVertexAttribArray(colorHandle);
            if (minecartAnimationActive || entityAnimationActive) {
                scheduleRenderFrame(
                        minecartAnimationActive ? 16L
                                : ENTITY_MESH_INTERVAL_MS);
            }
        }

        private void drawDroppedItems(
                MiniMapSnapshot snapshot, float cameraYawRadians) {
            if (itemProgram == 0 || snapshot.getEntities().isEmpty()) return;
            float rightX = (float) Math.cos(cameraYawRadians);
            float rightZ = (float) Math.sin(cameraYawRadians);
            GLES20.glUseProgram(itemProgram);
            GLES20.glUniformMatrix4fv(itemMvpHandle, 1, false, mvp, 0);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(
                    GLES20.GL_SRC_ALPHA,
                    GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glDepthMask(false);
            for (MiniMapEntity entity : snapshot.getEntities()) {
                if (entity.getKind() != MiniMapEntity.Kind.ITEM) continue;
                double dx = entity.getX() - snapshot.getSelfX();
                double dy = entity.getY() - snapshot.getSelfY();
                double dz = entity.getZ() - snapshot.getSelfZ();
                if (dx * dx + dy * dy + dz * dz > 28D * 28D) continue;
                String identifier = MinecraftItemIconLoader
                        .normalizeIdentifier(entity.getItemIdentifier());
                int texture = ensureItemTexture(identifier);
                if (texture == 0) continue;

                float centerX = (float) (entity.getX() - meshOriginX);
                float centerY = (float) (entity.getY() - meshOriginY + 0.27D);
                float centerZ = (float) (entity.getZ() - meshOriginZ);
                float half = 0.25F;
                float leftX = centerX - rightX * half;
                float leftZ = centerZ - rightZ * half;
                float rightWorldX = centerX + rightX * half;
                float rightWorldZ = centerZ + rightZ * half;
                float bottom = centerY - half;
                float top = centerY + half;
                TextureCollector quad = new TextureCollector(30);
                quad.add(leftX, bottom, leftZ, 0F, 1F);
                quad.add(rightWorldX, bottom, rightWorldZ, 1F, 1F);
                quad.add(rightWorldX, top, rightWorldZ, 1F, 0F);
                quad.add(leftX, bottom, leftZ, 0F, 1F);
                quad.add(rightWorldX, top, rightWorldZ, 1F, 0F);
                quad.add(leftX, top, leftZ, 0F, 0F);
                FloatBuffer vertices = quad.toBuffer();
                vertices.position(0);
                GLES20.glVertexAttribPointer(
                        itemPositionHandle, 3, GLES20.GL_FLOAT,
                        false, BREAK_STRIDE, vertices);
                GLES20.glEnableVertexAttribArray(itemPositionHandle);
                vertices.position(3);
                GLES20.glVertexAttribPointer(
                        itemTextureCoordinateHandle, 2, GLES20.GL_FLOAT,
                        false, BREAK_STRIDE, vertices);
                GLES20.glEnableVertexAttribArray(
                        itemTextureCoordinateHandle);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
                GLES20.glUniform1i(itemSamplerHandle, 0);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6);
            }
            GLES20.glDepthMask(true);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
            GLES20.glDisableVertexAttribArray(itemPositionHandle);
            GLES20.glDisableVertexAttribArray(
                    itemTextureCoordinateHandle);
            GLES20.glUseProgram(program);
        }

        private int ensureItemTexture(String identifier) {
            if (identifier == null) return 0;
            Integer cached = itemTextures.get(identifier);
            if (cached != null && cached != 0) return cached;
            Bitmap bitmap;
            synchronized (this) {
                bitmap = itemBitmaps.get(identifier);
            }
            if (bitmap == null || bitmap.isRecycled()) return 0;
            int[] generated = new int[1];
            GLES20.glGenTextures(1, generated, 0);
            int texture = generated[0];
            if (texture == 0) return 0;
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,
                    GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,
                    GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,
                    GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,
                    GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
            itemTextures.put(identifier, texture);
            return texture;
        }

        private void drawBlockEntityItems(MiniMapSnapshot snapshot) {
            if (itemProgram == 0) return;
            GLES20.glUseProgram(itemProgram);
            GLES20.glUniformMatrix4fv(itemMvpHandle, 1, false, mvp, 0);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(
                    GLES20.GL_SRC_ALPHA,
                    GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glDepthMask(false);
            for (Map.Entry<Long, List<String>> entry
                    : snapshot.getShelfItemDisplays().entrySet()) {
                int x = MiniMapSnapshot.blockX(entry.getKey());
                int y = MiniMapSnapshot.blockY(entry.getKey());
                int z = MiniMapSnapshot.blockZ(entry.getKey());
                if (!nearSnapshotCenter(snapshot, x, y, z)) continue;
                drawShelfItemIcons(snapshot, x, y, z, entry.getValue());
            }
            for (Map.Entry<Long, List<String>> entry
                    : snapshot.getCampfireItemDisplays().entrySet()) {
                int x = MiniMapSnapshot.blockX(entry.getKey());
                int y = MiniMapSnapshot.blockY(entry.getKey());
                int z = MiniMapSnapshot.blockZ(entry.getKey());
                if (!nearSnapshotCenter(snapshot, x, y, z)) continue;
                drawCampfireItemIcons(snapshot, x, y, z, entry.getValue());
            }
            finishTexturedWorldPass();
        }

        private boolean nearSnapshotCenter(
                MiniMapSnapshot snapshot, int x, int y, int z) {
            double dx = x + .5D - snapshot.getSelfX();
            double dy = y + .5D - snapshot.getSelfY();
            double dz = z + .5D - snapshot.getSelfZ();
            return dx * dx + dy * dy + dz * dz <= 28D * 28D;
        }

        private void drawShelfItemIcons(
                MiniMapSnapshot snapshot, int blockX, int blockY, int blockZ,
                List<String> displayedItems) {
            int shape = snapshot.getBlockRenderShape(
                    blockX, blockY, blockZ);
            for (int slot = 0;
                 slot < Math.min(3, displayedItems.size()); slot++) {
                String identifier = MinecraftItemIconLoader
                        .normalizeIdentifier(displayedItems.get(slot));
                int texture = ensureItemTexture(identifier);
                if (texture == 0) continue;
                float offset = (slot - 1F) * 5F / 16F;
                float centerX = blockX - meshOriginX + .5F;
                float centerY = blockY - meshOriginY
                        + (snapshot.shelfAlignsItemsToBottom(
                        blockX, blockY, blockZ) ? .375F : .5F);
                float centerZ = blockZ - meshOriginZ + .5F;
                float rightX;
                float rightZ;
                if (shape == BlockRenderShape26_2.SHELF_NORTH) {
                    centerX -= offset;
                    centerZ += .25F;
                    rightX = -1F;
                    rightZ = 0F;
                } else if (shape == BlockRenderShape26_2.SHELF_SOUTH) {
                    centerX += offset;
                    centerZ -= .25F;
                    rightX = 1F;
                    rightZ = 0F;
                } else if (shape == BlockRenderShape26_2.SHELF_WEST) {
                    centerX -= .25F;
                    centerZ -= offset;
                    rightX = 0F;
                    rightZ = -1F;
                } else {
                    centerX += .25F;
                    centerZ += offset;
                    rightX = 0F;
                    rightZ = 1F;
                }
                drawVerticalTexturedQuad(
                        texture, centerX, centerY, centerZ,
                        rightX, rightZ, .125F, .125F);
            }
        }

        private void drawCampfireItemIcons(
                MiniMapSnapshot snapshot, int blockX, int blockY, int blockZ,
                List<String> displayedItems) {
            int stateId = snapshot.getBlockState(blockX, blockY, blockZ);
            int facing2D = campfireFacing2D(stateId);
            for (int slot = 0;
                 slot < Math.min(4, displayedItems.size()); slot++) {
                String identifier = MinecraftItemIconLoader
                        .normalizeIdentifier(displayedItems.get(slot));
                int texture = ensureItemTexture(identifier);
                if (texture == 0) continue;
                int direction = Math.floorMod(slot + facing2D, 4);
                float angle = (float) Math.toRadians(-direction * 90F);
                float localX = -5F / 16F;
                float localZ = -5F / 16F;
                float rotatedX = localX * (float) Math.cos(angle)
                        + localZ * (float) Math.sin(angle);
                float rotatedZ = -localX * (float) Math.sin(angle)
                        + localZ * (float) Math.cos(angle);
                float centerX = blockX - meshOriginX + .5F + rotatedX;
                float centerY = blockY - meshOriginY
                        + .44921875F + .008F;
                float centerZ = blockZ - meshOriginZ + .5F + rotatedZ;
                float rightX = (float) Math.cos(angle);
                float rightZ = -(float) Math.sin(angle);
                drawHorizontalTexturedQuad(
                        texture, centerX, centerY, centerZ,
                        rightX, rightZ, 3F / 16F);
            }
        }

        private void drawPlayerNameTags(
                MiniMapSnapshot snapshot, float cameraYawRadians,
                float cameraPitchRadians) {
            if (itemProgram == 0 || snapshot.getPlayers().isEmpty()) return;
            // OpenGL's screen-right axis is the negative of this world's
            // X/Z camera basis. Using the positive basis mirrors text.
            float rightX = (float) -Math.cos(cameraYawRadians);
            float rightZ = (float) -Math.sin(cameraYawRadians);
            // Camera up is perpendicular to both the view direction and the
            // horizontal screen-right axis. Keeping this full 3D basis makes
            // name tags follow vertical look pitch as well as horizontal yaw.
            float pitchSin = (float) Math.sin(cameraPitchRadians);
            float upX = (float) -Math.sin(cameraYawRadians) * pitchSin;
            float upY = (float) Math.cos(cameraPitchRadians);
            float upZ = (float) Math.cos(cameraYawRadians) * pitchSin;
            GLES20.glUseProgram(itemProgram);
            GLES20.glUniformMatrix4fv(itemMvpHandle, 1, false, mvp, 0);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(
                    GLES20.GL_SRC_ALPHA,
                    GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glDepthMask(false);
            // Vanilla-style name tags remain readable through world geometry.
            // Draw them last and bypass the terrain/entity depth buffer.
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            for (MiniMapPlayer player : snapshot.getPlayers()) {
                String name = player.getName();
                if (name == null || name.isBlank()) continue;
                double dx = player.getX() - snapshot.getSelfX();
                double dy = player.getY() - snapshot.getSelfY();
                double dz = player.getZ() - snapshot.getSelfZ();
                if (dx * dx + dy * dy + dz * dz > 28D * 28D) continue;
                String textureKey = "@player-name:" + name;
                int texture = ensurePlayerNameTexture(textureKey, name);
                if (texture == 0) continue;
                Bitmap bitmap;
                synchronized (this) {
                    bitmap = itemBitmaps.get(textureKey);
                }
                float halfHeight = .105F;
                float aspect = bitmap == null ? 3F
                        : bitmap.getWidth() / (float) bitmap.getHeight();
                float halfWidth = Math.max(.24F,
                        Math.min(1.35F, halfHeight * aspect));
                drawBillboardTexturedQuad(
                        texture,
                        (float) (player.getX() - meshOriginX),
                        (float) (player.getY() - meshOriginY + 2.12D),
                        (float) (player.getZ() - meshOriginZ),
                        rightX, rightZ, upX, upY, upZ,
                        halfWidth, halfHeight);
            }
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            finishTexturedWorldPass();
        }

        private int ensurePlayerNameTexture(String key, String name) {
            int existing = ensureItemTexture(key);
            if (existing != 0) return existing;
            Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setColor(0xffffffff);
            textPaint.setTextSize(18F);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextAlign(Paint.Align.LEFT);
            int width = Math.max(20,
                    Math.min(256, (int) Math.ceil(
                            textPaint.measureText(name)) + 10));
            int height = 26;
            Bitmap bitmap = Bitmap.createBitmap(
                    width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(0x66000000);
            Paint.FontMetrics metrics = textPaint.getFontMetrics();
            float baseline = height / 2F
                    - (metrics.ascent + metrics.descent) / 2F;
            canvas.drawText(name, 5F, baseline, textPaint);
            synchronized (this) {
                itemBitmaps.put(key, bitmap);
            }
            return ensureItemTexture(key);
        }

        private void drawVerticalTexturedQuad(
                int texture, float centerX, float centerY, float centerZ,
                float rightX, float rightZ,
                float halfWidth, float halfHeight) {
            float leftX = centerX - rightX * halfWidth;
            float leftZ = centerZ - rightZ * halfWidth;
            float rightWorldX = centerX + rightX * halfWidth;
            float rightWorldZ = centerZ + rightZ * halfWidth;
            drawTexturedQuad(texture,
                    leftX, centerY - halfHeight, leftZ,
                    rightWorldX, centerY - halfHeight, rightWorldZ,
                    rightWorldX, centerY + halfHeight, rightWorldZ,
                    leftX, centerY + halfHeight, leftZ);
        }

        private void drawBillboardTexturedQuad(
                int texture, float centerX, float centerY, float centerZ,
                float rightX, float rightZ,
                float upX, float upY, float upZ,
                float halfWidth, float halfHeight) {
            float horizontalX = rightX * halfWidth;
            float horizontalZ = rightZ * halfWidth;
            float verticalX = upX * halfHeight;
            float verticalY = upY * halfHeight;
            float verticalZ = upZ * halfHeight;
            drawTexturedQuad(texture,
                    centerX - horizontalX - verticalX,
                    centerY - verticalY,
                    centerZ - horizontalZ - verticalZ,
                    centerX + horizontalX - verticalX,
                    centerY - verticalY,
                    centerZ + horizontalZ - verticalZ,
                    centerX + horizontalX + verticalX,
                    centerY + verticalY,
                    centerZ + horizontalZ + verticalZ,
                    centerX - horizontalX + verticalX,
                    centerY + verticalY,
                    centerZ - horizontalZ + verticalZ);
        }

        private void drawHorizontalTexturedQuad(
                int texture, float centerX, float centerY, float centerZ,
                float rightX, float rightZ, float half) {
            float forwardX = -rightZ;
            float forwardZ = rightX;
            drawTexturedQuad(texture,
                    centerX - rightX * half - forwardX * half,
                    centerY,
                    centerZ - rightZ * half - forwardZ * half,
                    centerX + rightX * half - forwardX * half,
                    centerY,
                    centerZ + rightZ * half - forwardZ * half,
                    centerX + rightX * half + forwardX * half,
                    centerY,
                    centerZ + rightZ * half + forwardZ * half,
                    centerX - rightX * half + forwardX * half,
                    centerY,
                    centerZ - rightZ * half + forwardZ * half);
        }

        private void drawTexturedQuad(
                int texture,
                float x0, float y0, float z0,
                float x1, float y1, float z1,
                float x2, float y2, float z2,
                float x3, float y3, float z3) {
            TextureCollector quad = new TextureCollector(30);
            quad.add(x0, y0, z0, 0F, 1F);
            quad.add(x1, y1, z1, 1F, 1F);
            quad.add(x2, y2, z2, 1F, 0F);
            quad.add(x0, y0, z0, 0F, 1F);
            quad.add(x2, y2, z2, 1F, 0F);
            quad.add(x3, y3, z3, 0F, 0F);
            FloatBuffer vertices = quad.toBuffer();
            vertices.position(0);
            GLES20.glVertexAttribPointer(
                    itemPositionHandle, 3, GLES20.GL_FLOAT,
                    false, BREAK_STRIDE, vertices);
            GLES20.glEnableVertexAttribArray(itemPositionHandle);
            vertices.position(3);
            GLES20.glVertexAttribPointer(
                    itemTextureCoordinateHandle, 2, GLES20.GL_FLOAT,
                    false, BREAK_STRIDE, vertices);
            GLES20.glEnableVertexAttribArray(itemTextureCoordinateHandle);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glUniform1i(itemSamplerHandle, 0);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6);
        }

        private void finishTexturedWorldPass() {
            GLES20.glDepthMask(true);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
            GLES20.glDisableVertexAttribArray(itemPositionHandle);
            GLES20.glDisableVertexAttribArray(
                    itemTextureCoordinateHandle);
            GLES20.glUseProgram(program);
        }

        private static int campfireFacing2D(int stateId) {
            int base = stateId >= 20909 && stateId <= 20940
                    ? 20909 : 20877;
            int facingIndex = Math.max(0,
                    Math.min(3, (stateId - base) / 8));
            return switch (facingIndex) {
                case 0 -> 2; // north
                case 1 -> 0; // south
                case 2 -> 1; // west
                default -> 3; // east
            };
        }

        private void ensureBreakMesh(
                MiniMapSnapshot snapshot,
                float directionX, float directionY, float directionZ) {
            float progress = breakingProgress;
            if (progress <= 0F) {
                clearBreakMesh();
                return;
            }
            double eyeHeight = snapshot.isCrawling() ? 0.42D : EYE_HEIGHT;
            double eyeX = snapshot.getSelfX();
            double eyeY = snapshot.getSelfY() + eyeHeight;
            double eyeZ = snapshot.getSelfZ();
            int targetX = 0;
            int targetY = 0;
            int targetZ = 0;
            boolean found = false;
            int checkedX = Integer.MIN_VALUE;
            int checkedY = Integer.MIN_VALUE;
            int checkedZ = Integer.MIN_VALUE;
            for (double distance = 0.08D;
                 distance <= 5D; distance += 0.055D) {
                int x = (int) Math.floor(eyeX + directionX * distance);
                int y = (int) Math.floor(eyeY + directionY * distance);
                int z = (int) Math.floor(eyeZ + directionZ * distance);
                if (x == checkedX && y == checkedY && z == checkedZ) continue;
                checkedX = x;
                checkedY = y;
                checkedZ = z;
                int candidateState = snapshot.getBlockState(x, y, z);
                int candidateShape = BlockRenderShape26_2.forState(
                        candidateState);
                if (candidateShape == BlockRenderShape26_2.AIR) continue;
                OfficialBlockModels26_2.Model official =
                        OfficialBlockModels26_2.supportsFlatColorShape(
                                candidateShape)
                        ? OfficialBlockModels26_2.forState(candidateState)
                        : null;
                if (official != null && !official.isSimpleUnitCube()
                        && !rayIntersectsOfficialModel(
                        eyeX, eyeY, eyeZ,
                        directionX, directionY, directionZ,
                        x, y, z, official.vertices(), 5D)) {
                    continue;
                }
                targetX = x;
                targetY = y;
                targetZ = z;
                found = true;
                break;
            }
            if (!found) {
                clearBreakMesh();
                return;
            }
            if (breakHoldX == Integer.MIN_VALUE) {
                breakHoldX = targetX;
                breakHoldY = targetY;
                breakHoldZ = targetZ;
            } else if (breakHoldX != targetX || breakHoldY != targetY
                    || breakHoldZ != targetZ) {
                clearBreakMesh();
                return;
            }
            int stateId = snapshot.getBlockState(targetX, targetY, targetZ);
            int shape = BlockRenderShape26_2.forState(stateId);
            int stage = Math.max(0, Math.min(9,
                    (int) Math.floor(progress * 10F)));
            if (breakVertices != null
                    && breakMeshX == targetX
                    && breakMeshY == targetY
                    && breakMeshZ == targetZ
                    && breakMeshState == stateId
                    && breakMeshStage == stage
                    && breakMeshOriginX == meshOriginX
                    && breakMeshOriginY == meshOriginY
                    && breakMeshOriginZ == meshOriginZ) {
                return;
            }
            TextureCollector overlay = new TextureCollector(180);
            appendBreakShape(overlay, stateId, shape,
                    targetX - meshOriginX,
                    targetY - meshOriginY,
                    targetZ - meshOriginZ);
            breakVertices = overlay.toBuffer();
            breakVertexCount = overlay.vertexCount();
            breakMeshX = targetX;
            breakMeshY = targetY;
            breakMeshZ = targetZ;
            breakMeshState = stateId;
            breakMeshStage = stage;
            breakMeshOriginX = meshOriginX;
            breakMeshOriginY = meshOriginY;
            breakMeshOriginZ = meshOriginZ;
        }

        private static boolean rayIntersectsOfficialModel(
                double originX, double originY, double originZ,
                double directionX, double directionY, double directionZ,
                int blockX, int blockY, int blockZ,
                float[] vertices, double maximumDistance) {
            for (int index = 0; index + 8 < vertices.length; index += 9) {
                double ax = blockX + vertices[index];
                double ay = blockY + vertices[index + 1];
                double az = blockZ + vertices[index + 2];
                double edge1X = vertices[index + 3] - vertices[index];
                double edge1Y = vertices[index + 4] - vertices[index + 1];
                double edge1Z = vertices[index + 5] - vertices[index + 2];
                double edge2X = vertices[index + 6] - vertices[index];
                double edge2Y = vertices[index + 7] - vertices[index + 1];
                double edge2Z = vertices[index + 8] - vertices[index + 2];
                double pX = directionY * edge2Z - directionZ * edge2Y;
                double pY = directionZ * edge2X - directionX * edge2Z;
                double pZ = directionX * edge2Y - directionY * edge2X;
                double determinant = edge1X * pX + edge1Y * pY
                        + edge1Z * pZ;
                if (Math.abs(determinant) < 0.0000001D) continue;
                double inverse = 1D / determinant;
                double tX = originX - ax;
                double tY = originY - ay;
                double tZ = originZ - az;
                double u = (tX * pX + tY * pY + tZ * pZ) * inverse;
                if (u < -0.00001D || u > 1.00001D) continue;
                double qX = tY * edge1Z - tZ * edge1Y;
                double qY = tZ * edge1X - tX * edge1Z;
                double qZ = tX * edge1Y - tY * edge1X;
                double v = (directionX * qX + directionY * qY
                        + directionZ * qZ) * inverse;
                if (v < -0.00001D || u + v > 1.00001D) continue;
                double distance = (edge2X * qX + edge2Y * qY
                        + edge2Z * qZ) * inverse;
                if (distance >= 0D && distance <= maximumDistance) return true;
            }
            return false;
        }

        private static void appendBreakShape(
                TextureCollector out, int stateId, int shape,
                float x, float y, float z) {
            if (OfficialBlockModels26_2.supportsFlatColorShape(shape)
                    && appendOfficialBreakShape(
                    out, stateId, x, y, z)) {
                return;
            }
            if (shape == BlockRenderShape26_2.SLAB_BOTTOM) {
                appendBreakBox(out, x, y, z, 1F, 0.5F, 1F);
                return;
            }
            if (shape == BlockRenderShape26_2.SLAB_TOP) {
                appendBreakBox(out, x, y + 0.5F, z, 1F, 0.5F, 1F);
                return;
            }
            if (shape == BlockRenderShape26_2.CARPET) {
                appendBreakBox(out, x, y, z, 1F, 1F / 16F, 1F);
                return;
            }
            if (shape == BlockRenderShape26_2.PRESSURE_PLATE) {
                float height = RedstoneRenderState26_2.powered(stateId)
                        ? 1F / 32F : 1F / 16F;
                appendBreakBox(out, x + 1F / 16F, y,
                        z + 1F / 16F,
                        14F / 16F, height, 14F / 16F);
                return;
            }
            if (BlockRenderShape26_2.isButton(shape)) {
                appendBreakButton(out, x, y, z, shape,
                        BlockRenderShape26_2.isButtonPressed(stateId));
                return;
            }
            if (shape == BlockRenderShape26_2.TRAPDOOR_BOTTOM) {
                appendBreakBox(out, x, y, z, 1F, 3F / 16F, 1F);
                return;
            }
            if (shape == BlockRenderShape26_2.TRAPDOOR_TOP) {
                appendBreakBox(out, x, y + 13F / 16F, z,
                        1F, 3F / 16F, 1F);
                return;
            }
            if (shape == BlockRenderShape26_2.TRAPDOOR_NORTH
                    || shape == BlockRenderShape26_2.TRAPDOOR_SOUTH) {
                float offset = shape == BlockRenderShape26_2.TRAPDOOR_NORTH
                        ? 13F / 16F : 0F;
                appendBreakBox(out, x, y, z + offset,
                        1F, 1F, 3F / 16F);
                return;
            }
            if (shape == BlockRenderShape26_2.TRAPDOOR_WEST
                    || shape == BlockRenderShape26_2.TRAPDOOR_EAST) {
                float offset = shape == BlockRenderShape26_2.TRAPDOOR_WEST
                        ? 13F / 16F : 0F;
                appendBreakBox(out, x + offset, y, z,
                        3F / 16F, 1F, 1F);
                return;
            }
            if (BlockRenderShape26_2.isDoor(shape)) {
                if (shape == BlockRenderShape26_2.DOOR_NORTH
                        || shape == BlockRenderShape26_2.DOOR_SOUTH) {
                    float offset = shape == BlockRenderShape26_2.DOOR_NORTH
                            ? 13F / 16F : 0F;
                    appendBreakBox(out, x, y, z + offset,
                            1F, 1F, 3F / 16F);
                } else {
                    float offset = shape == BlockRenderShape26_2.DOOR_WEST
                            ? 13F / 16F : 0F;
                    appendBreakBox(out, x + offset, y, z,
                            3F / 16F, 1F, 1F);
                }
                return;
            }
            if (shape == BlockRenderShape26_2.RAIL) {
                appendBreakRail(out, x, y, z, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.REDSTONE_WIRE
                    || shape == BlockRenderShape26_2.TRIPWIRE) {
                appendBreakBox(out, x, y, z,
                        1F, 1F / 32F, 1F);
                return;
            }
            if (shape == BlockRenderShape26_2.REDSTONE_TORCH
                    || shape == BlockRenderShape26_2.REDSTONE_WALL_TORCH
                    || shape == BlockRenderShape26_2.TORCH) {
                appendBreakTorch(out, x, y, z, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.REPEATER
                    || shape == BlockRenderShape26_2.COMPARATOR) {
                appendBreakBox(out, x, y, z, 1F, 2F / 16F, 1F);
                return;
            }
            if (shape == BlockRenderShape26_2.DAYLIGHT_DETECTOR) {
                appendBreakBox(out, x, y, z,
                        1F, 6F / 16F, 1F);
                return;
            }
            if (shape == BlockRenderShape26_2.LEVER) {
                appendBreakLever(out, x, y, z, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.PISTON
                    || shape == BlockRenderShape26_2.PISTON_HEAD) {
                appendBreakPiston(out, x, y, z, stateId,
                        shape == BlockRenderShape26_2.PISTON_HEAD
                                || RedstoneRenderState26_2.path(stateId)
                                .equals("moving_piston"));
                return;
            }
            if (shape == BlockRenderShape26_2.LADDER_NORTH
                    || shape == BlockRenderShape26_2.LADDER_SOUTH) {
                float offset = shape == BlockRenderShape26_2.LADDER_NORTH
                        ? 14F / 16F : 0F;
                appendBreakBox(out, x, y, z + offset,
                        1F, 1F, 2F / 16F);
                return;
            }
            if (shape == BlockRenderShape26_2.LADDER_WEST
                    || shape == BlockRenderShape26_2.LADDER_EAST) {
                float offset = shape == BlockRenderShape26_2.LADDER_WEST
                        ? 14F / 16F : 0F;
                appendBreakBox(out, x + offset, y, z,
                        2F / 16F, 1F, 1F);
                return;
            }
            if (BlockRenderShape26_2.isSnowLayer(shape)) {
                appendBreakBox(out, x, y, z, 1F,
                        BlockRenderShape26_2.snowHeight(shape), 1F);
                return;
            }
            if (BlockRenderShape26_2.isBed(shape)) {
                appendBreakBox(out, x, y, z, 1F, 11F / 16F, 1F);
                return;
            }
            if (BlockRenderShape26_2.isChest(shape)) {
                appendBreakBox(out, x + 1F / 16F, y,
                        z + 1F / 16F,
                        14F / 16F, 15F / 16F, 14F / 16F);
                return;
            }
            appendBreakCube(out, x, y, z);
        }

        private static void appendBreakButton(
                TextureCollector out, float x, float y, float z,
                int shape, boolean pressed) {
            float wide = 6F / 16F;
            float shortSide = 4F / 16F;
            float height = (pressed ? 1F : 2F) / 16F;
            if (shape == BlockRenderShape26_2.BUTTON_FLOOR) {
                appendBreakBox(out, x + 5F / 16F, y,
                        z + 6F / 16F, wide, height, shortSide);
            } else if (shape == BlockRenderShape26_2.BUTTON_CEILING) {
                appendBreakBox(out, x + 5F / 16F, y + 1F - height,
                        z + 6F / 16F, wide, height, shortSide);
            } else if (shape == BlockRenderShape26_2.BUTTON_NORTH) {
                appendBreakBox(out, x + 5F / 16F, y + 6F / 16F,
                        z + 1F - height, wide, shortSide, height);
            } else if (shape == BlockRenderShape26_2.BUTTON_SOUTH) {
                appendBreakBox(out, x + 5F / 16F, y + 6F / 16F, z,
                        wide, shortSide, height);
            } else if (shape == BlockRenderShape26_2.BUTTON_WEST) {
                appendBreakBox(out, x + 1F - height,
                        y + 6F / 16F, z + 5F / 16F,
                        height, shortSide, wide);
            } else {
                appendBreakBox(out, x, y + 6F / 16F,
                        z + 5F / 16F, height, shortSide, wide);
            }
        }

        private static void appendBreakTorch(
                TextureCollector out, float x, float y, float z, int stateId) {
            String path = RedstoneRenderState26_2.path(stateId);
            boolean wall = path.contains("wall_torch");
            float centerX = x + 0.5F;
            float centerZ = z + 0.5F;
            float bottom = y;
            if (wall) {
                int facing = path.equals("redstone_wall_torch")
                        ? RedstoneRenderState26_2.facing4(stateId)
                        : CommonBlockRenderState26_2.torchFacing(stateId);
                float[] support = horizontalDirection(facing);
                centerX += support[0] * 5F / 16F;
                centerZ += support[1] * 5F / 16F;
                bottom += 3F / 16F;
            }
            appendBreakBox(out, centerX - 2F / 16F, bottom,
                    centerZ - 2F / 16F,
                    4F / 16F, 12F / 16F, 4F / 16F);
        }

        private static void appendBreakLever(
                TextureCollector out, float x, float y, float z, int stateId) {
            int face = RedstoneRenderState26_2.mountingFace(stateId);
            int facing = RedstoneRenderState26_2.facing4(stateId);
            boolean alongX = facing == RedstoneRenderState26_2.EAST
                    || facing == RedstoneRenderState26_2.WEST;
            if (face == 0) {
                appendBreakBox(out,
                        x + (alongX ? 4F : 5F) / 16F, y,
                        z + (alongX ? 5F : 4F) / 16F,
                        (alongX ? 8F : 6F) / 16F, 11F / 16F,
                        (alongX ? 6F : 8F) / 16F);
            } else if (face == 2) {
                appendBreakBox(out, x + 4F / 16F, y + 5F / 16F,
                        z + 4F / 16F,
                        8F / 16F, 11F / 16F, 8F / 16F);
            } else {
                float[] support = horizontalDirection(facing);
                float centerX = x + 0.5F + support[0] * 5F / 16F;
                float centerZ = z + 0.5F + support[1] * 5F / 16F;
                appendBreakBox(out, centerX - 4F / 16F,
                        y + 4F / 16F, centerZ - 4F / 16F,
                        8F / 16F, 8F / 16F, 8F / 16F);
            }
        }

        private static void appendBreakPiston(
                TextureCollector out, float x, float y, float z,
                int stateId, boolean headOnly) {
            int facing = RedstoneRenderState26_2.facing6(stateId);
            if (!headOnly && !RedstoneRenderState26_2.pistonExtended(stateId)) {
                appendBreakCube(out, x, y, z);
                return;
            }
            float gap = 4F / 16F;
            if (!headOnly) {
                if (facing == RedstoneRenderState26_2.NORTH) {
                    appendBreakBox(out, x, y, z + gap,
                            1F, 1F, 1F - gap);
                    appendBreakBox(out, x + 6F / 16F, y + 6F / 16F, z,
                            4F / 16F, 4F / 16F, gap);
                } else if (facing == RedstoneRenderState26_2.SOUTH) {
                    appendBreakBox(out, x, y, z,
                            1F, 1F, 1F - gap);
                    appendBreakBox(out, x + 6F / 16F, y + 6F / 16F,
                            z + 1F - gap, 4F / 16F, 4F / 16F, gap);
                } else if (facing == RedstoneRenderState26_2.WEST) {
                    appendBreakBox(out, x + gap, y, z,
                            1F - gap, 1F, 1F);
                    appendBreakBox(out, x, y + 6F / 16F, z + 6F / 16F,
                            gap, 4F / 16F, 4F / 16F);
                } else if (facing == RedstoneRenderState26_2.EAST) {
                    appendBreakBox(out, x, y, z,
                            1F - gap, 1F, 1F);
                    appendBreakBox(out, x + 1F - gap,
                            y + 6F / 16F, z + 6F / 16F,
                            gap, 4F / 16F, 4F / 16F);
                } else if (facing == RedstoneRenderState26_2.DOWN) {
                    appendBreakBox(out, x, y + gap, z,
                            1F, 1F - gap, 1F);
                    appendBreakBox(out, x + 6F / 16F, y,
                            z + 6F / 16F,
                            4F / 16F, gap, 4F / 16F);
                } else {
                    appendBreakBox(out, x, y, z,
                            1F, 1F - gap, 1F);
                    appendBreakBox(out, x + 6F / 16F, y + 1F - gap,
                            z + 6F / 16F,
                            4F / 16F, gap, 4F / 16F);
                }
                return;
            }
            if (facing == RedstoneRenderState26_2.NORTH
                    || facing == RedstoneRenderState26_2.SOUTH) {
                float capZ = facing == RedstoneRenderState26_2.NORTH
                        ? z : z + 1F - gap;
                appendBreakBox(out, x, y, capZ, 1F, 1F, gap);
                appendBreakBox(out, x + 6F / 16F, y + 6F / 16F,
                        facing == RedstoneRenderState26_2.NORTH
                                ? z + gap : z,
                        4F / 16F, 4F / 16F, 12F / 16F);
            } else if (facing == RedstoneRenderState26_2.WEST
                    || facing == RedstoneRenderState26_2.EAST) {
                float capX = facing == RedstoneRenderState26_2.WEST
                        ? x : x + 1F - gap;
                appendBreakBox(out, capX, y, z, gap, 1F, 1F);
                appendBreakBox(out,
                        facing == RedstoneRenderState26_2.WEST ? x + gap : x,
                        y + 6F / 16F, z + 6F / 16F,
                        12F / 16F, 4F / 16F, 4F / 16F);
            } else {
                float capY = facing == RedstoneRenderState26_2.DOWN
                        ? y : y + 1F - gap;
                appendBreakBox(out, x, capY, z, 1F, gap, 1F);
                appendBreakBox(out, x + 6F / 16F,
                        facing == RedstoneRenderState26_2.DOWN ? y + gap : y,
                        z + 6F / 16F,
                        4F / 16F, 12F / 16F, 4F / 16F);
            }
        }

        private static void appendBreakRail(
                TextureCollector out, float x, float y, float z, int stateId) {
            int railShape = RedstoneRenderState26_2.railShape(stateId);
            boolean northSouth = railShape == 0
                    || railShape == 4 || railShape == 5;
            boolean straight = northSouth || railShape >= 1 && railShape <= 3;
            if (!straight) {
                float[] center = railCurveCenter(railShape);
                float start = railCurveStart(railShape);
                float sweep = railCurveSweep(railShape);
                for (float radius : new float[]{0.25F, 0.75F}) {
                    for (int step = 0; step < 12; step++) {
                        float angle = start
                                + sweep * (step + 0.5F) / 12F;
                        float px = center[0]
                                + (float) Math.cos(angle) * radius;
                        float pz = center[1]
                                + (float) Math.sin(angle) * radius;
                        appendBreakMappedTop(out, x, z,
                                x + clamp(px - 1.5F / 16F,
                                        0F, 13F / 16F),
                                y + 1F / 16F,
                                z + clamp(pz - 1.5F / 16F,
                                        0F, 13F / 16F),
                                3F / 16F, 3F / 16F);
                    }
                }
                for (int step = 1; step < 6; step++) {
                    float angle = start + sweep * step / 6F;
                    float px = center[0]
                            + (float) Math.cos(angle) * 0.5F;
                    float pz = center[1]
                            + (float) Math.sin(angle) * 0.5F;
                    appendBreakMappedTop(out, x, z,
                            x + clamp(px - 2F / 16F,
                                    0F, 12F / 16F),
                            y + 1F / 32F,
                            z + clamp(pz - 2F / 16F,
                                    0F, 12F / 16F),
                            4F / 16F, 4F / 16F);
                }
                return;
            }
            for (int segment = 0; segment < 4; segment++) {
                float rise = 0F;
                if (railShape >= 2 && railShape <= 5) {
                    boolean reverse = railShape == 3 || railShape == 4;
                    rise = (reverse ? 3 - segment : segment) * 3F / 16F;
                }
                if (northSouth) {
                    float segmentZ = z + segment * 0.25F;
                    appendBreakMappedTop(out, x, z,
                            x + 3F / 16F, y + rise + 1F / 16F,
                            segmentZ, 1F / 16F, 0.25F);
                    appendBreakMappedTop(out, x, z,
                            x + 12F / 16F, y + rise + 1F / 16F,
                            segmentZ, 1F / 16F, 0.25F);
                    appendBreakMappedTop(out, x, z,
                            x + 1F / 16F, y + rise + 1F / 32F,
                            segmentZ + 2F / 16F,
                            14F / 16F, 2F / 16F);
                } else {
                    float segmentX = x + segment * 0.25F;
                    appendBreakMappedTop(out, x, z,
                            segmentX, y + rise + 1F / 16F,
                            z + 3F / 16F, 0.25F, 1F / 16F);
                    appendBreakMappedTop(out, x, z,
                            segmentX, y + rise + 1F / 16F,
                            z + 12F / 16F, 0.25F, 1F / 16F);
                    appendBreakMappedTop(out, x, z,
                            segmentX + 2F / 16F,
                            y + rise + 1F / 32F,
                            z + 1F / 16F,
                            2F / 16F, 14F / 16F);
                }
            }
        }

        /**
         * Uses one block-local UV space for every rail part. This clips one
         * continuous crack pattern to the rendered rail instead of stamping
         * a complete crack icon onto every rail segment and sleeper.
         */
        private static void appendBreakMappedTop(
                TextureCollector out, float blockX, float blockZ,
                float x, float y, float z, float width, float depth) {
            float top = y + 0.006F;
            float u0 = clamp(x - blockX, 0F, 1F);
            float v0 = clamp(z - blockZ, 0F, 1F);
            float u1 = clamp(x + width - blockX, 0F, 1F);
            float v1 = clamp(z + depth - blockZ, 0F, 1F);
            out.add(x, top, z, u0, v0);
            out.add(x, top, z + depth, u0, v1);
            out.add(x + width, top, z + depth, u1, v1);
            out.add(x, top, z, u0, v0);
            out.add(x + width, top, z + depth, u1, v1);
            out.add(x + width, top, z, u1, v0);
        }

        private static void appendBreakCube(
                TextureCollector out, float x, float y, float z) {
            appendBreakBox(out, x, y, z, 1F, 1F, 1F);
        }

        private static void appendBreakBox(
                TextureCollector out, float x, float y, float z,
                float width, float height, float depth) {
            float expand = 0.006F;
            float originX = x - expand;
            float originY = y - expand;
            float originZ = z - expand;
            float expandedWidth = width + expand * 2F;
            float expandedHeight = height + expand * 2F;
            float expandedDepth = depth + expand * 2F;
            for (Face face : Face.values()) {
                appendBreakFace(out, originX, originY, originZ,
                        expandedWidth, expandedHeight, expandedDepth, face);
            }
        }

        private static void appendBreakFace(
                TextureCollector out, float x, float y, float z,
                float width, float height, float depth, Face face) {
            float[][] texture = {
                    {0F, 0F}, {0F, 1F}, {1F, 1F}, {1F, 0F}
            };
            int[] order = {0, 1, 2, 0, 2, 3};
            for (int index : order) {
                float[] corner = face.corners[index];
                out.add(x + corner[0] * width,
                        y + corner[1] * height,
                        z + corner[2] * depth,
                        texture[index][0], texture[index][1]);
            }
        }

        private void drawBreakOverlay() {
            int stage = breakMeshStage;
            if (breakProgram == 0 || stage < 0
                    || stage >= breakTextures.length) {
                return;
            }
            int texture = ensureBreakTexture(stage);
            if (texture == 0) return;
            GLES20.glUseProgram(breakProgram);
            GLES20.glUniformMatrix4fv(
                    breakMvpHandle, 1, false, mvp, 0);
            breakVertices.position(0);
            GLES20.glVertexAttribPointer(
                    breakPositionHandle, 3, GLES20.GL_FLOAT,
                    false, BREAK_STRIDE, breakVertices);
            GLES20.glEnableVertexAttribArray(breakPositionHandle);
            breakVertices.position(3);
            GLES20.glVertexAttribPointer(
                    breakTextureCoordinateHandle, 2, GLES20.GL_FLOAT,
                    false, BREAK_STRIDE, breakVertices);
            GLES20.glEnableVertexAttribArray(breakTextureCoordinateHandle);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glUniform1i(breakSamplerHandle, 0);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(
                    GLES20.GL_SRC_ALPHA,
                    GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glDepthMask(false);
            GLES20.glDrawArrays(
                    GLES20.GL_TRIANGLES, 0, breakVertexCount);
            GLES20.glDepthMask(true);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
            GLES20.glDisableVertexAttribArray(breakPositionHandle);
            GLES20.glDisableVertexAttribArray(
                    breakTextureCoordinateHandle);
            GLES20.glUseProgram(program);
        }

        private int ensureBreakTexture(int stage) {
            int texture = breakTextures[stage];
            if (texture != 0) return texture;
            Bitmap bitmap;
            synchronized (this) {
                bitmap = breakBitmaps[stage];
            }
            if (bitmap == null || bitmap.isRecycled()) return 0;
            int[] generated = new int[1];
            GLES20.glGenTextures(1, generated, 0);
            texture = generated[0];
            if (texture == 0) return 0;
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,
                    GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,
                    GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,
                    GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,
                    GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLUtils.texImage2D(
                    GLES20.GL_TEXTURE_2D, 0, bitmap, 0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
            breakTextures[stage] = texture;
            return texture;
        }

        private void clearBreakMesh() {
            breakVertices = null;
            breakVertexCount = 0;
            breakMeshX = Integer.MIN_VALUE;
            breakMeshY = Integer.MIN_VALUE;
            breakMeshZ = Integer.MIN_VALUE;
            breakMeshState = Integer.MIN_VALUE;
            breakMeshStage = -1;
        }

        private void ensureTerrainMesh(MiniMapSnapshot snapshot) {
            int nextOriginX = snapOrigin(snapshot.getSelfX());
            int nextOriginY = snapOrigin(snapshot.getSelfY());
            int nextOriginZ = snapOrigin(snapshot.getSelfZ());
            if (terrainVertices != null
                    && terrainRevision == snapshot.getTerrainRevision()
                    && blockAnimationRevision
                            == snapshot.getBlockAnimationRevision()
                    && !chestAnimationActive
                    && meshOriginX == nextOriginX
                    && meshOriginY == nextOriginY
                    && meshOriginZ == nextOriginZ) {
                return;
            }
            meshOriginX = nextOriginX;
            meshOriginY = nextOriginY;
            meshOriginZ = nextOriginZ;
            terrainRevision = snapshot.getTerrainRevision();
            blockAnimationRevision = snapshot.getBlockAnimationRevision();
            playerMeshSnapshot = null;
            chestAnimationActive = false;
            meshAnimationTimeMillis = SystemClock.uptimeMillis();

            FloatCollector vertices = new FloatCollector(96_000);
            int minimumX = meshOriginX - HORIZONTAL_RADIUS;
            int maximumX = meshOriginX + HORIZONTAL_RADIUS;
            int minimumY = meshOriginY - VERTICAL_RADIUS_DOWN;
            int maximumY = meshOriginY + VERTICAL_RADIUS_UP;
            int minimumZ = meshOriginZ - HORIZONTAL_RADIUS;
            int maximumZ = meshOriginZ + HORIZONTAL_RADIUS;
            for (int y = minimumY; y <= maximumY; y++) {
                for (int z = minimumZ; z <= maximumZ; z++) {
                    for (int x = minimumX; x <= maximumX; x++) {
                        int stateId = snapshot.getBlockState(x, y, z);
                        int shape = BlockRenderShape26_2.forState(stateId);
                        if (shape == BlockRenderShape26_2.AIR) continue;
                        int color = snapshot.getBlockColor(x, y, z);
                        if ((color >>> 24) == 0) {
                            color = BlockRenderShape26_2.fallbackColor(
                                    stateId, shape);
                        }
                        if ((color >>> 24) == 0) continue;
                        appendBlock(snapshot, vertices, x, y, z,
                                stateId, shape, color);
                    }
                }
            }
            terrainVertices = vertices.toBuffer();
            terrainVertexCount = vertices.vertexCount();
            if (chestAnimationActive) {
                scheduleRenderFrame(16L);
            }
        }

        private void appendBlock(
                MiniMapSnapshot snapshot, FloatCollector out,
                int x, int y, int z, int stateId, int shape, int color) {
            float localX = x - meshOriginX;
            float localY = y - meshOriginY;
            float localZ = z - meshOriginZ;
            String blockIdentifier =
                    snapshot.getBlockIdentifier(x, y, z);
            if (blockIdentifier.contains("campfire")) {
                addCampfire(out, localX, localY, localZ,
                        stateId, blockIdentifier, color);
                return;
            }
            if (OfficialBlockModels26_2.supportsFlatColorShape(shape)
                    && !BlockRenderShape26_2.isChest(shape)
                    && !BlockRenderShape26_2.isBed(shape)
                    && addOfficialBlockModel(out, stateId,
                    localX, localY, localZ, color)) {
                if (shape == BlockRenderShape26_2.ANVIL) {
                    addAnvilDamageMarks(
                            out, localX, localY, localZ, stateId);
                }
                return;
            }
            if (shape == BlockRenderShape26_2.SLAB_BOTTOM) {
                addBox(out, localX, localY, localZ,
                        1F, 0.5F, 1F, color);
                return;
            }
            if (shape == BlockRenderShape26_2.SLAB_TOP) {
                addBox(out, localX, localY + 0.5F, localZ,
                        1F, 0.5F, 1F, color);
                return;
            }
            if (shape == BlockRenderShape26_2.CARPET) {
                addBox(out, localX, localY, localZ,
                        1F, 1F / 16F, 1F, color);
                return;
            }
            if (shape == BlockRenderShape26_2.PRESSURE_PLATE) {
                float height = RedstoneRenderState26_2.powered(stateId)
                        ? 1F / 32F : 1F / 16F;
                addBox(out, localX + 1F / 16F, localY,
                        localZ + 1F / 16F,
                        14F / 16F, height, 14F / 16F, color);
                return;
            }
            if (BlockRenderShape26_2.isButton(shape)) {
                addButton(out, localX, localY, localZ, shape, color,
                        BlockRenderShape26_2.isButtonPressed(stateId));
                return;
            }
            if (shape == BlockRenderShape26_2.TRAPDOOR_BOTTOM) {
                addBox(out, localX, localY, localZ,
                        1F, 3F / 16F, 1F, color);
                return;
            }
            if (shape == BlockRenderShape26_2.TRAPDOOR_TOP) {
                addBox(out, localX, localY + 13F / 16F, localZ,
                        1F, 3F / 16F, 1F, color);
                return;
            }
            float trapdoorThickness = 3F / 16F;
            if (shape == BlockRenderShape26_2.TRAPDOOR_NORTH) {
                addBox(out, localX, localY,
                        localZ + 1F - trapdoorThickness,
                        1F, 1F, trapdoorThickness, color);
                return;
            }
            if (shape == BlockRenderShape26_2.TRAPDOOR_SOUTH) {
                addBox(out, localX, localY, localZ,
                        1F, 1F, trapdoorThickness, color);
                return;
            }
            if (shape == BlockRenderShape26_2.TRAPDOOR_WEST) {
                addBox(out, localX + 1F - trapdoorThickness,
                        localY, localZ,
                        trapdoorThickness, 1F, 1F, color);
                return;
            }
            if (shape == BlockRenderShape26_2.TRAPDOOR_EAST) {
                addBox(out, localX, localY, localZ,
                        trapdoorThickness, 1F, 1F, color);
                return;
            }
            if (shape == BlockRenderShape26_2.FENCE_GATE_NS_CLOSED
                    || shape == BlockRenderShape26_2.FENCE_GATE_NS_OPEN
                    || shape == BlockRenderShape26_2.FENCE_GATE_EW_CLOSED
                    || shape == BlockRenderShape26_2.FENCE_GATE_EW_OPEN) {
                addFenceGate(out, localX, localY, localZ, shape, color);
                return;
            }
            if (BlockRenderShape26_2.isDoor(shape)) {
                addDoor(out, localX, localY, localZ, shape, color);
                return;
            }
            if (BlockRenderShape26_2.isShelf(shape)) {
                addShelf(out, localX, localY, localZ, shape, color);
                return;
            }
            if (BlockRenderShape26_2.isSign(shape)
                    || BlockRenderShape26_2.isHangingSign(shape)) {
                addSign(out, localX, localY, localZ, shape, color);
                return;
            }
            if (BlockRenderShape26_2.isBanner(shape)) {
                addBanner(out, localX, localY, localZ, shape, color);
                return;
            }
            if (BlockRenderShape26_2.isBed(shape)) {
                addBed(out, localX, localY, localZ, shape, color);
                return;
            }
            if (BlockRenderShape26_2.isChest(shape)) {
                addChest(out, localX, localY, localZ,
                        stateId, shape, color,
                        chestOpennessForState(
                                snapshot, x, y, z, stateId, shape));
                return;
            }
            if (shape == BlockRenderShape26_2.END_PORTAL_FRAME_EMPTY
                    || shape == BlockRenderShape26_2.END_PORTAL_FRAME_FILLED) {
                addBox(out, localX, localY, localZ,
                        1F, 13F / 16F, 1F, 0xFF718066);
                if (shape == BlockRenderShape26_2.END_PORTAL_FRAME_FILLED) {
                    addBox(out, localX + 4F / 16F,
                            localY + 13F / 16F,
                            localZ + 4F / 16F,
                            8F / 16F, 3F / 16F, 8F / 16F,
                            0xFF6C946D);
                }
                return;
            }
            if (shape == BlockRenderShape26_2.SCAFFOLDING) {
                addScaffolding(out, localX, localY, localZ, color);
                return;
            }
            if (BlockRenderShape26_2.isSnowLayer(shape)) {
                addBox(out, localX, localY, localZ,
                        1F, BlockRenderShape26_2.snowHeight(shape), 1F, color);
                return;
            }
            float ladderThickness = 2F / 16F;
            if (shape == BlockRenderShape26_2.LADDER_NORTH) {
                addLadder(out, localX, localY,
                        localZ + 1F - ladderThickness,
                        true, ladderThickness, color);
                return;
            }
            if (shape == BlockRenderShape26_2.LADDER_SOUTH) {
                addLadder(out, localX, localY, localZ,
                        true, ladderThickness, color);
                return;
            }
            if (shape == BlockRenderShape26_2.LADDER_WEST) {
                addLadder(out, localX + 1F - ladderThickness,
                        localY, localZ,
                        false, ladderThickness, color);
                return;
            }
            if (shape == BlockRenderShape26_2.LADDER_EAST) {
                addLadder(out, localX, localY, localZ,
                        false, ladderThickness, color);
                return;
            }
            if (shape == BlockRenderShape26_2.STAIRS) {
                addStairs(out, localX, localY, localZ, stateId, color);
                return;
            }
            if (shape == BlockRenderShape26_2.FENCE) {
                addFence(out, localX, localY, localZ, stateId, color);
                return;
            }
            if (shape == BlockRenderShape26_2.WALL) {
                addWall(out, localX, localY, localZ, stateId, color);
                return;
            }
            if (shape == BlockRenderShape26_2.PANE) {
                addPane(out, localX, localY, localZ, stateId, color);
                return;
            }
            if (shape == BlockRenderShape26_2.PLANT
                    || shape == BlockRenderShape26_2.CROP) {
                float height = shape == BlockRenderShape26_2.CROP
                        ? CommonBlockRenderState26_2.cropHeight(stateId) : 0.9F;
                addCrossedPlant(out, localX, localY, localZ, height, color);
                return;
            }
            if (shape == BlockRenderShape26_2.FLUID) {
                addFluid(snapshot, out, x, y, z,
                        localX, localY, localZ, stateId, color);
                return;
            }
            if (shape == BlockRenderShape26_2.TORCH) {
                addNormalTorch(out, localX, localY, localZ, stateId, color);
                return;
            }
            if (shape == BlockRenderShape26_2.LANTERN) {
                addLantern(out, localX, localY, localZ, stateId, color);
                return;
            }
            if (shape == BlockRenderShape26_2.ANVIL) {
                addAnvil(out, localX, localY, localZ, stateId, color);
                return;
            }
            if (shape == BlockRenderShape26_2.REDSTONE_WIRE) {
                addRedstoneWire(out, localX, localY, localZ, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.REDSTONE_TORCH
                    || shape == BlockRenderShape26_2.REDSTONE_WALL_TORCH) {
                addRedstoneTorch(out, localX, localY, localZ, stateId,
                        shape == BlockRenderShape26_2.REDSTONE_WALL_TORCH);
                return;
            }
            if (shape == BlockRenderShape26_2.REPEATER
                    || shape == BlockRenderShape26_2.COMPARATOR) {
                addRedstoneComponent(out, localX, localY, localZ,
                        stateId, shape == BlockRenderShape26_2.COMPARATOR);
                return;
            }
            if (shape == BlockRenderShape26_2.LEVER) {
                addLever(out, localX, localY, localZ, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.DAYLIGHT_DETECTOR) {
                addDaylightDetector(out, localX, localY, localZ, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.TRIPWIRE) {
                addTripwire(out, localX, localY, localZ, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.TRIPWIRE_HOOK) {
                addTripwireHook(out, localX, localY, localZ, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.PISTON
                    || shape == BlockRenderShape26_2.PISTON_HEAD) {
                addPiston(out, localX, localY, localZ, stateId,
                        shape == BlockRenderShape26_2.PISTON_HEAD
                                || RedstoneRenderState26_2.path(stateId)
                                .equals("moving_piston"));
                return;
            }
            if (shape == BlockRenderShape26_2.RAIL) {
                addRail(out, localX, localY, localZ, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.HOPPER) {
                addHopper(out, localX, localY, localZ, color);
                return;
            }
            if (shape == BlockRenderShape26_2.LIGHTNING_ROD) {
                addLightningRod(out, localX, localY, localZ, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.SCULK_SENSOR) {
                addSculkSensor(out, localX, localY, localZ, stateId);
                return;
            }
            if (shape == BlockRenderShape26_2.REDSTONE_LAMP
                    || shape == BlockRenderShape26_2.OBSERVER
                    || shape == BlockRenderShape26_2.COPPER_BULB) {
                addStatefulCube(out, localX, localY, localZ,
                        stateId, shape, color);
                return;
            }
            if (!fullCube(snapshot, x, y + 1, z)) {
                addFace(out, localX, localY, localZ, Face.TOP, color, 1.08F);
            }
            if (!fullCube(snapshot, x, y - 1, z)) {
                addFace(out, localX, localY, localZ, Face.BOTTOM, color, 0.64F);
            }
            if (!fullCube(snapshot, x, y, z - 1)) {
                addFace(out, localX, localY, localZ, Face.NORTH, color, 0.86F);
            }
            if (!fullCube(snapshot, x, y, z + 1)) {
                addFace(out, localX, localY, localZ, Face.SOUTH, color, 0.93F);
            }
            if (!fullCube(snapshot, x - 1, y, z)) {
                addFace(out, localX, localY, localZ, Face.WEST, color, 0.76F);
            }
            if (!fullCube(snapshot, x + 1, y, z)) {
                addFace(out, localX, localY, localZ, Face.EAST, color, 0.82F);
            }
        }

        private static boolean addOfficialBlockModel(
                FloatCollector out, int stateId,
                float x, float y, float z, int color) {
            OfficialBlockModels26_2.Model model =
                    OfficialBlockModels26_2.forState(stateId);
            if (model == null || model.isSimpleUnitCube()
                    || model.vertices().length < 9) return false;
            float[] vertices = model.vertices();
            for (int index = 0; index + 8 < vertices.length; index += 9) {
                float ax = vertices[index];
                float ay = vertices[index + 1];
                float az = vertices[index + 2];
                float bx = vertices[index + 3];
                float by = vertices[index + 4];
                float bz = vertices[index + 5];
                float cx = vertices[index + 6];
                float cy = vertices[index + 7];
                float cz = vertices[index + 8];
                float nx = (by - ay) * (cz - az)
                        - (bz - az) * (cy - ay);
                float ny = (bz - az) * (cx - ax)
                        - (bx - ax) * (cz - az);
                float nz = (bx - ax) * (cy - ay)
                        - (by - ay) * (cx - ax);
                float shade = Math.abs(ny) >= Math.abs(nx)
                        && Math.abs(ny) >= Math.abs(nz)
                        ? (ny >= 0F ? 1.08F : .64F)
                        : Math.abs(nx) >= Math.abs(nz)
                        ? (nx >= 0F ? .82F : .76F)
                        : (nz >= 0F ? .93F : .86F);
                float red = Math.min(1F,
                        ((color >>> 16) & 0xFF) / 255F * shade);
                float green = Math.min(1F,
                        ((color >>> 8) & 0xFF) / 255F * shade);
                float blue = Math.min(1F,
                        (color & 0xFF) / 255F * shade);
                out.add(x + ax, y + ay, z + az, red, green, blue);
                out.add(x + bx, y + by, z + bz, red, green, blue);
                out.add(x + cx, y + cy, z + cz, red, green, blue);
            }
            return true;
        }

        private static boolean appendOfficialBreakShape(
                TextureCollector out, int stateId,
                float x, float y, float z) {
            OfficialBlockModels26_2.Model model =
                    OfficialBlockModels26_2.forState(stateId);
            if (model == null || model.isSimpleUnitCube()
                    || model.vertices().length < 9) return false;
            float[] vertices = model.vertices();
            for (int index = 0; index + 8 < vertices.length; index += 9) {
                float ax = vertices[index];
                float ay = vertices[index + 1];
                float az = vertices[index + 2];
                float bx = vertices[index + 3];
                float by = vertices[index + 4];
                float bz = vertices[index + 5];
                float cx = vertices[index + 6];
                float cy = vertices[index + 7];
                float cz = vertices[index + 8];
                float nx = (by - ay) * (cz - az)
                        - (bz - az) * (cy - ay);
                float ny = (bz - az) * (cx - ax)
                        - (bx - ax) * (cz - az);
                float nz = (bx - ax) * (cy - ay)
                        - (by - ay) * (cx - ax);
                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (length > .00001F) {
                    nx /= length;
                    ny /= length;
                    nz /= length;
                }
                float[][] points = {{ax, ay, az}, {bx, by, bz}, {cx, cy, cz}};
                for (float[] point : points) {
                    float u;
                    float v;
                    if (Math.abs(ny) >= Math.abs(nx)
                            && Math.abs(ny) >= Math.abs(nz)) {
                        u = point[0];
                        v = point[2];
                    } else if (Math.abs(nx) >= Math.abs(nz)) {
                        u = point[2];
                        v = 1F - point[1];
                    } else {
                        u = point[0];
                        v = 1F - point[1];
                    }
                    out.add(x + point[0] + nx * .006F,
                            y + point[1] + ny * .006F,
                            z + point[2] + nz * .006F,
                            clamp(u, 0F, 1F), clamp(v, 0F, 1F));
                }
            }
            return true;
        }

        private static void addDoor(
                FloatCollector out, float x, float y, float z,
                int shape, int color) {
            float thickness = 3F / 16F;
            if (shape == BlockRenderShape26_2.DOOR_NORTH) {
                addBox(out, x, y, z + 1F - thickness,
                        1F, 1F, thickness, color);
            } else if (shape == BlockRenderShape26_2.DOOR_SOUTH) {
                addBox(out, x, y, z,
                        1F, 1F, thickness, color);
            } else if (shape == BlockRenderShape26_2.DOOR_WEST) {
                addBox(out, x + 1F - thickness, y, z,
                        thickness, 1F, 1F, color);
            } else {
                addBox(out, x, y, z,
                        thickness, 1F, 1F, color);
            }
        }

        private static void addButton(
                FloatCollector out, float x, float y, float z,
                int shape, int color, boolean pressed) {
            float wide = 6F / 16F;
            float shortSide = 4F / 16F;
            float height = (pressed ? 1F : 2F) / 16F;
            int renderedColor = pressed
                    ? shadeColor(color, 0.88F) : color;
            if (shape == BlockRenderShape26_2.BUTTON_FLOOR) {
                addBox(out, x + 5F / 16F, y, z + 6F / 16F,
                        wide, height, shortSide, renderedColor);
            } else if (shape == BlockRenderShape26_2.BUTTON_CEILING) {
                addBox(out, x + 5F / 16F, y + 1F - height,
                        z + 6F / 16F,
                        wide, height, shortSide, renderedColor);
            } else if (shape == BlockRenderShape26_2.BUTTON_NORTH) {
                addBox(out, x + 5F / 16F, y + 6F / 16F,
                        z + 1F - height,
                        wide, shortSide, height, renderedColor);
            } else if (shape == BlockRenderShape26_2.BUTTON_SOUTH) {
                addBox(out, x + 5F / 16F, y + 6F / 16F, z,
                        wide, shortSide, height, renderedColor);
            } else if (shape == BlockRenderShape26_2.BUTTON_WEST) {
                addBox(out, x + 1F - height, y + 6F / 16F,
                        z + 5F / 16F,
                        height, shortSide, wide, renderedColor);
            } else {
                addBox(out, x, y + 6F / 16F, z + 5F / 16F,
                        height, shortSide, wide, renderedColor);
            }
        }

        private static void addStairs(
                FloatCollector out, float x, float y, float z,
                int stateId, int color) {
            boolean top = CommonBlockRenderState26_2.stairTop(stateId);
            int facing = CommonBlockRenderState26_2.stairFacing(stateId);
            float slabY = top ? y + 0.5F : y;
            addBox(out, x, slabY, z, 1F, 0.5F, 1F, color);
            float stepY = top ? y : y + 0.5F;
            if (facing == RedstoneRenderState26_2.NORTH) {
                addBox(out, x, stepY, z + 0.5F, 1F, 0.5F, 0.5F, color);
            } else if (facing == RedstoneRenderState26_2.SOUTH) {
                addBox(out, x, stepY, z, 1F, 0.5F, 0.5F, color);
            } else if (facing == RedstoneRenderState26_2.WEST) {
                addBox(out, x + 0.5F, stepY, z, 0.5F, 0.5F, 1F, color);
            } else {
                addBox(out, x, stepY, z, 0.5F, 0.5F, 1F, color);
            }
        }

        private static void addFluid(
                MiniMapSnapshot snapshot, FloatCollector out,
                int blockX, int blockY, int blockZ,
                float x, float y, float z, int stateId, int color) {
            float height = CommonBlockRenderState26_2.fluidHeight(stateId);
            String fluid = RedstoneRenderState26_2.path(stateId);
            if (!sameFluid(snapshot, blockX, blockY + 1, blockZ, fluid)) {
                addScaledFace(out, x, y, z, 1F, height, 1F,
                        Face.TOP, color, 1.08F);
            }
            if (!sameFluid(snapshot, blockX, blockY, blockZ - 1, fluid)
                    && !fullCube(snapshot, blockX, blockY, blockZ - 1)) {
                addScaledFace(out, x, y, z, 1F, height, 1F,
                        Face.NORTH, color, 0.86F);
            }
            if (!sameFluid(snapshot, blockX, blockY, blockZ + 1, fluid)
                    && !fullCube(snapshot, blockX, blockY, blockZ + 1)) {
                addScaledFace(out, x, y, z, 1F, height, 1F,
                        Face.SOUTH, color, 0.93F);
            }
            if (!sameFluid(snapshot, blockX - 1, blockY, blockZ, fluid)
                    && !fullCube(snapshot, blockX - 1, blockY, blockZ)) {
                addScaledFace(out, x, y, z, 1F, height, 1F,
                        Face.WEST, color, 0.76F);
            }
            if (!sameFluid(snapshot, blockX + 1, blockY, blockZ, fluid)
                    && !fullCube(snapshot, blockX + 1, blockY, blockZ)) {
                addScaledFace(out, x, y, z, 1F, height, 1F,
                        Face.EAST, color, 0.82F);
            }
        }

        private static boolean sameFluid(
                MiniMapSnapshot snapshot, int x, int y, int z, String fluid) {
            int state = snapshot.getBlockState(x, y, z);
            return BlockRenderShape26_2.forState(state)
                    == BlockRenderShape26_2.FLUID
                    && RedstoneRenderState26_2.path(state).equals(fluid);
        }

        private static void addFence(
                FloatCollector out, float x, float y, float z,
                int stateId, int color) {
            addBox(out, x + 6F / 16F, y, z + 6F / 16F,
                    4F / 16F, 1.5F, 4F / 16F, color);
            for (int direction = 0; direction < 4; direction++) {
                if (!CommonBlockRenderState26_2.fourWayConnected(
                        stateId, direction)) continue;
                addFenceArm(out, x, y, z, direction, color);
            }
        }

        private static void addFenceArm(
                FloatCollector out, float x, float y, float z,
                int direction, int color) {
            for (float railY : new float[]{6F / 16F, 12F / 16F}) {
                if (direction == RedstoneRenderState26_2.NORTH) {
                    addBox(out, x + 7F / 16F, y + railY, z,
                            2F / 16F, 2F / 16F, 0.5F, color);
                } else if (direction == RedstoneRenderState26_2.SOUTH) {
                    addBox(out, x + 7F / 16F, y + railY, z + 0.5F,
                            2F / 16F, 2F / 16F, 0.5F, color);
                } else if (direction == RedstoneRenderState26_2.WEST) {
                    addBox(out, x, y + railY, z + 7F / 16F,
                            0.5F, 2F / 16F, 2F / 16F, color);
                } else {
                    addBox(out, x + 0.5F, y + railY, z + 7F / 16F,
                            0.5F, 2F / 16F, 2F / 16F, color);
                }
            }
        }

        private static void addWall(
                FloatCollector out, float x, float y, float z,
                int stateId, int color) {
            if (CommonBlockRenderState26_2.wallPost(stateId)) {
                addBox(out, x + 4F / 16F, y, z + 4F / 16F,
                        8F / 16F, 1.5F, 8F / 16F, color);
            }
            for (int direction = 0; direction < 4; direction++) {
                int connection = CommonBlockRenderState26_2.wallConnection(
                        stateId, direction);
                if (connection == 0) continue;
                float height = connection == 2 ? 1.5F : 13F / 16F;
                if (direction == RedstoneRenderState26_2.NORTH) {
                    addBox(out, x + 5F / 16F, y, z,
                            6F / 16F, height, 0.5F, color);
                } else if (direction == RedstoneRenderState26_2.SOUTH) {
                    addBox(out, x + 5F / 16F, y, z + 0.5F,
                            6F / 16F, height, 0.5F, color);
                } else if (direction == RedstoneRenderState26_2.WEST) {
                    addBox(out, x, y, z + 5F / 16F,
                            0.5F, height, 6F / 16F, color);
                } else {
                    addBox(out, x + 0.5F, y, z + 5F / 16F,
                            0.5F, height, 6F / 16F, color);
                }
            }
        }

        private static void addPane(
                FloatCollector out, float x, float y, float z,
                int stateId, int color) {
            float thickness = 2F / 16F;
            boolean any = false;
            for (int direction = 0; direction < 4; direction++) {
                if (!CommonBlockRenderState26_2.fourWayConnected(
                        stateId, direction)) continue;
                any = true;
                if (direction == RedstoneRenderState26_2.NORTH) {
                    addBox(out, x + 0.5F - thickness / 2F, y, z,
                            thickness, 1F, 0.5F, color);
                } else if (direction == RedstoneRenderState26_2.SOUTH) {
                    addBox(out, x + 0.5F - thickness / 2F, y, z + 0.5F,
                            thickness, 1F, 0.5F, color);
                } else if (direction == RedstoneRenderState26_2.WEST) {
                    addBox(out, x, y, z + 0.5F - thickness / 2F,
                            0.5F, 1F, thickness, color);
                } else {
                    addBox(out, x + 0.5F, y,
                            z + 0.5F - thickness / 2F,
                            0.5F, 1F, thickness, color);
                }
            }
            if (!any) {
                addBox(out, x + 0.5F - thickness / 2F, y, z,
                        thickness, 1F, 1F, color);
                addBox(out, x, y, z + 0.5F - thickness / 2F,
                        1F, 1F, thickness, color);
            }
        }

        private static void addCrossedPlant(
                FloatCollector out, float x, float y, float z,
                float height, int color) {
            float thickness = 1F / 32F;
            addBox(out, x + 0.5F - thickness / 2F, y,
                    z + 1F / 16F,
                    thickness, height, 14F / 16F, color);
            addBox(out, x + 1F / 16F, y,
                    z + 0.5F - thickness / 2F,
                    14F / 16F, height, thickness, color);
        }

        private static void addNormalTorch(
                FloatCollector out, float x, float y, float z,
                int stateId, int color) {
            boolean wall = CommonBlockRenderState26_2
                    .wallMountedTorch(stateId);
            int flame = RedstoneRenderState26_2.path(stateId)
                    .startsWith("soul_") ? 0xFF62B5AF : 0xFFFFB568;
            int stem = 0xFF8D6846;
            float centerX = x + 0.5F;
            float centerZ = z + 0.5F;
            float bottom = y;
            if (wall) {
                int facing = CommonBlockRenderState26_2.torchFacing(stateId);
                float[] direction = horizontalDirection(facing);
                centerX += direction[0] * 5F / 16F;
                centerZ += direction[1] * 5F / 16F;
                bottom += 3F / 16F;
            }
            addBox(out, centerX - 1F / 16F, bottom,
                    centerZ - 1F / 16F,
                    2F / 16F, 10F / 16F, 2F / 16F, stem);
            addBox(out, centerX - 2F / 16F, bottom + 8F / 16F,
                    centerZ - 2F / 16F,
                    4F / 16F, 4F / 16F, 4F / 16F, flame);
        }

        private static void addLantern(
                FloatCollector out, float x, float y, float z,
                int stateId, int color) {
            boolean hanging = CommonBlockRenderState26_2
                    .lanternHanging(stateId);
            float baseY = hanging ? y + 3F / 16F : y;
            int frame = 0xFF62564A;
            addBox(out, x + 4F / 16F, baseY,
                    z + 4F / 16F,
                    8F / 16F, 9F / 16F, 8F / 16F, color);
            addBox(out, x + 3F / 16F, baseY,
                    z + 3F / 16F,
                    10F / 16F, 2F / 16F, 10F / 16F, frame);
            addBox(out, x + 3F / 16F, baseY + 8F / 16F,
                    z + 3F / 16F,
                    10F / 16F, 2F / 16F, 10F / 16F, frame);
            addBox(out, x + 6F / 16F, baseY + 10F / 16F,
                    z + 7F / 16F,
                    4F / 16F, 4F / 16F, 2F / 16F, frame);
            if (hanging) {
                addBox(out, x + 7F / 16F, y + 14F / 16F,
                        z + 7F / 16F,
                        2F / 16F, 2F / 16F, 2F / 16F, frame);
            }
        }

        private static void addAnvil(
                FloatCollector out, float x, float y, float z,
                int stateId, int color) {
            boolean spansX = CommonBlockRenderState26_2.offset(stateId) % 2 == 0;
            addBox(out, x + 4F / 16F, y, z + 4F / 16F,
                    8F / 16F, 3F / 16F, 8F / 16F, color);
            addBox(out, x + 6F / 16F, y + 3F / 16F,
                    z + 6F / 16F,
                    4F / 16F, 7F / 16F, 4F / 16F,
                    shadeColor(color, 0.88F));
            if (spansX) {
                addBox(out, x, y + 10F / 16F, z + 3F / 16F,
                        1F, 6F / 16F, 10F / 16F, color);
            } else {
                addBox(out, x + 3F / 16F, y + 10F / 16F, z,
                        10F / 16F, 6F / 16F, 1F, color);
            }
            addAnvilDamageMarks(out, x, y, z, stateId);
        }

        private static void addAnvilDamageMarks(
                FloatCollector out, float x, float y, float z, int stateId) {
            int damage = BlockRenderShape26_2.anvilDamageStage(stateId);
            if (damage == 0) return;
            boolean spansX = CommonBlockRenderState26_2.offset(stateId) % 2 == 0;
            float thin = 1F / 64F;
            String[] mask = damage == 1
                    ? CHIPPED_ANVIL_TOP_MASK : DAMAGED_ANVIL_TOP_MASK;
            for (int pixelZ = 0; pixelZ < mask.length; pixelZ++) {
                String row = mask[pixelZ];
                for (int pixelX = 0; pixelX < row.length(); pixelX++) {
                    char mark = row.charAt(pixelX);
                    if (mark == '.') continue;
                    int orientedX = spansX ? pixelX : pixelZ;
                    int orientedZ = spansX ? pixelZ : 15 - pixelX;
                    int crack = mark == '#'
                            ? 0xFF343331 : 0xFF4B4946;
                    addBox(out,
                            x + orientedX / 16F,
                            y + 1F + thin,
                            z + orientedZ / 16F,
                            1F / 16F, thin, 1F / 16F, crack);
                }
            }
        }

        // Exact changed pixels from the official 26.2 chipped/damaged top
        // textures compared with anvil_top.png.
        private static final String[] CHIPPED_ANVIL_TOP_MASK = {
                ".......+........", "................",
                "....#++.#.......", "...########+....",
                ".....+##+#++....", "....++##+#+++...",
                "...++#.+#+##....", "...+#+##++#++...",
                "...#+++######...", "...##+.+#.+.....",
                "....+...++++....", "....######++....",
                "....+###+.......", "................",
                "................", "................"};
        private static final String[] DAMAGED_ANVIL_TOP_MASK = {
                ".......+....+...", ".....#.....#....",
                "....##+.###+....", "...########+....",
                ".....+##+#++....", "....++##+#+++...",
                "...++#.+#+##....", "...+#+##++##+...",
                "...#+++####+#...", "...##+.+#+.#....",
                "....#..++++++...", "....######+.#...",
                "....+####..+....", "...+....++#+....",
                "......+++##++...", "....+..+#..+...."};

        private static void addRedstoneWire(
                FloatCollector out, float x, float y, float z, int stateId) {
            int color = RedstoneRenderState26_2.redstoneColor(
                    RedstoneRenderState26_2.power(stateId));
            float height = 1F / 64F;
            float width = 2F / 16F;
            addBox(out, x + 6F / 16F, y + 1F / 128F,
                    z + 6F / 16F, 4F / 16F, height, 4F / 16F, color);
            addWireArm(out, x, y, z, stateId,
                    RedstoneRenderState26_2.NORTH, width, height, color);
            addWireArm(out, x, y, z, stateId,
                    RedstoneRenderState26_2.SOUTH, width, height, color);
            addWireArm(out, x, y, z, stateId,
                    RedstoneRenderState26_2.WEST, width, height, color);
            addWireArm(out, x, y, z, stateId,
                    RedstoneRenderState26_2.EAST, width, height, color);
        }

        private static void addWireArm(
                FloatCollector out, float x, float y, float z, int stateId,
                int direction, float width, float height, int color) {
            int connection = RedstoneRenderState26_2.wireConnection(
                    stateId, direction);
            if (connection == RedstoneRenderState26_2.CONNECTION_NONE) return;
            if (direction == RedstoneRenderState26_2.NORTH) {
                addBox(out, x + 0.5F - width / 2F, y, z,
                        width, height, 0.5F, color);
                if (connection == RedstoneRenderState26_2.CONNECTION_UP) {
                    addBox(out, x + 0.5F - width / 2F, y, z,
                            width, 1F, height, color);
                }
            } else if (direction == RedstoneRenderState26_2.SOUTH) {
                addBox(out, x + 0.5F - width / 2F, y, z + 0.5F,
                        width, height, 0.5F, color);
                if (connection == RedstoneRenderState26_2.CONNECTION_UP) {
                    addBox(out, x + 0.5F - width / 2F, y,
                            z + 1F - height, width, 1F, height, color);
                }
            } else if (direction == RedstoneRenderState26_2.WEST) {
                addBox(out, x, y, z + 0.5F - width / 2F,
                        0.5F, height, width, color);
                if (connection == RedstoneRenderState26_2.CONNECTION_UP) {
                    addBox(out, x, y, z + 0.5F - width / 2F,
                            height, 1F, width, color);
                }
            } else {
                addBox(out, x + 0.5F, y, z + 0.5F - width / 2F,
                        0.5F, height, width, color);
                if (connection == RedstoneRenderState26_2.CONNECTION_UP) {
                    addBox(out, x + 1F - height, y,
                            z + 0.5F - width / 2F,
                            height, 1F, width, color);
                }
            }
        }

        private static void addRedstoneTorch(
                FloatCollector out, float x, float y, float z,
                int stateId, boolean wall) {
            boolean lit = RedstoneRenderState26_2.lit(stateId);
            int stem = lit ? 0xFFB34C3D : 0xFF70463E;
            int tip = lit ? 0xFFFF7A54 : 0xFF6C4039;
            float centerX = x + 0.5F;
            float centerZ = z + 0.5F;
            float bottom = y;
            if (wall) {
                int facing = RedstoneRenderState26_2.facing4(stateId);
                float[] direction = horizontalDirection(facing);
                centerX += direction[0] * 5F / 16F;
                centerZ += direction[1] * 5F / 16F;
                bottom += 3F / 16F;
                addOrientedBox(out, x + 0.5F, bottom, z + 0.5F,
                        direction[0] * 3F / 16F,
                        direction[1] * 3F / 16F,
                        2F / 16F, 8F / 16F, 2F / 16F,
                        facingYaw(facing), stem);
            } else {
                addBox(out, centerX - 1F / 16F, bottom,
                        centerZ - 1F / 16F,
                        2F / 16F, 10F / 16F, 2F / 16F, stem);
            }
            addBox(out, centerX - 2F / 16F, bottom + 8F / 16F,
                    centerZ - 2F / 16F,
                    4F / 16F, 3F / 16F, 4F / 16F, tip);
        }

        private static void addRedstoneComponent(
                FloatCollector out, float x, float y, float z,
                int stateId, boolean comparator) {
            boolean powered = RedstoneRenderState26_2.powered(stateId);
            int facing = RedstoneRenderState26_2.facing4(stateId);
            // Vanilla diode models are authored facing south, unlike most of
            // the small directional models in this renderer.
            float yaw = southFacingYaw(facing);
            int base = comparator ? 0xFFB5AAA3 : 0xFFB9ADA7;
            int line = powered ? 0xFFD94E3F : 0xFF70423C;
            addBox(out, x, y, z, 1F, 2F / 16F, 1F, base);
            if (comparator) {
                addTinyTorch(out, x, y, z,
                        -3F / 16F, 4F / 16F, yaw, line, 5F / 16F);
                addTinyTorch(out, x, y, z,
                        3F / 16F, 4F / 16F, yaw, line, 5F / 16F);
                int front = RedstoneRenderState26_2.comparatorSubtracting(stateId)
                        ? 0xFFD94E3F : line;
                addTinyTorch(out, x, y, z,
                        0F, -5F / 16F, yaw, front, 3F / 16F);
            } else {
                addTinyTorch(out, x, y, z,
                        0F, -5F / 16F, yaw, line, 5F / 16F);
                float delayZ = (-3F + RedstoneRenderState26_2
                        .repeaterDelay(stateId) * 2F) / 16F;
                if (RedstoneRenderState26_2.repeaterLocked(stateId)) {
                    addOrientedBox(out, x + 0.5F, y + 2F / 16F,
                            z + 0.5F, 0F, delayZ,
                            12F / 16F, 2F / 16F, 2F / 16F,
                            yaw, 0xFF66645E);
                } else {
                    addTinyTorch(out, x, y, z,
                            0F, delayZ, yaw, line, 5F / 16F);
                }
            }
        }

        private static void addTinyTorch(
                FloatCollector out, float x, float y, float z,
                float offsetX, float offsetZ, float yaw, int color,
                float height) {
            addOrientedBox(out, x + 0.5F, y + 2F / 16F, z + 0.5F,
                    offsetX, offsetZ,
                    2F / 16F, height, 2F / 16F, yaw, color);
        }

        private static void addLever(
                FloatCollector out, float x, float y, float z, int stateId) {
            int facing = RedstoneRenderState26_2.facing4(stateId);
            boolean powered = RedstoneRenderState26_2.powered(stateId);
            int face = RedstoneRenderState26_2.mountingFace(stateId);
            int base = 0xFF77736B;
            int handle = powered ? 0xFFB35A46 : 0xFF8D795E;
            float yaw = facingYaw(facing);
            if (face == 0) {
                addOrientedBox(out, x + 0.5F, y, z + 0.5F,
                        0F, 0F, 6F / 16F, 3F / 16F,
                        8F / 16F, yaw, base);
                addTiltedLeverHandle(out, x + 0.5F, y + 2F / 16F,
                        z + 0.5F, yaw, powered ? -1F : 1F,
                        false, false, handle);
            } else if (face == 2) {
                addOrientedBox(out, x + 0.5F, y + 13F / 16F,
                        z + 0.5F, 0F, 0F, 6F / 16F,
                        3F / 16F, 8F / 16F, yaw, base);
                addTiltedLeverHandle(out, x + 0.5F, y + 14F / 16F,
                        z + 0.5F, yaw, powered ? 1F : -1F,
                        true, false, handle);
            } else {
                float[] direction = horizontalDirection(facing);
                float bx = x + 0.5F + direction[0] * 13F / 32F;
                float bz = z + 0.5F + direction[1] * 13F / 32F;
                boolean alongX = direction[0] != 0F;
                addBox(out,
                        bx - (alongX ? 3F : 4F) / 16F,
                        y + 5F / 16F,
                        bz - (alongX ? 4F : 3F) / 16F,
                        (alongX ? 3F : 8F) / 16F,
                        6F / 16F,
                        (alongX ? 8F : 3F) / 16F, base);
                addTiltedLeverHandle(out, bx, y + 0.5F, bz,
                        yaw, powered ? -1F : 1F,
                        false, true, handle);
            }
        }

        private static void addTiltedLeverHandle(
                FloatCollector out, float pivotX, float pivotY, float pivotZ,
                float yaw, float tiltDirection, boolean downward,
                boolean wall, int color) {
            float radians = (float) Math.toRadians(yaw);
            float localX = (float) Math.sin(radians);
            float localZ = (float) Math.cos(radians);
            for (int segment = 0; segment < 5; segment++) {
                float t = (segment + 0.5F) / 5F;
                float horizontal = tiltDirection * t * 7F / 16F;
                float vertical = t * 7F / 16F * (downward ? -1F : 1F);
                if (wall) {
                    vertical = tiltDirection * t * 5F / 16F;
                    horizontal = -t * 6F / 16F;
                }
                addBox(out,
                        pivotX + localX * horizontal - 1F / 16F,
                        pivotY + vertical,
                        pivotZ + localZ * horizontal - 1F / 16F,
                        2F / 16F, 2F / 16F, 2F / 16F, color);
            }
        }

        private static void addDaylightDetector(
                FloatCollector out, float x, float y, float z, int stateId) {
            boolean inverted = RedstoneRenderState26_2.daylightInverted(stateId);
            int edge = 0xFF705641;
            int panel = inverted ? 0xFF65707A : 0xFFB59A73;
            int power = RedstoneRenderState26_2.power(stateId);
            panel = power > 0 ? shadeColor(panel, 1.08F) : panel;
            addBox(out, x, y, z, 1F, 6F / 16F, 1F, edge);
            addBox(out, x + 1F / 16F, y + 6F / 16F,
                    z + 1F / 16F,
                    14F / 16F, 1F / 32F, 14F / 16F, panel);
        }

        private static void addTripwire(
                FloatCollector out, float x, float y, float z, int stateId) {
            int color = RedstoneRenderState26_2.powered(stateId)
                    ? 0xFF9C5C52 : 0xFF666968;
            float width = 1F / 32F;
            float height = 1F / 64F;
            float wireY = y + (RedstoneRenderState26_2
                    .tripwireAttached(stateId) ? 1F : 2F) / 16F;
            addBox(out, x + 0.5F - width, wireY,
                    z + 0.5F - width,
                    width * 2F, height, width * 2F, color);
            for (int direction = 0; direction < 4; direction++) {
                if (!RedstoneRenderState26_2.tripwireConnected(
                        stateId, direction)) continue;
                if (direction < 2) {
                    float startZ = direction == 0 ? z : z + 0.5F;
                    addBox(out, x + 0.5F - width, wireY, startZ,
                            width * 2F, height, 0.5F, color);
                } else {
                    float startX = direction == 2 ? x : x + 0.5F;
                    addBox(out, startX, wireY, z + 0.5F - width,
                            0.5F, height, width * 2F, color);
                }
            }
        }

        private static void addTripwireHook(
                FloatCollector out, float x, float y, float z, int stateId) {
            int facing = RedstoneRenderState26_2.facing4(stateId);
            float[] direction = horizontalDirection(facing);
            float centerX = x + 0.5F + direction[0] * 6F / 16F;
            float centerZ = z + 0.5F + direction[1] * 6F / 16F;
            int color = RedstoneRenderState26_2.powered(stateId)
                    ? 0xFFB55A47 : 0xFF81786A;
            addBox(out, centerX - 2F / 16F, y + 5F / 16F,
                    centerZ - 2F / 16F,
                    4F / 16F, 6F / 16F, 4F / 16F, color);
            addOrientedBox(out, centerX, y + 4F / 16F, centerZ,
                    0F, -direction[1] * 2F / 16F,
                    2F / 16F, 5F / 16F, 6F / 16F,
                    facingYaw(facing), shadeColor(color, 0.82F));
        }

        private static void addPiston(
                FloatCollector out, float x, float y, float z,
                int stateId, boolean headOnly) {
            int facing = RedstoneRenderState26_2.facing6(stateId);
            boolean sticky = RedstoneRenderState26_2.pistonSticky(stateId);
            boolean extended = headOnly
                    || RedstoneRenderState26_2.pistonExtended(stateId);
            int body = 0xFF827466;
            int face = sticky ? 0xFF67885D : 0xFF987A53;
            if (!headOnly && !extended) {
                addAxisBodyBehindFace(out, x, y, z, facing,
                        4F / 16F, body);
                addAxisCap(out, x, y, z, facing, 4F / 16F, face);
                return;
            }
            if (!headOnly) {
                addAxisBodyBehindFace(out, x, y, z, facing,
                        4F / 16F, body);
                addAxisRodInFrontGap(out, x, y, z, facing,
                        4F / 16F, 0xFF826D54);
                return;
            }
            float cap = 4F / 16F;
            addAxisCap(out, x, y, z, facing, cap, face);
            addAxisRodBehindFace(out, x, y, z, facing, cap,
                    RedstoneRenderState26_2.pistonHeadShort(stateId)
                            ? 8F / 16F : 12F / 16F,
                    0xFF826D54);
        }

        private static void addAxisBodyBehindFace(
                FloatCollector out, float x, float y, float z,
                int direction, float frontGap, int color) {
            if (direction == RedstoneRenderState26_2.NORTH) {
                addBox(out, x, y, z + frontGap,
                        1F, 1F, 1F - frontGap, color);
            } else if (direction == RedstoneRenderState26_2.SOUTH) {
                addBox(out, x, y, z, 1F, 1F, 1F - frontGap, color);
            } else if (direction == RedstoneRenderState26_2.WEST) {
                addBox(out, x + frontGap, y, z,
                        1F - frontGap, 1F, 1F, color);
            } else if (direction == RedstoneRenderState26_2.EAST) {
                addBox(out, x, y, z, 1F - frontGap, 1F, 1F, color);
            } else if (direction == RedstoneRenderState26_2.DOWN) {
                addBox(out, x, y + frontGap, z,
                        1F, 1F - frontGap, 1F, color);
            } else {
                addBox(out, x, y, z, 1F, 1F - frontGap, 1F, color);
            }
        }

        private static void addAxisRodBehindFace(
                FloatCollector out, float x, float y, float z,
                int direction, float capThickness, float length, int color) {
            float size = 4F / 16F;
            if (direction == RedstoneRenderState26_2.NORTH) {
                addBox(out, x + 6F / 16F, y + 6F / 16F,
                        z + capThickness, size, size, length, color);
            } else if (direction == RedstoneRenderState26_2.SOUTH) {
                addBox(out, x + 6F / 16F, y + 6F / 16F,
                        z + 1F - capThickness - length,
                        size, size, length, color);
            } else if (direction == RedstoneRenderState26_2.WEST) {
                addBox(out, x + capThickness, y + 6F / 16F,
                        z + 6F / 16F, length, size, size, color);
            } else if (direction == RedstoneRenderState26_2.EAST) {
                addBox(out, x + 1F - capThickness - length,
                        y + 6F / 16F, z + 6F / 16F,
                        length, size, size, color);
            } else if (direction == RedstoneRenderState26_2.DOWN) {
                addBox(out, x + 6F / 16F, y + capThickness,
                        z + 6F / 16F, size, length, size, color);
            } else {
                addBox(out, x + 6F / 16F,
                        y + 1F - capThickness - length,
                        z + 6F / 16F, size, length, size, color);
            }
        }

        private static void addAxisRodInFrontGap(
                FloatCollector out, float x, float y, float z,
                int direction, float gap, int color) {
            float size = 4F / 16F;
            if (direction == RedstoneRenderState26_2.NORTH) {
                addBox(out, x + 6F / 16F, y + 6F / 16F, z,
                        size, size, gap, color);
            } else if (direction == RedstoneRenderState26_2.SOUTH) {
                addBox(out, x + 6F / 16F, y + 6F / 16F,
                        z + 1F - gap, size, size, gap, color);
            } else if (direction == RedstoneRenderState26_2.WEST) {
                addBox(out, x, y + 6F / 16F, z + 6F / 16F,
                        gap, size, size, color);
            } else if (direction == RedstoneRenderState26_2.EAST) {
                addBox(out, x + 1F - gap, y + 6F / 16F,
                        z + 6F / 16F, gap, size, size, color);
            } else if (direction == RedstoneRenderState26_2.DOWN) {
                addBox(out, x + 6F / 16F, y, z + 6F / 16F,
                        size, gap, size, color);
            } else {
                addBox(out, x + 6F / 16F, y + 1F - gap,
                        z + 6F / 16F, size, gap, size, color);
            }
        }

        private static void addAxisRod(
                FloatCollector out, float x, float y, float z, int direction,
                float start, float length, int color) {
            float size = 4F / 16F;
            if (direction == RedstoneRenderState26_2.DOWN) {
                addBox(out, x + 6F / 16F, y + 1F - start - length,
                        z + 6F / 16F, size, length, size, color);
            } else if (direction == RedstoneRenderState26_2.UP) {
                addBox(out, x + 6F / 16F, y + start,
                        z + 6F / 16F, size, length, size, color);
            } else if (direction == RedstoneRenderState26_2.NORTH) {
                addBox(out, x + 6F / 16F, y + 6F / 16F,
                        z + 1F - start - length,
                        size, size, length, color);
            } else if (direction == RedstoneRenderState26_2.SOUTH) {
                addBox(out, x + 6F / 16F, y + 6F / 16F, z + start,
                        size, size, length, color);
            } else if (direction == RedstoneRenderState26_2.WEST) {
                addBox(out, x + 1F - start - length,
                        y + 6F / 16F, z + 6F / 16F,
                        length, size, size, color);
            } else {
                addBox(out, x + start, y + 6F / 16F,
                        z + 6F / 16F, length, size, size, color);
            }
        }

        private static void addAxisCap(
                FloatCollector out, float x, float y, float z,
                int direction, float thickness, int color) {
            if (direction == RedstoneRenderState26_2.DOWN) {
                addBox(out, x, y, z, 1F, thickness, 1F, color);
            } else if (direction == RedstoneRenderState26_2.UP) {
                addBox(out, x, y + 1F - thickness, z,
                        1F, thickness, 1F, color);
            } else if (direction == RedstoneRenderState26_2.NORTH) {
                addBox(out, x, y, z,
                        1F, 1F, thickness, color);
            } else if (direction == RedstoneRenderState26_2.SOUTH) {
                addBox(out, x, y, z + 1F - thickness,
                        1F, 1F, thickness, color);
            } else if (direction == RedstoneRenderState26_2.WEST) {
                addBox(out, x, y, z,
                        thickness, 1F, 1F, color);
            } else {
                addBox(out, x + 1F - thickness, y, z,
                        thickness, 1F, 1F, color);
            }
        }

        private static void addRail(
                FloatCollector out, float x, float y, float z, int stateId) {
            int shape = RedstoneRenderState26_2.railShape(stateId);
            boolean powered = RedstoneRenderState26_2.powered(stateId);
            String path = RedstoneRenderState26_2.path(stateId);
            int metal = 0xFF77746C;
            int tie = 0xFF806A4D;
            int accent = RedstoneRenderState26_2.isPoweredRail(path)
                    ? (powered ? 0xFFD5503D : 0xFF75413A) : metal;
            float railY = y + 1F / 32F;
            boolean northSouth = shape == 0 || shape == 4 || shape == 5;
            boolean eastWest = shape == 1 || shape == 2 || shape == 3;
            if (northSouth || eastWest) {
                addStraightRail(out, x, railY, z, northSouth,
                        shape, metal, accent, tie);
            } else {
                addCurvedRail(out, x, railY, z, shape, metal, tie);
            }
        }

        private static void addStraightRail(
                FloatCollector out, float x, float y, float z,
                boolean northSouth, int shape,
                int metal, int accent, int tie) {
            float rail = 1F / 16F;
            float height = 1F / 32F;
            for (int segment = 0; segment < 4; segment++) {
                float rise = 0F;
                if (shape >= 2 && shape <= 5) {
                    boolean reverse = shape == 3 || shape == 4;
                    rise = (reverse ? 3 - segment : segment) * 3F / 16F;
                }
                if (northSouth) {
                    float segmentZ = z + segment * 0.25F;
                    addBox(out, x + 3F / 16F, y + rise, segmentZ,
                            rail, height, 0.25F, metal);
                    addBox(out, x + 12F / 16F, y + rise, segmentZ,
                            rail, height, 0.25F, accent);
                    addBox(out, x + 1F / 16F, y + rise - height,
                            segmentZ + 2F / 16F,
                            14F / 16F, height, 2F / 16F, tie);
                } else {
                    float segmentX = x + segment * 0.25F;
                    addBox(out, segmentX, y + rise, z + 3F / 16F,
                            0.25F, height, rail, metal);
                    addBox(out, segmentX, y + rise, z + 12F / 16F,
                            0.25F, height, rail, accent);
                    addBox(out, segmentX + 2F / 16F,
                            y + rise - height, z + 1F / 16F,
                            2F / 16F, height, 14F / 16F, tie);
                }
            }
        }

        private static void addCurvedRail(
                FloatCollector out, float x, float y, float z,
                int shape, int metal, int tie) {
            float rail = 1F / 16F;
            float height = 1F / 32F;
            float[] center = railCurveCenter(shape);
            float start = railCurveStart(shape);
            float sweep = railCurveSweep(shape);
            for (float radius : new float[]{0.25F, 0.75F}) {
                for (int step = 0; step < 16; step++) {
                    float angle = start + sweep * (step + 0.5F) / 16F;
                    float curveX = center[0]
                            + (float) Math.cos(angle) * radius;
                    float curveZ = center[1]
                            + (float) Math.sin(angle) * radius;
                    addBox(out,
                            x + clamp(curveX - rail / 2F, 0F, 1F - rail),
                            y,
                            z + clamp(curveZ - rail / 2F, 0F, 1F - rail),
                            rail, height, rail, metal);
                }
            }
            for (int step = 1; step < 6; step++) {
                float angle = start + sweep * step / 6F;
                float curveX = center[0]
                        + (float) Math.cos(angle) * 0.5F;
                float curveZ = center[1]
                        + (float) Math.sin(angle) * 0.5F;
                addBox(out,
                        x + clamp(curveX - 2F / 16F, 0F, 12F / 16F),
                        y - height,
                        z + clamp(curveZ - 2F / 16F, 0F, 12F / 16F),
                        4F / 16F, height, 4F / 16F, tie);
            }
        }

        private static float[] railCurveCenter(int shape) {
            return switch (shape) {
                case 6 -> new float[]{1F, 1F};
                case 7 -> new float[]{0F, 1F};
                case 8 -> new float[]{0F, 0F};
                default -> new float[]{1F, 0F};
            };
        }

        private static float railCurveStart(int shape) {
            return shape == 6 || shape == 9 ? (float) Math.PI : 0F;
        }

        private static float railCurveSweep(int shape) {
            return switch (shape) {
                case 6, 8 -> (float) Math.PI / 2F;
                default -> -(float) Math.PI / 2F;
            };
        }

        private static void addHopper(
                FloatCollector out, float x, float y, float z, int color) {
            int dark = shadeColor(color, 0.76F);
            addBox(out, x, y + 10F / 16F, z,
                    1F, 6F / 16F, 2F / 16F, color);
            addBox(out, x, y + 10F / 16F, z + 14F / 16F,
                    1F, 6F / 16F, 2F / 16F, color);
            addBox(out, x, y + 10F / 16F, z + 2F / 16F,
                    2F / 16F, 6F / 16F, 12F / 16F, color);
            addBox(out, x + 14F / 16F, y + 10F / 16F,
                    z + 2F / 16F,
                    2F / 16F, 6F / 16F, 12F / 16F, color);
            addBox(out, x + 3F / 16F, y + 5F / 16F,
                    z + 3F / 16F,
                    10F / 16F, 5F / 16F, 10F / 16F, dark);
            addBox(out, x + 6F / 16F, y,
                    z + 6F / 16F,
                    4F / 16F, 5F / 16F, 4F / 16F, dark);
        }

        private static void addLightningRod(
                FloatCollector out, float x, float y, float z, int stateId) {
            int direction = RedstoneRenderState26_2.facing6(stateId);
            int color = RedstoneRenderState26_2.powered(stateId)
                    ? 0xFFD58B67 : 0xFFAD6B51;
            addAxisRod(out, x, y, z, direction,
                    2F / 16F, 12F / 16F, color);
            addAxisKnob(out, x, y, z, direction,
                    shadeColor(color, 1.08F));
        }

        private static void addAxisKnob(
                FloatCollector out, float x, float y, float z,
                int direction, int color) {
            float size = 6F / 16F;
            float center = 5F / 16F;
            float edge = 10F / 16F;
            if (direction == RedstoneRenderState26_2.DOWN) {
                addBox(out, x + center, y, z + center,
                        size, 3F / 16F, size, color);
            } else if (direction == RedstoneRenderState26_2.UP) {
                addBox(out, x + center, y + 13F / 16F, z + center,
                        size, 3F / 16F, size, color);
            } else if (direction == RedstoneRenderState26_2.NORTH) {
                addBox(out, x + center, y + center, z + edge,
                        size, size, 3F / 16F, color);
            } else if (direction == RedstoneRenderState26_2.SOUTH) {
                addBox(out, x + center, y + center, z,
                        size, size, 3F / 16F, color);
            } else if (direction == RedstoneRenderState26_2.WEST) {
                addBox(out, x + edge, y + center, z + center,
                        3F / 16F, size, size, color);
            } else {
                addBox(out, x, y + center, z + center,
                        3F / 16F, size, size, color);
            }
        }

        private static void addSculkSensor(
                FloatCollector out, float x, float y, float z, int stateId) {
            int phase = RedstoneRenderState26_2.sculkPhase(stateId);
            int base = phase == 1 ? 0xFF43898A : 0xFF315E61;
            int tendril = phase == 1 ? 0xFF76BEB4 : 0xFF496F72;
            addBox(out, x, y, z, 1F, 8F / 16F, 1F, base);
            float[][] corners = {
                    {2F, 2F}, {12F, 2F}, {2F, 12F}, {12F, 12F}
            };
            for (float[] corner : corners) {
                addBox(out, x + corner[0] / 16F, y + 8F / 16F,
                        z + corner[1] / 16F,
                        2F / 16F, 7F / 16F, 2F / 16F, tendril);
                addBox(out, x + (corner[0] - 1F) / 16F,
                        y + 14F / 16F,
                        z + (corner[1] - 1F) / 16F,
                        4F / 16F, 2F / 16F, 4F / 16F, tendril);
            }
        }

        private static void addStatefulCube(
                FloatCollector out, float x, float y, float z,
                int stateId, int shape, int color) {
            boolean active = shape == BlockRenderShape26_2.OBSERVER
                    ? RedstoneRenderState26_2.powered(stateId)
                    : RedstoneRenderState26_2.lit(stateId);
            int body = color;
            if (shape == BlockRenderShape26_2.REDSTONE_LAMP) {
                body = active ? 0xFFC58A4C : 0xFF71584A;
            } else if (shape == BlockRenderShape26_2.COPPER_BULB) {
                body = active ? 0xFFD09A59 : 0xFF7D6C59;
            }
            addBox(out, x, y, z, 1F, 1F, 1F, body);
            int indicator = active ? 0xFFE65B43 : 0xFF553D39;
            if (shape == BlockRenderShape26_2.OBSERVER) {
                addAxisCap(out, x, y, z,
                        RedstoneRenderState26_2.facing6(stateId),
                        1F / 32F, indicator);
            } else {
                addBox(out, x + 5F / 16F, y + 1F - 1F / 32F,
                        z + 5F / 16F,
                        6F / 16F, 1F / 32F, 6F / 16F,
                        active ? 0xFFFFC071 : 0xFF665344);
            }
        }

        private static float[] horizontalDirection(int facing) {
            return switch (facing) {
                case RedstoneRenderState26_2.SOUTH -> new float[]{0F, -1F};
                case RedstoneRenderState26_2.WEST -> new float[]{1F, 0F};
                case RedstoneRenderState26_2.EAST -> new float[]{-1F, 0F};
                default -> new float[]{0F, 1F};
            };
        }

        private static float facingYaw(int facing) {
            return switch (facing) {
                case RedstoneRenderState26_2.SOUTH -> 180F;
                case RedstoneRenderState26_2.WEST -> -90F;
                case RedstoneRenderState26_2.EAST -> 90F;
                default -> 0F;
            };
        }

        private static float southFacingYaw(int facing) {
            return switch (facing) {
                case RedstoneRenderState26_2.NORTH -> 180F;
                case RedstoneRenderState26_2.WEST -> 90F;
                case RedstoneRenderState26_2.EAST -> -90F;
                default -> 0F;
            };
        }

        private static float clamp(float value, float minimum, float maximum) {
            return Math.max(minimum, Math.min(maximum, value));
        }

        private static void addShelf(
                FloatCollector out, float x, float y, float z,
                int shape, int color) {
            float body = 3F / 16F;
            float lip = 2F / 16F;
            float lipHeight = 4F / 16F;
            if (shape == BlockRenderShape26_2.SHELF_NORTH) {
                addBox(out, x, y, z + 1F - body,
                        1F, 1F, body, color);
                addBox(out, x, y, z + 1F - body - lip,
                        1F, lipHeight, lip, color);
                addBox(out, x, y + 1F - lipHeight,
                        z + 1F - body - lip,
                        1F, lipHeight, lip, color);
            } else if (shape == BlockRenderShape26_2.SHELF_SOUTH) {
                addBox(out, x, y, z, 1F, 1F, body, color);
                addBox(out, x, y, z + body,
                        1F, lipHeight, lip, color);
                addBox(out, x, y + 1F - lipHeight, z + body,
                        1F, lipHeight, lip, color);
            } else if (shape == BlockRenderShape26_2.SHELF_WEST) {
                addBox(out, x + 1F - body, y, z,
                        body, 1F, 1F, color);
                addBox(out, x + 1F - body - lip, y, z,
                        lip, lipHeight, 1F, color);
                addBox(out, x + 1F - body - lip,
                        y + 1F - lipHeight, z,
                        lip, lipHeight, 1F, color);
            } else {
                addBox(out, x, y, z, body, 1F, 1F, color);
                addBox(out, x + body, y, z,
                        lip, lipHeight, 1F, color);
                addBox(out, x + body, y + 1F - lipHeight, z,
                        lip, lipHeight, 1F, color);
            }
        }

        private static void addCampfire(
                FloatCollector out, float x, float y, float z,
                int stateId, String identifier, int woodColor) {
            int logColor = muted(woodColor, 0.72F);
            // Vanilla 26.2 campfire model: five log elements.
            addBox(out, x + 1F / 16F, y, z,
                    4F / 16F, 4F / 16F, 1F, logColor);
            addBox(out, x, y + 3F / 16F, z + 11F / 16F,
                    1F, 4F / 16F, 4F / 16F, logColor);
            addBox(out, x + 11F / 16F, y, z,
                    4F / 16F, 4F / 16F, 1F, logColor);
            addBox(out, x, y + 3F / 16F, z + 1F / 16F,
                    1F, 4F / 16F, 4F / 16F, logColor);
            addBox(out, x + 5F / 16F, y, z,
                    6F / 16F, 1F / 16F, 1F, logColor);
            int base = stateId >= 20909 && stateId <= 20940
                    ? 20909 : 20877;
            boolean lit = Math.floorMod(stateId - base, 8) < 4;
            if (lit) {
                int lowerFire = identifier.contains("soul_campfire")
                        ? 0xFF4DA5A2 : 0xFFC64E32;
                int upperFire = identifier.contains("soul_campfire")
                        ? 0xFF77C9C3 : 0xFFE59542;
                addCrossedFirePlanes(out, x + .5F, y + 1F / 16F,
                        z + .5F, 8F / 16F, lowerFire);
                addCrossedFirePlanes(out, x + .5F, y + 9F / 16F,
                        z + .5F, 8F / 16F, upperFire);
            }
        }

        private static int muted(int color, float amount) {
            int red = Math.round(((color >> 16) & 0xff) * amount);
            int green = Math.round(((color >> 8) & 0xff) * amount);
            int blue = Math.round((color & 0xff) * amount);
            return 0xff000000 | red << 16 | green << 8 | blue;
        }

        private static void addCrossedFirePlanes(
                FloatCollector out, float centerX, float bottomY,
                float centerZ, float height, int color) {
            addVerticalColorPlane(
                    out, centerX, bottomY, centerZ,
                    7.2F / 16F, height, 45F, color);
            addVerticalColorPlane(
                    out, centerX, bottomY, centerZ,
                    7.2F / 16F, height, 135F, color);
        }

        private static void addVerticalColorPlane(
                FloatCollector out, float centerX, float bottomY,
                float centerZ, float halfWidth, float height,
                float angleDegrees, int color) {
            float angle = (float) Math.toRadians(angleDegrees);
            float dx = (float) Math.cos(angle) * halfWidth;
            float dz = (float) Math.sin(angle) * halfWidth;
            float red = ((color >>> 16) & 0xff) / 255F;
            float green = ((color >>> 8) & 0xff) / 255F;
            float blue = (color & 0xff) / 255F;
            float leftX = centerX - dx;
            float leftZ = centerZ - dz;
            float rightX = centerX + dx;
            float rightZ = centerZ + dz;
            out.add(leftX, bottomY, leftZ, red, green, blue);
            out.add(rightX, bottomY, rightZ, red, green, blue);
            out.add(rightX, bottomY + height, rightZ, red, green, blue);
            out.add(leftX, bottomY, leftZ, red, green, blue);
            out.add(rightX, bottomY + height, rightZ, red, green, blue);
            out.add(leftX, bottomY + height, leftZ, red, green, blue);
        }

        private static void addSign(
                FloatCollector out, float x, float y, float z,
                int shape, int color) {
            int postColor = shadeColor(color, 0.78F);
            if (BlockRenderShape26_2.isStandingSign(shape)) {
                float yaw = BlockRenderShape26_2.signRotation(shape) * 22.5F;
                addOrientedBox(out, x + 0.5F, y + 7F / 16F, z + 0.5F,
                        0F, 0F,
                        14F / 16F, 8F / 16F, 2F / 16F,
                        yaw, color);
                addOrientedBox(out, x + 0.5F, y, z + 0.5F,
                        0F, 0F,
                        2F / 16F, 7F / 16F, 2F / 16F,
                        yaw, postColor);
                return;
            }
            if (BlockRenderShape26_2.isRotatingHangingSign(shape)) {
                float yaw = BlockRenderShape26_2.signRotation(shape) * 22.5F;
                addOrientedBox(out, x + 0.5F, y + 3F / 16F, z + 0.5F,
                        0F, 0F,
                        14F / 16F, 8F / 16F, 2F / 16F,
                        yaw, color);
                addOrientedBox(out, x + 0.5F, y + 11F / 16F, z + 0.5F,
                        -5F / 16F, 0F,
                        1F / 16F, 5F / 16F, 1F / 16F,
                        yaw, postColor);
                addOrientedBox(out, x + 0.5F, y + 11F / 16F, z + 0.5F,
                        5F / 16F, 0F,
                        1F / 16F, 5F / 16F, 1F / 16F,
                        yaw, postColor);
                return;
            }
            boolean hanging = shape >=
                    BlockRenderShape26_2.WALL_HANGING_SIGN_NORTH;
            float boardY = hanging ? y + 3F / 16F : y + 4F / 16F;
            float boardHeight = 8F / 16F;
            float thickness = 2F / 16F;
            if (shape == BlockRenderShape26_2.WALL_SIGN_NORTH
                    || shape == BlockRenderShape26_2
                            .WALL_HANGING_SIGN_NORTH) {
                addBox(out, x, boardY, z + 1F - thickness,
                        1F, boardHeight, thickness, color);
            } else if (shape == BlockRenderShape26_2.WALL_SIGN_SOUTH
                    || shape == BlockRenderShape26_2
                            .WALL_HANGING_SIGN_SOUTH) {
                addBox(out, x, boardY, z,
                        1F, boardHeight, thickness, color);
            } else if (shape == BlockRenderShape26_2.WALL_SIGN_WEST
                    || shape == BlockRenderShape26_2
                            .WALL_HANGING_SIGN_WEST) {
                addBox(out, x + 1F - thickness, boardY, z,
                        thickness, boardHeight, 1F, color);
            } else {
                addBox(out, x, boardY, z,
                        thickness, boardHeight, 1F, color);
            }
            if (hanging) {
                addBox(out, x + 3F / 16F, y + 11F / 16F,
                        z + 7.5F / 16F,
                        1F / 16F, 5F / 16F, 1F / 16F, postColor);
                addBox(out, x + 12F / 16F, y + 11F / 16F,
                        z + 7.5F / 16F,
                        1F / 16F, 5F / 16F, 1F / 16F, postColor);
            }
        }

        private static void addBanner(
                FloatCollector out, float x, float y, float z,
                int shape, int color) {
            int wood = 0xFF765E45;
            float clothWidth = 10F / 16F;
            float clothHeight = 14F / 16F;
            float clothDepth = 1F / 32F;
            if (BlockRenderShape26_2.isStandingBanner(shape)) {
                float yaw = BlockRenderShape26_2.bannerRotation(shape)
                        * 22.5F;
                addOrientedBox(out, x + .5F, y, z + .5F,
                        0F, 0F,
                        1F / 16F, 24F / 16F, 1F / 16F,
                        yaw, wood);
                addOrientedBox(out, x + .5F, y + 23F / 16F, z + .5F,
                        0F, 0F,
                        12F / 16F, 1F / 16F, 1F / 16F,
                        yaw, wood);
                addOrientedBox(out, x + .5F, y + 9F / 16F, z + .5F,
                        0F, 0F,
                        clothWidth, clothHeight, clothDepth,
                        yaw, color);
                return;
            }
            float barY = y + 15F / 16F;
            float clothY = y + 1F / 16F;
            if (shape == BlockRenderShape26_2.WALL_BANNER_NORTH) {
                addBox(out, x + 2F / 16F, barY, z + 14F / 16F,
                        12F / 16F, 1F / 16F, 1F / 16F, wood);
                addBox(out, x + 3F / 16F, clothY, z + 14F / 16F,
                        clothWidth, clothHeight, clothDepth, color);
            } else if (shape == BlockRenderShape26_2.WALL_BANNER_SOUTH) {
                addBox(out, x + 2F / 16F, barY, z + 1F / 16F,
                        12F / 16F, 1F / 16F, 1F / 16F, wood);
                addBox(out, x + 3F / 16F, clothY,
                        z + 2F / 16F - clothDepth,
                        clothWidth, clothHeight, clothDepth, color);
            } else if (shape == BlockRenderShape26_2.WALL_BANNER_WEST) {
                addBox(out, x + 14F / 16F, barY, z + 2F / 16F,
                        1F / 16F, 1F / 16F, 12F / 16F, wood);
                addBox(out, x + 14F / 16F, clothY, z + 3F / 16F,
                        clothDepth, clothHeight, clothWidth, color);
            } else {
                addBox(out, x + 1F / 16F, barY, z + 2F / 16F,
                        1F / 16F, 1F / 16F, 12F / 16F, wood);
                addBox(out, x + 2F / 16F - clothDepth,
                        clothY, z + 3F / 16F,
                        clothDepth, clothHeight, clothWidth, color);
            }
        }

        private static void addBed(
                FloatCollector out, float x, float y, float z,
                int shape, int color) {
            // Build the complete two-block model from the head state. This
            // prevents the second half disappearing when its map color/model
            // data is absent at a chunk edge, and avoids drawing both halves
            // twice when both states are present.
            if (!BlockRenderShape26_2.isBedHead(shape)) return;
            addBedHalf(out, x, y, z, shape, color);
            if (shape == BlockRenderShape26_2.BED_NORTH_HEAD) {
                addBedHalf(out, x, y, z + 1F,
                        BlockRenderShape26_2.BED_NORTH_FOOT, color);
            } else if (shape == BlockRenderShape26_2.BED_SOUTH_HEAD) {
                addBedHalf(out, x, y, z - 1F,
                        BlockRenderShape26_2.BED_SOUTH_FOOT, color);
            } else if (shape == BlockRenderShape26_2.BED_WEST_HEAD) {
                addBedHalf(out, x + 1F, y, z,
                        BlockRenderShape26_2.BED_WEST_FOOT, color);
            } else {
                addBedHalf(out, x - 1F, y, z,
                        BlockRenderShape26_2.BED_EAST_FOOT, color);
            }
        }

        private static void addBedHalf(
                FloatCollector out, float x, float y, float z,
                int shape, int color) {
            int wood = 0xFF765E45;
            int blanket = color;
            addBox(out, x + 1F / 16F, y + 3F / 16F,
                    z + 1F / 16F,
                    14F / 16F, 2F / 16F, 14F / 16F, wood);
            addBox(out, x, y + 5F / 16F, z,
                    1F, 4F / 16F, 1F, blanket);
            addBedLegs(out, x, y, z, shape, wood);
            if (!BlockRenderShape26_2.isBedHead(shape)) return;
            int pillow = 0xFFD7D5CB;
            float inset = 2F / 16F;
            float pillowLength = 5F / 16F;
            if (shape == BlockRenderShape26_2.BED_NORTH_HEAD) {
                addBox(out, x + inset, y + 9F / 16F, z + inset,
                        1F - inset * 2F, 2F / 16F, pillowLength, pillow);
            } else if (shape == BlockRenderShape26_2.BED_SOUTH_HEAD) {
                addBox(out, x + inset, y + 9F / 16F,
                        z + 1F - inset - pillowLength,
                        1F - inset * 2F, 2F / 16F, pillowLength, pillow);
            } else if (shape == BlockRenderShape26_2.BED_WEST_HEAD) {
                addBox(out, x + inset, y + 9F / 16F, z + inset,
                        pillowLength, 2F / 16F,
                        1F - inset * 2F, pillow);
            } else {
                addBox(out, x + 1F - inset - pillowLength,
                        y + 9F / 16F, z + inset,
                        pillowLength, 2F / 16F,
                        1F - inset * 2F, pillow);
            }
        }

        private static void addBedLegs(
                FloatCollector out, float x, float y, float z,
                int shape, int color) {
            boolean head = BlockRenderShape26_2.isBedHead(shape);
            boolean north = shape == BlockRenderShape26_2.BED_NORTH_HEAD
                    || shape == BlockRenderShape26_2.BED_NORTH_FOOT;
            boolean south = shape == BlockRenderShape26_2.BED_SOUTH_HEAD
                    || shape == BlockRenderShape26_2.BED_SOUTH_FOOT;
            boolean west = shape == BlockRenderShape26_2.BED_WEST_HEAD
                    || shape == BlockRenderShape26_2.BED_WEST_FOOT;
            float low = 1F / 16F;
            float high = 13F / 16F;
            if (north || south) {
                boolean outerNorth = north == head;
                float legZ = outerNorth ? low : high;
                addBox(out, x + low, y, z + legZ,
                        2F / 16F, 3F / 16F, 2F / 16F, color);
                addBox(out, x + high, y, z + legZ,
                        2F / 16F, 3F / 16F, 2F / 16F, color);
                return;
            }
            boolean outerWest = west == head;
            float legX = outerWest ? low : high;
            addBox(out, x + legX, y, z + low,
                    2F / 16F, 3F / 16F, 2F / 16F, color);
            addBox(out, x + legX, y, z + high,
                    2F / 16F, 3F / 16F, 2F / 16F, color);
        }

        private float chestOpenness(
                MiniMapSnapshot snapshot, int x, int y, int z) {
            long key = MiniMapSnapshot.blockKey(x, y, z);
            boolean targetOpen = snapshot.isChestOpen(x, y, z);
            LidAnimation animation = lidAnimations.get(key);
            if (animation == null) {
                animation = new LidAnimation(
                        meshAnimationTimeMillis, 0F,
                        targetOpen ? 1F : 0F);
                lidAnimations.put(key, animation);
            } else if (animation.targetOpen != targetOpen) {
                animation = new LidAnimation(
                        meshAnimationTimeMillis,
                        animation.value(meshAnimationTimeMillis),
                        targetOpen ? 1F : 0F);
                lidAnimations.put(key, animation);
            }
            if (animation.isActive(meshAnimationTimeMillis)) {
                chestAnimationActive = true;
            }
            return animation.value(meshAnimationTimeMillis);
        }

        private float chestOpennessForState(
                MiniMapSnapshot snapshot, int x, int y, int z,
                int stateId, int shape) {
            float current = chestOpenness(snapshot, x, y, z);
            int[] partner = chestPartnerOffset(
                    shape, BlockRenderShape26_2.chestPart(stateId));
            if (partner[0] == 0 && partner[1] == 0) return current;
            return Math.max(current, chestOpenness(snapshot,
                    x + partner[0], y, z + partner[1]));
        }

        private static void addChest(
                FloatCollector out, float x, float y, float z,
                int stateId, int shape, int color, float openness) {
            int dark = shadeColor(color, 0.72F);
            int part = BlockRenderShape26_2.chestPart(stateId);
            int[] partner = chestPartnerOffset(shape, part);
            float minimumX = partner[0] < 0 ? 0F : 1F / 16F;
            float maximumX = partner[0] > 0 ? 1F : 15F / 16F;
            float minimumZ = partner[1] < 0 ? 0F : 1F / 16F;
            float maximumZ = partner[1] > 0 ? 1F : 15F / 16F;
            addBox(out, x + minimumX, y, z + minimumZ,
                    maximumX - minimumX, 10F / 16F,
                    maximumZ - minimumZ, color);

            // The left half owns the shared lid/latch. Rendering one 30px
            // model removes the false seam caused by two independent chests.
            if (part == 2) return;
            float centerX = x + 0.5F + partner[0] * 0.5F;
            float centerZ = z + 0.5F + partner[1] * 0.5F;
            float lidWidth = part == 0 ? 14F / 16F : 30F / 16F;
            addHingedChestLid(out, centerX, y, centerZ,
                    lidWidth, shape, color, openness);
            float latchX = centerX - 1F / 16F;
            float latchZ = centerZ - 1F / 16F;
            if (shape == BlockRenderShape26_2.CHEST_NORTH) {
                latchZ = z;
            } else if (shape == BlockRenderShape26_2.CHEST_SOUTH) {
                latchZ = z + 14F / 16F;
            } else if (shape == BlockRenderShape26_2.CHEST_WEST) {
                latchX = x;
            } else {
                latchX = x + 14F / 16F;
            }
            addBox(out, latchX, y + 7F / 16F, latchZ,
                    2F / 16F, 4F / 16F, 2F / 16F, dark);
        }

        private static void addHingedChestLid(
                FloatCollector out, float centerX, float y, float centerZ,
                float width, int shape, int color, float openness) {
            float yaw = switch (shape) {
                case BlockRenderShape26_2.CHEST_SOUTH -> 180F;
                case BlockRenderShape26_2.CHEST_WEST -> -90F;
                case BlockRenderShape26_2.CHEST_EAST -> 90F;
                default -> 0F;
            };
            float yawRadians = (float) Math.toRadians(yaw);
            float pitchRadians = (float) Math.toRadians(
                    Math.max(0F, Math.min(1F, openness)) * 70F);
            float yawCosine = (float) Math.cos(yawRadians);
            float yawSine = (float) Math.sin(yawRadians);
            float pitchCosine = (float) Math.cos(pitchRadians);
            float pitchSine = (float) Math.sin(pitchRadians);
            float back = 7F / 16F;
            float pivotX = centerX - back * yawSine;
            float pivotY = y + 15F / 16F;
            float pivotZ = centerZ + back * yawCosine;
            float height = 5F / 16F;
            float depth = 14F / 16F;
            int[] order = {0, 1, 2, 0, 2, 3};
            for (Face face : Face.values()) {
                float shade = switch (face) {
                    case TOP -> 1.08F;
                    case BOTTOM -> 0.64F;
                    case NORTH -> 0.86F;
                    case SOUTH -> 0.93F;
                    case WEST -> 0.76F;
                    case EAST -> 0.82F;
                };
                float red = Math.min(1F,
                        ((color >>> 16) & 0xFF) / 255F * shade);
                float green = Math.min(1F,
                        ((color >>> 8) & 0xFF) / 255F * shade);
                float blue = Math.min(1F,
                        (color & 0xFF) / 255F * shade);
                for (int index : order) {
                    float[] corner = face.corners[index];
                    float localX = (corner[0] - 0.5F) * width;
                    float localY = -height + corner[1] * height;
                    float localZ = -depth + corner[2] * depth;
                    float pitchedY =
                            localY * pitchCosine - localZ * pitchSine;
                    float pitchedZ =
                            localY * pitchSine + localZ * pitchCosine;
                    out.add(
                            pivotX + localX * yawCosine
                                    - pitchedZ * yawSine,
                            pivotY + pitchedY,
                            pivotZ + localX * yawSine
                                    + pitchedZ * yawCosine,
                            red, green, blue);
                }
            }
        }

        private static int[] chestPartnerOffset(int shape, int part) {
            if (part == 0) return new int[]{0, 0};
            int x;
            int z;
            if (shape == BlockRenderShape26_2.CHEST_NORTH) {
                x = part == 1 ? 1 : -1;
                z = 0;
            } else if (shape == BlockRenderShape26_2.CHEST_SOUTH) {
                x = part == 1 ? -1 : 1;
                z = 0;
            } else if (shape == BlockRenderShape26_2.CHEST_WEST) {
                x = 0;
                z = part == 1 ? -1 : 1;
            } else {
                x = 0;
                z = part == 1 ? 1 : -1;
            }
            return new int[]{x, z};
        }

        private static int shadeColor(int color, float amount) {
            int red = Math.max(0, Math.min(255,
                    Math.round(((color >>> 16) & 0xFF) * amount)));
            int green = Math.max(0, Math.min(255,
                    Math.round(((color >>> 8) & 0xFF) * amount)));
            int blue = Math.max(0, Math.min(255,
                    Math.round((color & 0xFF) * amount)));
            return 0xFF000000 | red << 16 | green << 8 | blue;
        }

        private static boolean fullCube(
                MiniMapSnapshot snapshot, int x, int y, int z) {
            return (snapshot.getBlockColor(x, y, z) >>> 24) != 0
                    && OfficialBlockModels26_2.occludesFullCube(
                    snapshot.getBlockState(x, y, z));
        }

        private void ensurePlayerMesh(
                MiniMapSnapshot snapshot, long nowMillis,
                boolean minecartAnimationActive,
                boolean entityAnimationActive) {
            boolean snapshotChanged = playerMeshSnapshot != snapshot;
            boolean animationActive =
                    minecartAnimationActive || entityAnimationActive;
            if (!snapshotChanged && !animationActive
                    && playerVertices != null) return;
            long minimumInterval = minecartAnimationActive
                    ? MINECART_MESH_INTERVAL_MS : ENTITY_MESH_INTERVAL_MS;
            long elapsed = nowMillis - lastPlayerMeshBuildMillis;
            if (playerVertices != null && elapsed >= 0L
                    && elapsed < minimumInterval) {
                scheduleRenderFrame(minimumInterval - elapsed);
                return;
            }
            playerMeshSnapshot = snapshot;
            lastPlayerMeshBuildMillis = nowMillis;
            FloatCollector vertices = new FloatCollector(
                    Math.max(864, snapshot.getPlayers().size() * 1_296
                            + snapshot.getEntities().size() * 1_584));
            for (MiniMapPlayer player : snapshot.getPlayers()) {
                double dx = player.getX() - snapshot.getSelfX();
                double dy = player.getY() - snapshot.getSelfY();
                double dz = player.getZ() - snapshot.getSelfZ();
                if (dx * dx + dy * dy + dz * dz > 28D * 28D) continue;
                float playerX = (float) (player.getX() - meshOriginX);
                float playerY = (float) (player.getY() - meshOriginY);
                float playerZ = (float) (player.getZ() - meshOriginZ);
                int playerStart = vertices.mark();
                if (!addOfficialModel(vertices,
                        OfficialEntityModels26_2.player(),
                        playerX, playerY, playerZ,
                        mobRenderYaw(player.getYaw()), 0xFF709B85,
                        MiniMapEntity.Kind.HUMANOID, "player",
                        player.getMovementSpeed(),
                        player.getLastMovementMillis(),
                        player.getId().hashCode(), nowMillis)) {
                    addPlayer(vertices,
                            playerX, playerY, playerZ, player.getYaw());
                }
                if (isHurtFlashActive(
                        player.getHurtAnimationStartedAtMillis(), nowMillis)) {
                    vertices.hurtTintFrom(playerStart);
                }
            }
            for (MiniMapEntity entity : snapshot.getEntities()) {
                double dx = entity.getX() - snapshot.getSelfX();
                double dy = entity.getY() - snapshot.getSelfY();
                double dz = entity.getZ() - snapshot.getSelfZ();
                if (dx * dx + dy * dy + dz * dz > 28D * 28D) continue;
                if (entity.getKind() == MiniMapEntity.Kind.ITEM) continue;
                float entityX = (float) (entity.getX() - meshOriginX);
                float entityY = (float) (entity.getY() - meshOriginY);
                float entityZ = (float) (entity.getZ() - meshOriginZ);
                float officialYaw = entity.getKind() == MiniMapEntity.Kind.MINECART
                        ? minecartRenderYaw(snapshot, entity)
                        : mobRenderYaw(entity.getYaw());
                int officialStart = vertices.mark();
                if (addOfficialModel(vertices,
                        OfficialEntityModels26_2.forEntity(
                                entity.getTypeIdentifier(), entity.getKind()),
                        entityX, entityY, entityZ, officialYaw,
                        officialEntityColor(entity), entity.getKind(),
                        entity.getTypeIdentifier(),
                        entity.getMovementSpeed(),
                        entity.getLastMovementMillis(),
                        entity.getEntityId(), nowMillis)) {
                    if (entity.getKind() == MiniMapEntity.Kind.MINECART) {
                        vertices.rollFrom(officialStart,
                                entityX, entityY + 3F / 8F, entityZ,
                                officialYaw,
                                minecartWobbleDegrees(entity, nowMillis));
                    }
                    if (isLivingRenderKind(entity.getKind())
                            && isHurtFlashActive(
                            entity.getHitAnimationStartedAtMillis(),
                            nowMillis)) {
                        vertices.hurtTintFrom(officialStart);
                    }
                    continue;
                }
                switch (entity.getKind()) {
                    case ARMOR_STAND -> addArmorStand(vertices,
                            entityX, entityY, entityZ, entity.getYaw());
                    case MINECART -> addMinecart(vertices,
                            entityX, entityY, entityZ,
                            minecartRenderYaw(snapshot, entity),
                            entity.getTypeIdentifier(),
                            minecartWobbleDegrees(entity, nowMillis));
                    case BOAT -> addBoat(vertices,
                            entityX, entityY, entityZ, entity.getYaw(),
                            entity.getTypeIdentifier());
                    case HUMANOID -> addHumanoidMob(vertices,
                            entityX, entityY, entityZ,
                            mobRenderYaw(entity.getYaw()),
                            entity.getTypeIdentifier());
                    case QUADRUPED -> addQuadruped(vertices,
                            entityX, entityY, entityZ,
                            mobRenderYaw(entity.getYaw()),
                            entity.getTypeIdentifier());
                    case FLYING -> addFlyingEntity(vertices,
                            entityX, entityY, entityZ,
                            mobRenderYaw(entity.getYaw()),
                            entity.getTypeIdentifier());
                    case AQUATIC -> addAquaticEntity(vertices,
                            entityX, entityY, entityZ,
                            mobRenderYaw(entity.getYaw()),
                            entity.getTypeIdentifier());
                    case PROJECTILE -> addProjectile(vertices,
                            entityX, entityY, entityZ, entity.getYaw(),
                            entity.getTypeIdentifier());
                    case DISPLAY -> addDisplayEntity(vertices,
                            entityX, entityY, entityZ, entity.getYaw(),
                            entity.getTypeIdentifier());
                    case GENERIC -> addGenericEntity(vertices,
                            entityX, entityY, entityZ, entity.getYaw(),
                            entity.getTypeIdentifier());
                    default -> { }
                }
                if (isLivingRenderKind(entity.getKind())
                        && isHurtFlashActive(
                        entity.getHitAnimationStartedAtMillis(), nowMillis)) {
                    vertices.hurtTintFrom(officialStart);
                }
            }
            playerVertices = vertices.toBuffer();
            playerVertexCount = vertices.vertexCount();
        }

        private static boolean hasActiveMinecartAnimation(
                MiniMapSnapshot snapshot, long nowMillis) {
            for (MiniMapEntity entity : snapshot.getEntities()) {
                if (entity.getKind() != MiniMapEntity.Kind.MINECART) continue;
                if (!insideEntityRenderDistance(
                        snapshot, entity.getX(), entity.getY(), entity.getZ())) {
                    continue;
                }
                long started = entity.getHitAnimationStartedAtMillis();
                if (started > 0L && nowMillis >= started
                        && nowMillis - started < 650L) return true;
            }
            return false;
        }

        private static boolean hasActiveEntityAnimation(
                MiniMapSnapshot snapshot, long nowMillis) {
            for (MiniMapPlayer player : snapshot.getPlayers()) {
                if (!insideEntityRenderDistance(
                        snapshot, player.getX(), player.getY(), player.getZ())) {
                    continue;
                }
                if (isHurtFlashActive(
                        player.getHurtAnimationStartedAtMillis(), nowMillis)) {
                    return true;
                }
                if (nowMillis - player.getLastMovementMillis() < 300L) {
                    return true;
                }
            }
            for (MiniMapEntity entity : snapshot.getEntities()) {
                if (!insideEntityRenderDistance(
                        snapshot, entity.getX(), entity.getY(), entity.getZ())) {
                    continue;
                }
                if (isLivingRenderKind(entity.getKind())
                        && isHurtFlashActive(
                        entity.getHitAnimationStartedAtMillis(), nowMillis)) {
                    return true;
                }
                if (entity.getKind() == MiniMapEntity.Kind.FLYING) return true;
                if (nowMillis - entity.getLastMovementMillis() < 300L) {
                    return true;
                }
                if (entity.getKind() == MiniMapEntity.Kind.QUADRUPED
                        && idleActionAmount(
                                nowMillis, entity.getEntityId()) > 0F) {
                    return true;
                }
            }
            return false;
        }

        private static boolean insideEntityRenderDistance(
                MiniMapSnapshot snapshot, double x, double y, double z) {
            double dx = x - snapshot.getSelfX();
            double dy = y - snapshot.getSelfY();
            double dz = z - snapshot.getSelfZ();
            return dx * dx + dy * dy + dz * dz <= 28D * 28D;
        }

        private static boolean isHurtFlashActive(
                long startedAtMillis, long nowMillis) {
            return startedAtMillis > 0L && nowMillis >= startedAtMillis
                    && nowMillis - startedAtMillis < HURT_FLASH_MILLIS;
        }

        private static boolean isLivingRenderKind(MiniMapEntity.Kind kind) {
            return kind == MiniMapEntity.Kind.ARMOR_STAND
                    || kind == MiniMapEntity.Kind.HUMANOID
                    || kind == MiniMapEntity.Kind.QUADRUPED
                    || kind == MiniMapEntity.Kind.FLYING
                    || kind == MiniMapEntity.Kind.AQUATIC
                    || kind == MiniMapEntity.Kind.GENERIC;
        }

        private static float minecartWobbleDegrees(
                MiniMapEntity entity, long nowMillis) {
            long started = entity.getHitAnimationStartedAtMillis();
            if (started <= 0L || nowMillis < started) return 0F;
            float elapsedTicks = (nowMillis - started) / 50F;
            float hurtTicks = Math.max(0F, 10F - elapsedTicks);
            float damage = Math.max(0F,
                    entity.getHitDamage() - elapsedTicks);
            if (hurtTicks <= 0F || damage <= 0F) return 0F;
            float degrees = (float) Math.sin(hurtTicks)
                    * hurtTicks * damage / 10F
                    * entity.getHitDirection();
            return clamp(degrees, -24F, 24F);
        }

        private static float mobRenderYaw(float protocolYaw) {
            // Minecraft yaw 0 faces +Z, while the low-poly model's modeled
            // front is local -Z. Rotate the model basis once so its head and
            // movement direction agree with the server coordinate system.
            return protocolYaw + 180F;
        }

        private static int officialEntityColor(MiniMapEntity entity) {
            String type = entity.getTypeIdentifier();
            return switch (entity.getKind()) {
                case ARMOR_STAND -> 0xFF9B7B54;
                case MINECART -> 0xFF777A79;
                case BOAT -> type.contains("bamboo")
                        ? 0xFFC9A95A : 0xFF8A6848;
                case HUMANOID -> mobColor(type, 0xFF737B7C);
                case QUADRUPED -> mobColor(type, 0xFF8D7761);
                case FLYING -> mobColor(type, 0xFF8C806B);
                case AQUATIC -> mobColor(type, 0xFF668B91);
                default -> mobColor(type, 0xFF777B78);
            };
        }

        private static boolean addOfficialModel(
                FloatCollector out, OfficialEntityModels26_2.Model model,
                float originX, float originY, float originZ,
                float yawDegrees, int color,
                MiniMapEntity.Kind kind, String typeIdentifier,
                float movementSpeed, long lastMovementMillis,
                int animationSeed, long nowMillis) {
            if (model == null || model.cubes().length == 0) return false;
            float radians = (float) Math.toRadians(yawDegrees);
            float cosine = (float) Math.cos(radians);
            float sine = (float) Math.sin(radians);
            ModelBounds bounds = modelBounds(model);
            float moving = nowMillis - lastMovementMillis < 300L
                    ? Math.max(0.15F, Math.min(1F,
                    movementSpeed * 5F)) : 0F;
            float phase = nowMillis / 145F + animationSeed * 0.731F;
            int[] triangleOrder = {0, 1, 2, 0, 2, 3};
            for (float[] cube : model.cubes()) {
                CubeAnimation animation = cubeAnimation(
                        cube, bounds, kind, typeIdentifier,
                        moving, phase, animationSeed, nowMillis);
                for (int faceIndex = 0;
                     faceIndex < OFFICIAL_CUBE_FACES.length; faceIndex++) {
                    float shade = OFFICIAL_FACE_SHADE[faceIndex];
                    float red = Math.min(1F,
                            ((color >>> 16) & 0xFF) / 255F * shade);
                    float green = Math.min(1F,
                            ((color >>> 8) & 0xFF) / 255F * shade);
                    float blue = Math.min(1F,
                            (color & 0xFF) / 255F * shade);
                    int[] face = OFFICIAL_CUBE_FACES[faceIndex];
                    for (int triangleIndex : triangleOrder) {
                        int corner = face[triangleIndex] * 3;
                        float localX = cube[corner];
                        float localY = cube[corner + 1];
                        float localZ = cube[corner + 2];
                        if (animation.angleRadians != 0F) {
                            float relativeX = localX - animation.pivotX;
                            float relativeY = localY - animation.pivotY;
                            float relativeZ = localZ - animation.pivotZ;
                            float animationCosine = (float) Math.cos(
                                    animation.angleRadians);
                            float animationSine = (float) Math.sin(
                                    animation.angleRadians);
                            if (animation.axis == 0) {
                                localY = animation.pivotY
                                        + relativeY * animationCosine
                                        - relativeZ * animationSine;
                                localZ = animation.pivotZ
                                        + relativeY * animationSine
                                        + relativeZ * animationCosine;
                            } else if (animation.axis == 1) {
                                localX = animation.pivotX
                                        + relativeX * animationCosine
                                        - relativeZ * animationSine;
                                localZ = animation.pivotZ
                                        + relativeX * animationSine
                                        + relativeZ * animationCosine;
                            } else {
                                localX = animation.pivotX
                                        + relativeX * animationCosine
                                        - relativeY * animationSine;
                                localY = animation.pivotY
                                        + relativeX * animationSine
                                        + relativeY * animationCosine;
                            }
                        }
                        out.add(
                                originX + localX * cosine - localZ * sine,
                                originY + localY,
                                originZ + localX * sine + localZ * cosine,
                                red, green, blue);
                    }
                }
            }
            return true;
        }

        private static ModelBounds modelBounds(
                OfficialEntityModels26_2.Model model) {
            float minX = Float.POSITIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY;
            float minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;
            float maxZ = Float.NEGATIVE_INFINITY;
            for (float[] cube : model.cubes()) {
                for (int index = 0; index < cube.length; index += 3) {
                    minX = Math.min(minX, cube[index]);
                    minY = Math.min(minY, cube[index + 1]);
                    minZ = Math.min(minZ, cube[index + 2]);
                    maxX = Math.max(maxX, cube[index]);
                    maxY = Math.max(maxY, cube[index + 1]);
                    maxZ = Math.max(maxZ, cube[index + 2]);
                }
            }
            return new ModelBounds(minX, minY, minZ, maxX, maxY, maxZ);
        }

        private static CubeAnimation cubeAnimation(
                float[] cube, ModelBounds model,
                MiniMapEntity.Kind kind, String typeIdentifier,
                float moving, float phase, int seed, long nowMillis) {
            float minX = Float.POSITIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY;
            float minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;
            float maxZ = Float.NEGATIVE_INFINITY;
            for (int index = 0; index < cube.length; index += 3) {
                minX = Math.min(minX, cube[index]);
                minY = Math.min(minY, cube[index + 1]);
                minZ = Math.min(minZ, cube[index + 2]);
                maxX = Math.max(maxX, cube[index]);
                maxY = Math.max(maxY, cube[index + 1]);
                maxZ = Math.max(maxZ, cube[index + 2]);
            }
            float centerX = (minX + maxX) * 0.5F;
            float centerY = (minY + maxY) * 0.5F;
            float centerZ = (minZ + maxZ) * 0.5F;
            float height = Math.max(0.01F, model.maxY - model.minY);
            float width = Math.max(0.01F, model.maxX - model.minX);
            float depth = Math.max(0.01F, model.maxZ - model.minZ);
            boolean lowerLimb = maxY < model.minY + height * 0.62F
                    && maxY - minY > height * 0.17F
                    && maxX - minX < width * 0.46F;
            if (moving > 0F && lowerLimb
                    && (kind == MiniMapEntity.Kind.HUMANOID
                    || kind == MiniMapEntity.Kind.QUADRUPED)) {
                boolean alternate = centerX < (model.minX + model.maxX) * .5F;
                if (kind == MiniMapEntity.Kind.QUADRUPED) {
                    alternate ^= centerZ
                            < (model.minZ + model.maxZ) * .5F;
                }
                float angle = (float) Math.sin(phase)
                        * moving * (float) Math.toRadians(31F)
                        * (alternate ? -1F : 1F);
                return new CubeAnimation(
                        0, angle, centerX, maxY, centerZ);
            }
            if (kind == MiniMapEntity.Kind.FLYING
                    && Math.abs(centerX - (model.minX + model.maxX) * .5F)
                    > width * .2F) {
                float side = centerX < (model.minX + model.maxX) * .5F
                        ? -1F : 1F;
                float angle = (float) Math.sin(phase * 1.35F)
                        * (float) Math.toRadians(28F) * side;
                return new CubeAnimation(2, angle,
                        (model.minX + model.maxX) * .5F,
                        centerY, centerZ);
            }
            if (kind == MiniMapEntity.Kind.AQUATIC
                    && centerZ > model.minZ + depth * .62F) {
                float angle = (float) Math.sin(phase)
                        * (float) Math.toRadians(22F);
                return new CubeAnimation(1, angle,
                        centerX, centerY, model.minZ + depth * .58F);
            }
            float idle = kind == MiniMapEntity.Kind.QUADRUPED
                    ? idleActionAmount(nowMillis, seed) : 0F;
            if (moving == 0F && idle > 0F
                    && centerZ < model.minZ + depth * .38F
                    && centerY > model.minY + height * .45F) {
                return new CubeAnimation(0,
                        -(float) Math.toRadians(48F) * idle,
                        centerX, minY, model.minZ + depth * .42F);
            }
            return CubeAnimation.NONE;
        }

        private static float idleActionAmount(long nowMillis, int seed) {
            float cycle = Math.floorMod(
                    nowMillis / 50L + seed * 17L, 360L) / 20F;
            if (cycle >= 3.2F) return 0F;
            return Math.min(1F, Math.min(cycle / .55F,
                    (3.2F - cycle) / .55F));
        }

        private record ModelBounds(
                float minX, float minY, float minZ,
                float maxX, float maxY, float maxZ) {
        }

        private record CubeAnimation(
                int axis, float angleRadians,
                float pivotX, float pivotY, float pivotZ) {
            private static final CubeAnimation NONE =
                    new CubeAnimation(0, 0F, 0F, 0F, 0F);
        }

        private static float minecartRenderYaw(
                MiniMapSnapshot snapshot, MiniMapEntity entity) {
            int baseX = (int) Math.floor(entity.getX());
            int baseY = (int) Math.floor(entity.getY());
            int baseZ = (int) Math.floor(entity.getZ());
            int railX = baseX;
            int railZ = baseZ;
            int stateId = -1;
            double bestDistance = Double.MAX_VALUE;
            for (int yOffset : new int[]{0, -1, -2, 1}) {
                for (int xOffset = -1; xOffset <= 1; xOffset++) {
                    for (int zOffset = -1; zOffset <= 1; zOffset++) {
                        int candidateX = baseX + xOffset;
                        int candidateZ = baseZ + zOffset;
                        int candidate = snapshot.getBlockState(
                                candidateX, baseY + yOffset, candidateZ);
                        if (BlockRenderShape26_2.forState(candidate)
                                != BlockRenderShape26_2.RAIL) continue;
                        double deltaX = entity.getX()
                                - (candidateX + 0.5D);
                        double deltaZ = entity.getZ()
                                - (candidateZ + 0.5D);
                        double score = deltaX * deltaX + deltaZ * deltaZ
                                + yOffset * yOffset * 0.08D;
                        if (score < bestDistance) {
                            bestDistance = score;
                            stateId = candidate;
                            railX = candidateX;
                            railZ = candidateZ;
                        }
                    }
                }
            }
            float modeledForwardYaw = entity.getYaw() + 180F;
            if (stateId < 0) return modeledForwardYaw;
            int shape = RedstoneRenderState26_2.railShape(stateId);
            if (shape == 0 || shape == 4 || shape == 5) {
                return closestAxisYaw(90F, modeledForwardYaw);
            }
            if (shape >= 1 && shape <= 3) {
                return closestAxisYaw(0F, modeledForwardYaw);
            }
            float[] center = railCurveCenter(shape);
            float radialX = (float) (entity.getX() - railX - center[0]);
            float radialZ = (float) (entity.getZ() - railZ - center[1]);
            if (radialX * radialX + radialZ * radialZ < 0.0001F) {
                return modeledForwardYaw;
            }
            float tangentX = -radialZ;
            float tangentZ = radialX;
            float tangentYaw = (float) Math.toDegrees(
                    Math.atan2(tangentZ, tangentX));
            return closestAxisYaw(tangentYaw, modeledForwardYaw);
        }

        private static float closestAxisYaw(float axisYaw, float targetYaw) {
            float opposite = axisYaw + 180F;
            return Math.abs(wrapYaw(targetYaw - axisYaw))
                    <= Math.abs(wrapYaw(targetYaw - opposite))
                    ? axisYaw : opposite;
        }

        private static void addPlayer(
                FloatCollector out, float centerX, float feetY,
                float centerZ, float yaw) {
            int shirt = 0xFF709B85;
            int trousers = 0xFF586F80;
            int skin = 0xFFC49572;
            addOrientedBox(out, centerX, feetY, centerZ,
                    -0.13F, 0F, 0.22F, 0.72F, 0.24F,
                    yaw, trousers);
            addOrientedBox(out, centerX, feetY, centerZ,
                    0.13F, 0F, 0.22F, 0.72F, 0.24F,
                    yaw, trousers);
            addOrientedBox(out, centerX, feetY + 0.72F, centerZ,
                    0F, 0F, 0.50F, 0.72F, 0.26F,
                    yaw, shirt);
            addOrientedBox(out, centerX, feetY + 0.72F, centerZ,
                    -0.37F, 0F, 0.22F, 0.72F, 0.24F,
                    yaw, skin);
            addOrientedBox(out, centerX, feetY + 0.72F, centerZ,
                    0.37F, 0F, 0.22F, 0.72F, 0.24F,
                    yaw, skin);
            addOrientedBox(out, centerX, feetY + 1.44F, centerZ,
                    0F, 0F, 0.50F, 0.50F, 0.50F,
                    yaw, skin);
        }

        private static void addArmorStand(
                FloatCollector out, float centerX, float feetY,
                float centerZ, float yaw) {
            int wood = 0xFF9B7B54;
            int darkWood = 0xFF806546;
            addOrientedBox(out, centerX, feetY, centerZ,
                    0F, 0F, 0.75F, 1F / 16F, 0.75F,
                    yaw, darkWood);
            addOrientedBox(out, centerX, feetY + 1F / 16F, centerZ,
                    -0.13F, 0F, 2F / 16F, 10F / 16F, 2F / 16F,
                    yaw, wood);
            addOrientedBox(out, centerX, feetY + 1F / 16F, centerZ,
                    0.13F, 0F, 2F / 16F, 10F / 16F, 2F / 16F,
                    yaw, wood);
            addOrientedBox(out, centerX, feetY + 11F / 16F, centerZ,
                    0F, 0F, 8F / 16F, 2F / 16F, 2F / 16F,
                    yaw, darkWood);
            addOrientedBox(out, centerX, feetY + 11F / 16F, centerZ,
                    0F, 0F, 2F / 16F, 10F / 16F, 2F / 16F,
                    yaw, wood);
            addOrientedBox(out, centerX, feetY + 20F / 16F, centerZ,
                    0F, 0F, 12F / 16F, 2F / 16F, 2F / 16F,
                    yaw, darkWood);
            addOrientedBox(out, centerX, feetY + 12F / 16F, centerZ,
                    -5F / 16F, 0F,
                    2F / 16F, 10F / 16F, 2F / 16F,
                    yaw, wood);
            addOrientedBox(out, centerX, feetY + 12F / 16F, centerZ,
                    5F / 16F, 0F,
                    2F / 16F, 10F / 16F, 2F / 16F,
                    yaw, wood);
            addOrientedBox(out, centerX, feetY + 22F / 16F, centerZ,
                    0F, 0F, 2F / 16F, 6F / 16F, 2F / 16F,
                    yaw, wood);
        }

        private static void addMinecart(
                FloatCollector out, float x, float y, float z,
                float yaw, String type, float wobbleDegrees) {
            int firstFloat = out.mark();
            int metal = 0xFF777A79;
            int dark = 0xFF4D5050;
            // Vanilla MinecartModel proportions: a 20x16 floor, two 2x8x16
            // side walls and two 16x8x2 end walls. Keeping these six cuboids
            // preserves the in-game silhouette without loading a heavy model.
            addOrientedBox(out, x, y + 2F / 16F, z,
                    0F, 0F, 20F / 16F, 2F / 16F, 16F / 16F,
                    yaw, metal);
            addOrientedBox(out, x, y + 4F / 16F, z,
                    -9F / 16F, 0F, 2F / 16F, 8F / 16F, 16F / 16F,
                    yaw, metal);
            addOrientedBox(out, x, y + 4F / 16F, z,
                    9F / 16F, 0F, 2F / 16F, 8F / 16F, 16F / 16F,
                    yaw, metal);
            addOrientedBox(out, x, y + 4F / 16F, z,
                    0F, -7F / 16F, 16F / 16F, 8F / 16F, 2F / 16F,
                    yaw, metal);
            addOrientedBox(out, x, y + 4F / 16F, z,
                    0F, 7F / 16F, 16F / 16F, 8F / 16F, 2F / 16F,
                    yaw, metal);
            addOrientedBox(out, x, y, z,
                    -5F / 16F, 0F, 2F / 16F, 4F / 16F, 4F / 16F,
                    yaw, dark);
            addOrientedBox(out, x, y, z,
                    5F / 16F, 0F, 2F / 16F, 4F / 16F, 4F / 16F,
                    yaw, dark);
            if (type.contains("chest")) {
                addOrientedBox(out, x, y + 8F / 16F, z,
                        0F, 0F, 10F / 16F, 10F / 16F, 10F / 16F,
                        yaw, 0xFF9B7046);
                addOrientedBox(out, x, y + 18F / 16F, z,
                        0F, -5F / 16F, 2F / 16F, 3F / 16F, 1F / 16F,
                        yaw, 0xFFB8A269);
            } else if (type.contains("hopper")) {
                addOrientedBox(out, x, y + 8F / 16F, z,
                        0F, 0F, 10F / 16F, 7F / 16F, 10F / 16F,
                        yaw, 0xFF55595A);
            } else if (type.contains("furnace")) {
                addOrientedBox(out, x, y + 8F / 16F, z,
                        0F, 0F, 10F / 16F, 10F / 16F, 10F / 16F,
                        yaw, 0xFF706D68);
            } else if (type.contains("tnt")) {
                addOrientedBox(out, x, y + 8F / 16F, z,
                        0F, 0F, 10F / 16F, 10F / 16F, 10F / 16F,
                        yaw, 0xFFA83E35);
            }
            out.rollFrom(firstFloat, x, y + 5F / 16F, z,
                    yaw, wobbleDegrees);
        }

        private static void addBoat(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            int wood = type.contains("dark_oak") ? 0xFF5C493A
                    : type.contains("birch") ? 0xFFB7A477
                    : type.contains("mangrove") ? 0xFF7C4B46
                    : type.contains("cherry") ? 0xFFAD8076
                    : 0xFF8D6A47;
            addOrientedBox(out, x, y, z,
                    0F, 0F, 20F / 16F, 3F / 16F, 12F / 16F,
                    yaw, shadeColor(wood, 0.8F));
            addOrientedBox(out, x, y + 3F / 16F, z,
                    -9F / 16F, 0F, 2F / 16F, 7F / 16F, 12F / 16F,
                    yaw, wood);
            addOrientedBox(out, x, y + 3F / 16F, z,
                    9F / 16F, 0F, 2F / 16F, 7F / 16F, 12F / 16F,
                    yaw, wood);
            addOrientedBox(out, x, y + 3F / 16F, z,
                    0F, -5F / 16F, 16F / 16F, 7F / 16F, 2F / 16F,
                    yaw, wood);
            addOrientedBox(out, x, y + 3F / 16F, z,
                    0F, 5F / 16F, 16F / 16F, 7F / 16F, 2F / 16F,
                    yaw, wood);
            addOrientedBox(out, x, y + 5F / 16F, z,
                    0F, 0F, 24F / 16F, 1F / 16F, 2F / 16F,
                    yaw + 32F, shadeColor(wood, 0.9F));
            if (type.contains("chest")) {
                addOrientedBox(out, x, y + 5F / 16F, z,
                        0F, 2F / 16F, 8F / 16F, 8F / 16F, 8F / 16F,
                        yaw, 0xFF9A7047);
            }
        }

        private static void addHumanoidMob(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            if (type.contains("creeper")) {
                addCreeperModel(out, x, y, z, yaw);
                return;
            }
            if (type.contains("villager") || type.contains("pillager")
                    || type.contains("vindicator") || type.contains("evoker")
                    || type.contains("witch")) {
                addVillagerModel(out, x, y, z, yaw, type);
                return;
            }
            if (type.contains("enderman")) {
                addEndermanModel(out, x, y, z, yaw);
                return;
            }
            if (type.contains("iron_golem") || type.contains("copper_golem")) {
                addGolemModel(out, x, y, z, yaw, type);
                return;
            }
            if (type.contains("snow_golem")) {
                addSnowGolemModel(out, x, y, z, yaw);
                return;
            }
            if (type.equals("wither")) {
                addWitherModel(out, x, y, z, yaw);
                return;
            }
            if (type.contains("warden")) {
                addWardenModel(out, x, y, z, yaw);
                return;
            }
            int body = mobColor(type, 0xFF6E856B);
            int head = type.contains("skeleton") || type.contains("stray")
                    || type.contains("bogged") ? 0xFFC0BDB2
                    : type.contains("enderman") ? 0xFF2F2B32
                    : shadeColor(body, 1.08F);
            boolean skeleton = type.contains("skeleton")
                    || type.contains("stray") || type.contains("bogged");
            boolean piglin = type.contains("piglin");
            float limb = skeleton ? 2F / 16F : 0.22F;
            addOrientedBox(out, x, y, z,
                    -0.13F, 0F, limb, 0.72F, limb,
                    yaw, shadeColor(body, 0.78F));
            addOrientedBox(out, x, y, z,
                    0.13F, 0F, limb, 0.72F, limb,
                    yaw, shadeColor(body, 0.78F));
            addOrientedBox(out, x, y + 0.72F, z,
                    0F, 0F, skeleton ? 5F / 16F : 0.50F,
                    0.72F, skeleton ? 3F / 16F : 0.28F, yaw, body);
            addOrientedBox(out, x, y + 0.72F, z,
                    -0.37F, 0F, limb, 0.72F, limb, yaw, body);
            addOrientedBox(out, x, y + 0.72F, z,
                    0.37F, 0F, limb, 0.72F, limb, yaw, body);
            addOrientedBox(out, x, y + 1.44F, z,
                    0F, 0F, 0.50F, 0.50F, 0.50F, yaw, head);
            if (piglin) {
                addOrientedBox(out, x, y + 1.57F, z,
                        0F, -5F / 16F,
                        4F / 16F, 3F / 16F, 2F / 16F,
                        yaw, 0xFF9D6F64);
                for (float side : new float[]{-1F, 1F}) {
                    addOrientedBox(out, x, y + 1.69F, z,
                            side * 5F / 16F, 0F,
                            2F / 16F, 4F / 16F, 1F / 16F,
                            yaw, 0xFFB78473);
                }
            }
        }

        private static void addCreeperModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int green = 0xFF68915E;
            for (float footX : new float[]{-2F / 16F, 2F / 16F}) {
                for (float footZ : new float[]{-4F / 16F, 4F / 16F}) {
                    addOrientedBox(out, x, y, z, footX, footZ,
                            4F / 16F, 6F / 16F, 4F / 16F,
                            yaw, shadeColor(green, 0.78F));
                }
            }
            addOrientedBox(out, x, y + 6F / 16F, z,
                    0F, 0F, 8F / 16F, 12F / 16F, 4F / 16F,
                    yaw, green);
            addOrientedBox(out, x, y + 18F / 16F, z,
                    0F, 0F, 8F / 16F, 8F / 16F, 8F / 16F,
                    yaw, shadeColor(green, 1.06F));
            addOrientedBox(out, x, y + 20F / 16F, z,
                    0F, -5F / 16F,
                    3F / 16F, 4F / 16F, 1F / 16F,
                    yaw, 0xFF29372A);
        }

        private static void addVillagerModel(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            int robe = type.contains("witch") ? 0xFF594A65
                    : type.contains("pillager") ? 0xFF777C78
                    : type.contains("vindicator") ? 0xFF5F6766
                    : 0xFF8B6249;
            int skin = type.contains("illager") || type.contains("pillager")
                    || type.contains("vindicator") || type.contains("evoker")
                    ? 0xFF9AA19B : 0xFFB98A6B;
            addOrientedBox(out, x, y, z,
                    -2F / 16F, 0F, 4F / 16F, 10F / 16F, 4F / 16F,
                    yaw, shadeColor(robe, 0.72F));
            addOrientedBox(out, x, y, z,
                    2F / 16F, 0F, 4F / 16F, 10F / 16F, 4F / 16F,
                    yaw, shadeColor(robe, 0.72F));
            addOrientedBox(out, x, y + 9F / 16F, z,
                    0F, 0F, 10F / 16F, 11F / 16F, 6F / 16F,
                    yaw, robe);
            addOrientedBox(out, x, y + 19F / 16F, z,
                    0F, 0F, 8F / 16F, 8F / 16F, 8F / 16F,
                    yaw, skin);
            addOrientedBox(out, x, y + 20F / 16F, z,
                    0F, -6F / 16F, 2F / 16F, 4F / 16F, 2F / 16F,
                    yaw, shadeColor(skin, 0.92F));
            addOrientedBox(out, x, y + 13F / 16F, z,
                    0F, -5F / 16F,
                    12F / 16F, 4F / 16F, 4F / 16F,
                    yaw, shadeColor(robe, 0.86F));
            if (type.contains("witch")) {
                addOrientedBox(out, x, y + 27F / 16F, z,
                        0F, 0F, 10F / 16F, 2F / 16F, 10F / 16F,
                        yaw, 0xFF3E3549);
                addOrientedBox(out, x, y + 29F / 16F, z,
                        0F, 0F, 5F / 16F, 6F / 16F, 5F / 16F,
                        yaw, 0xFF493C55);
            }
        }

        private static void addEndermanModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int dark = 0xFF2D2930;
            for (float side : new float[]{-1F, 1F}) {
                addOrientedBox(out, x, y, z,
                        side * 2F / 16F, 0F,
                        2F / 16F, 30F / 16F, 2F / 16F,
                        yaw, shadeColor(dark, 0.88F));
                addOrientedBox(out, x, y + 24F / 16F, z,
                        side * 6F / 16F, 0F,
                        2F / 16F, 30F / 16F, 2F / 16F,
                        yaw, dark);
            }
            addOrientedBox(out, x, y + 30F / 16F, z,
                    0F, 0F, 8F / 16F, 12F / 16F, 4F / 16F,
                    yaw, dark);
            addOrientedBox(out, x, y + 42F / 16F, z,
                    0F, 0F, 8F / 16F, 8F / 16F, 8F / 16F,
                    yaw, shadeColor(dark, 1.08F));
            addOrientedBox(out, x, y + 45F / 16F, z,
                    0F, -5F / 16F,
                    6F / 16F, 1F / 16F, 1F / 16F,
                    yaw, 0xFF9A6BA8);
        }

        private static void addGolemModel(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            int body = type.contains("copper") ? 0xFFA66E4E : 0xFFC2BFAE;
            for (float side : new float[]{-1F, 1F}) {
                addOrientedBox(out, x, y, z,
                        side * 3F / 16F, 0F,
                        6F / 16F, 12F / 16F, 6F / 16F,
                        yaw, shadeColor(body, 0.78F));
                addOrientedBox(out, x, y + 10F / 16F, z,
                        side * 11F / 16F, 0F,
                        4F / 16F, 30F / 16F, 6F / 16F,
                        yaw, shadeColor(body, 0.88F));
            }
            addOrientedBox(out, x, y + 12F / 16F, z,
                    0F, 0F, 18F / 16F, 12F / 16F, 10F / 16F,
                    yaw, body);
            addOrientedBox(out, x, y + 24F / 16F, z,
                    0F, 0F, 8F / 16F, 10F / 16F, 8F / 16F,
                    yaw, shadeColor(body, 1.05F));
            addOrientedBox(out, x, y + 26F / 16F, z,
                    0F, -6F / 16F,
                    4F / 16F, 5F / 16F, 2F / 16F,
                    yaw, shadeColor(body, 0.72F));
        }

        private static void addSnowGolemModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            addOrientedBox(out, x, y, z,
                    0F, 0F, 12F / 16F, 12F / 16F, 12F / 16F,
                    yaw, 0xFFE0E1DC);
            addOrientedBox(out, x, y + 10F / 16F, z,
                    0F, 0F, 10F / 16F, 10F / 16F, 10F / 16F,
                    yaw, 0xFFE7E8E2);
            addOrientedBox(out, x, y + 20F / 16F, z,
                    0F, 0F, 8F / 16F, 8F / 16F, 8F / 16F,
                    yaw, 0xFFB7793D);
            addOrientedBox(out, x, y + 22F / 16F, z,
                    0F, -6F / 16F,
                    2F / 16F, 2F / 16F, 4F / 16F,
                    yaw, 0xFF825633);
        }

        private static void addWitherModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int dark = 0xFF3A3A3D;
            addOrientedBox(out, x, y + 10F / 16F, z,
                    0F, 0F, 20F / 16F, 4F / 16F, 4F / 16F,
                    yaw, dark);
            addOrientedBox(out, x, y, z,
                    0F, 0F, 4F / 16F, 16F / 16F, 4F / 16F,
                    yaw, shadeColor(dark, 0.82F));
            for (float side : new float[]{-1F, 0F, 1F}) {
                addOrientedBox(out, x, y + (side == 0F ? 14F : 12F) / 16F,
                        z, side * 10F / 16F, -2F / 16F,
                        8F / 16F, 8F / 16F, 8F / 16F,
                        yaw, shadeColor(dark, 1.06F));
            }
            for (float ribY : new float[]{2F, 6F, 10F}) {
                addOrientedBox(out, x, y + ribY / 16F, z,
                        0F, 0F, 12F / 16F, 2F / 16F, 2F / 16F,
                        yaw, shadeColor(dark, 0.88F));
            }
        }

        private static void addWardenModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int body = 0xFF315B5E;
            for (float side : new float[]{-1F, 1F}) {
                addOrientedBox(out, x, y, z,
                        side * 4F / 16F, 0F,
                        6F / 16F, 13F / 16F, 6F / 16F,
                        yaw, shadeColor(body, 0.66F));
                addOrientedBox(out, x, y + 12F / 16F, z,
                        side * 10F / 16F, 0F,
                        5F / 16F, 24F / 16F, 6F / 16F,
                        yaw, shadeColor(body, 0.78F));
            }
            addOrientedBox(out, x, y + 13F / 16F, z,
                    0F, 0F, 18F / 16F, 18F / 16F, 10F / 16F,
                    yaw, body);
            addOrientedBox(out, x, y + 29F / 16F, z,
                    0F, 0F, 16F / 16F, 13F / 16F, 10F / 16F,
                    yaw, shadeColor(body, 0.92F));
            for (float side : new float[]{-1F, 1F}) {
                addOrientedBox(out, x, y + 36F / 16F, z,
                        side * 11F / 16F, 0F,
                        3F / 16F, 10F / 16F, 3F / 16F,
                        yaw, 0xFF6D9FA0);
            }
            addOrientedBox(out, x, y + 20F / 16F, z,
                    0F, -6F / 16F,
                    10F / 16F, 8F / 16F, 1F / 16F,
                    yaw, 0xFF477E78);
        }

        private static void addQuadruped(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            if (type.equals("cow") || type.contains("mooshroom")) {
                addCowModel(out, x, y, z, yaw, type.contains("mooshroom"));
                return;
            }
            if (type.equals("pig")) {
                addPigModel(out, x, y, z, yaw);
                return;
            }
            if (type.equals("sheep")) {
                addSheepModel(out, x, y, z, yaw);
                return;
            }
            if (type.contains("chicken")) {
                addChicken(out, x, y, z, yaw);
                return;
            }
            if (type.contains("spider")) {
                addSpider(out, x, y, z, yaw, type);
                return;
            }
            if (type.contains("turtle")) {
                addTurtle(out, x, y, z, yaw);
                return;
            }
            if (type.contains("frog")) {
                addFrog(out, x, y, z, yaw);
                return;
            }
            EntityDimensions26_2.Size size =
                    EntityDimensions26_2.forEntity(
                            type, MiniMapEntity.Kind.QUADRUPED);
            int body = mobColor(type, 0xFF8D7761);
            float width = size.width();
            float height = size.height();
            float legHeight = height * (type.contains("rabbit") ? 0.22F : 0.34F);
            float bodyHeight = height * (type.contains("camel")
                    || type.contains("llama") ? 0.40F : 0.38F);
            float bodyWidth = width * (type.contains("panda") ? 0.92F : 0.78F);
            float bodyDepth = width * (type.contains("fox")
                    || type.contains("wolf") || type.contains("cat")
                    ? 0.92F : 0.96F);
            addOrientedBox(out, x, y + legHeight, z,
                    0F, 0F, bodyWidth, bodyHeight, bodyDepth,
                    yaw, body);
            float legWidth = Math.max(2F / 16F, width * 0.16F);
            float[] legX = {-bodyWidth * 0.32F, bodyWidth * 0.32F};
            float[] legZ = {-bodyDepth * 0.32F, bodyDepth * 0.32F};
            for (float lx : legX) {
                for (float lz : legZ) {
                    addOrientedBox(out, x, y, z, lx, lz,
                            legWidth, legHeight, legWidth,
                            yaw, shadeColor(body, 0.82F));
                }
            }
            float headWidth = width * (type.contains("pig")
                    || type.contains("panda") ? 0.66F : 0.56F);
            float headHeight = Math.min(height - legHeight,
                    Math.max(5F / 16F, height * 0.31F));
            float headDepth = Math.min(width * 0.62F, headWidth * 1.05F);
            float headY = y + height - headHeight;
            float headZ = -bodyDepth * 0.48F;
            int head = shadeColor(body, 1.06F);
            addOrientedBox(out, x, headY, z,
                    0F, headZ, headWidth, headHeight, headDepth,
                    yaw, head);
            addAnimalDetails(out, x, y, z, yaw, type, size,
                    body, head, legHeight, bodyHeight,
                    bodyDepth, headY, headZ, headWidth, headHeight);
        }

        private static void addCowModel(
                FloatCollector out, float x, float y, float z,
                float yaw, boolean mooshroom) {
            int hide = mooshroom ? 0xFF9B4A42 : 0xFF725D4B;
            int muzzle = mooshroom ? 0xFFC5A0A0 : 0xFF9A8067;
            addFourLegs(out, x, y, z, yaw,
                    4F / 16F, 12F / 16F,
                    4F / 16F, 6F / 16F,
                    shadeColor(hide, 0.78F));
            addOrientedBox(out, x, y + 12F / 16F, z,
                    0F, 0F, 12F / 16F, 10F / 16F, 18F / 16F,
                    yaw, hide);
            addOrientedBox(out, x, y + 12F / 16F, z,
                    0F, -11F / 16F,
                    8F / 16F, 8F / 16F, 6F / 16F,
                    yaw, shadeColor(hide, 1.07F));
            addOrientedBox(out, x, y + 13F / 16F, z,
                    0F, -15F / 16F,
                    6F / 16F, 3F / 16F, 2F / 16F,
                    yaw, muzzle);
            for (float side : new float[]{-1F, 1F}) {
                addOrientedBox(out, x, y + 19F / 16F, z,
                        side * 5F / 16F, -10F / 16F,
                        2F / 16F, 3F / 16F, 2F / 16F,
                        yaw, 0xFFC0B595);
            }
            if (mooshroom) {
                for (float mushroomZ : new float[]{-3F / 16F, 5F / 16F}) {
                    addOrientedBox(out, x, y + 22F / 16F, z,
                            0F, mushroomZ,
                            5F / 16F, 2F / 16F, 5F / 16F,
                            yaw, 0xFFA94338);
                    addOrientedBox(out, x, y + 20F / 16F, z,
                            0F, mushroomZ,
                            2F / 16F, 2F / 16F, 2F / 16F,
                            yaw, 0xFFD7C7AD);
                }
            }
        }

        private static void addPigModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int pink = 0xFFC98F88;
            addFourLegs(out, x, y, z, yaw,
                    3F / 16F, 6F / 16F,
                    3F / 16F, 6F / 16F,
                    shadeColor(pink, 0.82F));
            addOrientedBox(out, x, y + 6F / 16F, z,
                    0F, 0F, 10F / 16F, 8F / 16F, 16F / 16F,
                    yaw, pink);
            addOrientedBox(out, x, y + 6F / 16F, z,
                    0F, -10F / 16F,
                    8F / 16F, 8F / 16F, 8F / 16F,
                    yaw, shadeColor(pink, 1.04F));
            addOrientedBox(out, x, y + 8F / 16F, z,
                    0F, -15F / 16F,
                    4F / 16F, 3F / 16F, 2F / 16F,
                    yaw, 0xFFB97874);
        }

        private static void addSheepModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int skin = 0xFF786E64;
            int wool = 0xFFD8D7D0;
            addFourLegs(out, x, y, z, yaw,
                    3F / 16F, 10F / 16F,
                    3F / 16F, 6F / 16F,
                    skin);
            addOrientedBox(out, x, y + 10F / 16F, z,
                    0F, 0F, 9F / 16F, 7F / 16F, 16F / 16F,
                    yaw, shadeColor(wool, 0.94F));
            addOrientedBox(out, x, y + 9F / 16F, z,
                    0F, 0F, 12F / 16F, 9F / 16F, 18F / 16F,
                    yaw, wool);
            addOrientedBox(out, x, y + 12F / 16F, z,
                    0F, -11F / 16F,
                    6F / 16F, 7F / 16F, 6F / 16F,
                    yaw, skin);
            addOrientedBox(out, x, y + 17F / 16F, z,
                    0F, -11F / 16F,
                    7F / 16F, 3F / 16F, 7F / 16F,
                    yaw, wool);
        }

        private static void addFourLegs(
                FloatCollector out, float x, float y, float z, float yaw,
                float legWidth, float legHeight,
                float offsetX, float offsetZ, int color) {
            for (float legX : new float[]{-offsetX, offsetX}) {
                for (float legZ : new float[]{-offsetZ, offsetZ}) {
                    addOrientedBox(out, x, y, z,
                            legX, legZ,
                            legWidth, legHeight, legWidth,
                            yaw, color);
                }
            }
        }

        private static void addChicken(
                FloatCollector out, float x, float y, float z, float yaw) {
            int white = 0xFFD4D1C5;
            addOrientedBox(out, x, y, z,
                    -0.08F, 0.03F,
                    0.04F, 0.22F, 0.04F,
                    yaw, 0xFF8F7552);
            addOrientedBox(out, x, y, z,
                    0.08F, 0.03F,
                    0.04F, 0.22F, 0.04F,
                    yaw, 0xFF8F7552);
            addOrientedBox(out, x, y + 0.20F, z,
                    0F, 0.03F,
                    0.30F, 0.28F, 0.38F,
                    yaw, white);
            addOrientedBox(out, x, y + 0.43F, z,
                    0F, -0.17F,
                    0.24F, 0.23F, 0.24F,
                    yaw, shadeColor(white, 1.05F));
            addOrientedBox(out, x, y + 0.50F, z,
                    0F, -0.32F,
                    0.16F, 0.08F, 0.12F,
                    yaw, 0xFFD39A4B);
            addOrientedBox(out, x, y + 0.64F, z,
                    0F, -0.17F,
                    0.08F, 0.06F, 0.08F,
                    yaw, 0xFFC75A4C);
            addOrientedBox(out, x, y + 0.25F, z,
                    -0.18F, 0.03F,
                    0.08F, 0.22F, 0.28F,
                    yaw, shadeColor(white, 0.88F));
            addOrientedBox(out, x, y + 0.25F, z,
                    0.18F, 0.03F,
                    0.08F, 0.22F, 0.28F,
                    yaw, shadeColor(white, 0.88F));
        }

        private static void addSpider(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            EntityDimensions26_2.Size size = EntityDimensions26_2.forEntity(
                    type, MiniMapEntity.Kind.QUADRUPED);
            float scale = size.width() / 1.4F;
            float vertical = size.height() / (9F / 16F);
            int dark = mobColor(type, 0xFF4D4745);
            addOrientedBox(out, x, y + 3F / 16F * vertical, z,
                    0F, 2F / 16F * scale,
                    10F / 16F * scale, 6F / 16F * vertical,
                    12F / 16F * scale, yaw, dark);
            addOrientedBox(out, x, y + 3F / 16F * vertical, z,
                    0F, -7F / 16F * scale,
                    8F / 16F * scale, 6F / 16F * vertical,
                    8F / 16F * scale, yaw, shadeColor(dark, 1.08F));
            for (int side : new int[]{-1, 1}) {
                for (int leg = 0; leg < 4; leg++) {
                    float offsetZ = (-6F + leg * 4F) / 16F * scale;
                    addOrientedBox(out, x, y + 2F / 16F * vertical, z,
                            side * 9F / 16F * scale, offsetZ,
                            12F / 16F * scale, 2F / 16F * vertical,
                            2F / 16F * scale,
                            yaw + (side < 0 ? -14F : 14F),
                            shadeColor(dark, 0.82F));
                }
            }
        }

        private static void addTurtle(
                FloatCollector out, float x, float y, float z, float yaw) {
            int shell = 0xFF66855C;
            addOrientedBox(out, x, y + 2F / 16F, z,
                    0F, 0F, 17F / 16F, 5F / 16F, 18F / 16F,
                    yaw, shell);
            addOrientedBox(out, x, y + 2F / 16F, z,
                    0F, -11F / 16F,
                    6F / 16F, 4F / 16F, 6F / 16F,
                    yaw, 0xFF76926B);
            for (float lx : new float[]{-8F / 16F, 8F / 16F}) {
                for (float lz : new float[]{-6F / 16F, 6F / 16F}) {
                    addOrientedBox(out, x, y, z, lx, lz,
                            5F / 16F, 2F / 16F, 6F / 16F,
                            yaw, 0xFF728D67);
                }
            }
        }

        private static void addFrog(
                FloatCollector out, float x, float y, float z, float yaw) {
            int green = 0xFF78936C;
            addOrientedBox(out, x, y + 1F / 16F, z,
                    0F, 0F, 7F / 16F, 5F / 16F, 7F / 16F,
                    yaw, green);
            for (float eyeX : new float[]{-2F / 16F, 2F / 16F}) {
                addOrientedBox(out, x, y + 5F / 16F, z,
                        eyeX, -2F / 16F,
                        2F / 16F, 3F / 16F, 2F / 16F,
                        yaw, shadeColor(green, 1.12F));
            }
        }

        private static void addAnimalDetails(
                FloatCollector out, float x, float y, float z, float yaw,
                String type, EntityDimensions26_2.Size size,
                int body, int head, float legHeight, float bodyHeight,
                float bodyDepth, float headY, float headZ,
                float headWidth, float headHeight) {
            if (type.contains("pig")) {
                addOrientedBox(out, x, headY + headHeight * 0.24F, z,
                        0F, headZ - headWidth * 0.52F,
                        headWidth * 0.55F, headHeight * 0.35F,
                        headWidth * 0.28F, yaw, 0xFFC6908A);
            }
            if (type.equals("cow") || type.contains("mooshroom")
                    || type.contains("goat")) {
                int horn = 0xFFB8AE90;
                for (float side : new float[]{-1F, 1F}) {
                    addOrientedBox(out, x, headY + headHeight * 0.75F, z,
                            side * headWidth * 0.56F, headZ,
                            headWidth * 0.18F, headHeight * 0.38F,
                            headWidth * 0.16F, yaw, horn);
                }
            }
            if (type.contains("sheep")) {
                addOrientedBox(out, x, y + legHeight + bodyHeight * 0.08F, z,
                        0F, 0F, size.width() * 0.88F,
                        bodyHeight * 0.92F, size.width(),
                        yaw, 0xFFD8D7D0);
            }
            if (type.contains("horse") || type.contains("donkey")
                    || type.contains("mule") || type.contains("llama")
                    || type.contains("camel")) {
                addOrientedBox(out, x, y + legHeight + bodyHeight * 0.55F, z,
                        0F, -bodyDepth * 0.42F,
                        size.width() * 0.34F,
                        size.height() * 0.38F,
                        size.width() * 0.30F, yaw, head);
                if (type.contains("camel")) {
                    addOrientedBox(out, x,
                            y + legHeight + bodyHeight * 0.82F, z,
                            0F, bodyDepth * 0.10F,
                            size.width() * 0.45F,
                            size.height() * 0.22F,
                            size.width() * 0.38F, yaw,
                            shadeColor(body, 1.08F));
                }
            }
            if (type.contains("rabbit")) {
                for (float side : new float[]{-1F, 1F}) {
                    addOrientedBox(out, x, headY + headHeight * 0.78F, z,
                            side * headWidth * 0.27F, headZ,
                            headWidth * 0.23F, size.height() * 0.42F,
                            headWidth * 0.20F, yaw, head);
                }
            }
            if (type.contains("panda")) {
                for (float side : new float[]{-1F, 1F}) {
                    addOrientedBox(out, x, headY + headHeight * 0.68F, z,
                            side * headWidth * 0.42F, headZ,
                            headWidth * 0.25F, headWidth * 0.25F,
                            headWidth * 0.20F, yaw, 0xFF343236);
                }
            }
            if (type.contains("wolf") || type.contains("cat")
                    || type.contains("fox") || type.contains("ocelot")) {
                addOrientedBox(out, x, y + legHeight + bodyHeight * 0.52F, z,
                        0F, bodyDepth * 0.60F,
                        size.width() * 0.16F, size.height() * 0.42F,
                        size.width() * 0.16F, yaw + 15F,
                        shadeColor(body, 0.86F));
                addOrientedBox(out, x, headY + headHeight * 0.28F, z,
                        0F, headZ - headWidth * 0.52F,
                        headWidth * 0.46F, headHeight * 0.32F,
                        headWidth * 0.34F, yaw, shadeColor(head, 0.92F));
            }
            if (type.contains("hoglin") || type.contains("zoglin")) {
                for (float side : new float[]{-1F, 1F}) {
                    addOrientedBox(out, x, headY, z,
                            side * headWidth * 0.40F,
                            headZ - headWidth * 0.45F,
                            headWidth * 0.14F, headHeight * 0.55F,
                            headWidth * 0.14F, yaw, 0xFFD1C49D);
                }
            }
            if (type.contains("mooshroom")) {
                for (float mushroomZ : new float[]{-0.18F, 0.22F}) {
                    addOrientedBox(out, x,
                            y + legHeight + bodyHeight, z,
                            0F, mushroomZ,
                            5F / 16F, 2F / 16F, 5F / 16F,
                            yaw, 0xFFA94338);
                }
            }
        }

        private static void addFlyingEntity(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            if (type.contains("ghast")) {
                addGhastModel(out, x, y, z, yaw);
                return;
            }
            if (type.contains("blaze")) {
                addBlazeModel(out, x, y, z, yaw);
                return;
            }
            if (type.contains("bee")) {
                addBeeModel(out, x, y, z, yaw);
                return;
            }
            if (type.contains("phantom")) {
                addPhantomModel(out, x, y, z, yaw);
                return;
            }
            int body = mobColor(type, 0xFF737B7C);
            float size = type.contains("bat") ? 0.28F
                    : type.contains("parrot") ? 0.34F : 0.55F;
            addOrientedBox(out, x, y, z,
                    0F, 0F, size * 0.72F, size, size * 0.58F,
                    yaw, body);
            addOrientedBox(out, x, y + size * 0.35F, z,
                    -size * 0.72F, 0F,
                    size * 0.72F, 2F / 16F, size * 0.72F,
                    yaw, shadeColor(body, 0.88F));
            addOrientedBox(out, x, y + size * 0.35F, z,
                    size * 0.72F, 0F,
                    size * 0.72F, 2F / 16F, size * 0.72F,
                    yaw, shadeColor(body, 0.88F));
        }

        private static void addGhastModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int white = 0xFFD7D3CA;
            addOrientedBox(out, x, y + 8F / 16F, z,
                    0F, 0F, 16F / 16F, 16F / 16F, 16F / 16F,
                    yaw, white);
            for (int row = -1; row <= 1; row++) {
                for (int column = -1; column <= 1; column++) {
                    float length = (row + column) % 2 == 0
                            ? 12F / 16F : 9F / 16F;
                    addOrientedBox(out, x, y + 8F / 16F - length, z,
                            column * 5F / 16F, row * 5F / 16F,
                            2F / 16F, length, 2F / 16F,
                            yaw, shadeColor(white, 0.88F));
                }
            }
            addOrientedBox(out, x, y + 13F / 16F, z,
                    0F, -9F / 16F,
                    5F / 16F, 5F / 16F, 1F / 16F,
                    yaw, 0xFF555052);
        }

        private static void addBlazeModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int gold = 0xFFC49146;
            addOrientedBox(out, x, y + 12F / 16F, z,
                    0F, 0F, 8F / 16F, 8F / 16F, 8F / 16F,
                    yaw, shadeColor(gold, 1.08F));
            for (int index = 0; index < 12; index++) {
                float angle = (float) (index * Math.PI * 2D / 12D);
                float radius = index < 4 ? 8F / 16F
                        : index < 8 ? 6F / 16F : 4F / 16F;
                float rodY = y + (index < 4 ? 14F : index < 8 ? 8F : 2F)
                        / 16F;
                addOrientedBox(out, x, rodY, z,
                        (float) Math.cos(angle) * radius,
                        (float) Math.sin(angle) * radius,
                        2F / 16F, 8F / 16F, 2F / 16F,
                        yaw, gold);
            }
        }

        private static void addBeeModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int yellow = 0xFFD1A84E;
            addOrientedBox(out, x, y, z,
                    0F, 0F, 7F / 16F, 7F / 16F, 10F / 16F,
                    yaw, yellow);
            addOrientedBox(out, x, y + 1F / 16F, z,
                    0F, 1F / 16F,
                    8F / 16F, 5F / 16F, 2F / 16F,
                    yaw, 0xFF574735);
            for (float side : new float[]{-1F, 1F}) {
                addOrientedBox(out, x, y + 5F / 16F, z,
                        side * 6F / 16F, 0F,
                        6F / 16F, 1F / 16F, 8F / 16F,
                        yaw, 0xFFB7C5C1);
            }
            addOrientedBox(out, x, y + 2F / 16F, z,
                    0F, 7F / 16F,
                    1F / 16F, 1F / 16F, 4F / 16F,
                    yaw, 0xFF6A5B46);
        }

        private static void addPhantomModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int blue = 0xFF53677B;
            addOrientedBox(out, x, y, z,
                    0F, 0F, 8F / 16F, 4F / 16F, 12F / 16F,
                    yaw, blue);
            for (float side : new float[]{-1F, 1F}) {
                addOrientedBox(out, x, y + 2F / 16F, z,
                        side * 10F / 16F, 1F / 16F,
                        14F / 16F, 1F / 16F, 7F / 16F,
                        yaw, shadeColor(blue, 0.86F));
            }
            addOrientedBox(out, x, y + 1F / 16F, z,
                    0F, 9F / 16F,
                    4F / 16F, 2F / 16F, 9F / 16F,
                    yaw, shadeColor(blue, 0.75F));
        }

        private static void addAquaticEntity(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            if (type.contains("squid")) {
                addSquidModel(out, x, y, z, yaw, type.contains("glow"));
                return;
            }
            if (type.contains("guardian")) {
                addGuardianModel(out, x, y, z, yaw);
                return;
            }
            if (type.contains("dolphin")) {
                addDolphinModel(out, x, y, z, yaw);
                return;
            }
            if (type.contains("axolotl")) {
                addAxolotlModel(out, x, y, z, yaw);
                return;
            }
            int body = mobColor(type, 0xFF668B91);
            float length = type.contains("salmon") ? 0.85F : 0.65F;
            addOrientedBox(out, x, y, z,
                    0F, 0F, 7F / 16F, 7F / 16F, length,
                    yaw, body);
            addOrientedBox(out, x, y + 1F / 16F, z,
                    0F, length / 2F + 2F / 16F,
                    10F / 16F, 2F / 16F, 5F / 16F,
                    yaw, shadeColor(body, 0.82F));
        }

        private static void addSquidModel(
                FloatCollector out, float x, float y, float z,
                float yaw, boolean glow) {
            int body = glow ? 0xFF5D9E9A : 0xFF53647A;
            addOrientedBox(out, x, y + 8F / 16F, z,
                    0F, 0F, 12F / 16F, 16F / 16F, 12F / 16F,
                    yaw, body);
            for (int index = 0; index < 8; index++) {
                float angle = (float) (index * Math.PI * 2D / 8D);
                addOrientedBox(out, x, y, z,
                        (float) Math.cos(angle) * 5F / 16F,
                        (float) Math.sin(angle) * 5F / 16F,
                        2F / 16F, 10F / 16F, 2F / 16F,
                        yaw, shadeColor(body, 0.82F));
            }
        }

        private static void addGuardianModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int body = 0xFF77978F;
            addOrientedBox(out, x, y, z,
                    0F, 0F, 12F / 16F, 12F / 16F, 12F / 16F,
                    yaw, body);
            for (float side : new float[]{-1F, 1F}) {
                addOrientedBox(out, x, y + 5F / 16F, z,
                        side * 8F / 16F, 0F,
                        6F / 16F, 2F / 16F, 2F / 16F,
                        yaw, shadeColor(body, 0.75F));
            }
            addOrientedBox(out, x, y + 4F / 16F, z,
                    0F, 10F / 16F,
                    4F / 16F, 4F / 16F, 12F / 16F,
                    yaw, shadeColor(body, 0.80F));
            addOrientedBox(out, x, y + 5F / 16F, z,
                    0F, -7F / 16F,
                    4F / 16F, 4F / 16F, 1F / 16F,
                    yaw, 0xFFB8B29B);
        }

        private static void addDolphinModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int blue = 0xFF668696;
            addOrientedBox(out, x, y, z,
                    0F, 0F, 7F / 16F, 7F / 16F, 18F / 16F,
                    yaw, blue);
            addOrientedBox(out, x, y + 1F / 16F, z,
                    0F, -13F / 16F,
                    4F / 16F, 3F / 16F, 8F / 16F,
                    yaw, shadeColor(blue, 1.06F));
            addOrientedBox(out, x, y + 2F / 16F, z,
                    0F, 13F / 16F,
                    10F / 16F, 2F / 16F, 8F / 16F,
                    yaw, shadeColor(blue, 0.82F));
            addOrientedBox(out, x, y + 6F / 16F, z,
                    0F, 1F / 16F,
                    2F / 16F, 5F / 16F, 6F / 16F,
                    yaw, shadeColor(blue, 0.88F));
        }

        private static void addAxolotlModel(
                FloatCollector out, float x, float y, float z, float yaw) {
            int pink = 0xFFC58E91;
            addOrientedBox(out, x, y, z,
                    0F, 2F / 16F,
                    8F / 16F, 5F / 16F, 12F / 16F,
                    yaw, pink);
            addOrientedBox(out, x, y + 1F / 16F, z,
                    0F, -7F / 16F,
                    8F / 16F, 6F / 16F, 6F / 16F,
                    yaw, shadeColor(pink, 1.04F));
            for (float side : new float[]{-1F, 1F}) {
                addOrientedBox(out, x, y + 3F / 16F, z,
                        side * 6F / 16F, -7F / 16F,
                        3F / 16F, 5F / 16F, 1F / 16F,
                        yaw, 0xFFA96F78);
            }
            addOrientedBox(out, x, y + 1F / 16F, z,
                    0F, 11F / 16F,
                    3F / 16F, 3F / 16F, 12F / 16F,
                    yaw, shadeColor(pink, 0.82F));
        }

        private static void addProjectile(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            int color = type.contains("arrow") || type.equals("trident")
                    ? 0xFF9E9B8A : mobColor(type, 0xFF9B755F);
            addOrientedBox(out, x, y, z,
                    0F, 0F, 2F / 16F, 2F / 16F, 10F / 16F,
                    yaw, color);
            addOrientedBox(out, x, y, z,
                    0F, 4F / 16F, 6F / 16F, 1F / 16F, 4F / 16F,
                    yaw, shadeColor(color, 0.8F));
        }

        private static void addDisplayEntity(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            int frame = type.contains("glow") ? 0xFFA58A57 : 0xFF765C43;
            addOrientedBox(out, x, y, z,
                    0F, 0F, 1F, 1F, 1F / 16F, yaw, frame);
            addOrientedBox(out, x, y + 1F / 16F, z,
                    0F, -1F / 32F,
                    12F / 16F, 12F / 16F, 1F / 32F,
                    yaw, 0xFFB4AA91);
        }

        private static void addGenericEntity(
                FloatCollector out, float x, float y, float z,
                float yaw, String type) {
            int color = mobColor(type, 0xFF777B78);
            if (type.equals("experience_orb")) {
                addOrientedBox(out, x, y, z,
                        0F, 0F, 4F / 16F, 4F / 16F, 4F / 16F,
                        yaw, 0xFF8FCF55);
            } else if (type.equals("tnt") || type.equals("falling_block")) {
                addOrientedBox(out, x, y, z,
                        0F, 0F, 1F, 1F, 1F, yaw,
                        type.equals("tnt") ? 0xFFA94338 : color);
            } else if (type.contains("slime") || type.contains("cube")) {
                addOrientedBox(out, x, y, z,
                        0F, 0F, 10F / 16F, 10F / 16F, 10F / 16F,
                        yaw, color);
            } else {
                addOrientedBox(out, x, y, z,
                        0F, 0F, 8F / 16F, 12F / 16F, 8F / 16F,
                        yaw, color);
            }
        }

        private static int mobColor(String type, int fallback) {
            if (type.contains("creeper")) return 0xFF62905B;
            if (type.contains("zombie")) return 0xFF66845D;
            if (type.contains("skeleton")) return 0xFFB9B7AF;
            if (type.contains("mooshroom")) return 0xFF9B4C43;
            if (type.contains("pig")) return 0xFFB9837D;
            if (type.contains("cow")) return 0xFF795C49;
            if (type.contains("sheep")) return 0xFFD0CFC7;
            if (type.contains("chicken")) return 0xFFD4D1C5;
            if (type.contains("goat")) return 0xFFB2AA98;
            if (type.contains("horse")) return 0xFF8C684D;
            if (type.contains("donkey") || type.contains("mule")) {
                return 0xFF75675B;
            }
            if (type.contains("llama")) return 0xFFB79A77;
            if (type.contains("camel")) return 0xFFC89D68;
            if (type.contains("wolf")) return 0xFF89847C;
            if (type.contains("cat") || type.contains("ocelot")) {
                return 0xFF9D7658;
            }
            if (type.contains("fox")) return 0xFFB66D45;
            if (type.contains("rabbit")) return 0xFF9C876F;
            if (type.contains("panda")) return 0xFFE0DDD2;
            if (type.contains("polar_bear")) return 0xFFD8D8D2;
            if (type.contains("hoglin") || type.contains("zoglin")) {
                return 0xFF80584D;
            }
            if (type.contains("ravager")) return 0xFF6A6A61;
            if (type.contains("sniffer")) return 0xFF9A5548;
            if (type.contains("armadillo")) return 0xFF9A765D;
            if (type.contains("turtle")) return 0xFF66855C;
            if (type.contains("frog")) return 0xFF78936C;
            if (type.contains("strider")) return 0xFF9E5148;
            if (type.contains("enderman")) return 0xFF312D34;
            if (type.contains("villager")) return 0xFF8C6656;
            if (type.contains("spider")) return 0xFF4D4745;
            if (type.contains("bee")) return 0xFFCBA64A;
            if (type.contains("blaze")) return 0xFFC18A45;
            return fallback;
        }

        private static void addLadder(
                FloatCollector out, float x, float y, float z,
                boolean spansX, float thickness, int color) {
            float railWidth = 2F / 16F;
            float railInset = 1F / 16F;
            float rungHeight = 1F / 16F;
            if (spansX) {
                addBox(out, x + railInset, y, z,
                        railWidth, 1F, thickness, color);
                addBox(out, x + 1F - railInset - railWidth, y, z,
                        railWidth, 1F, thickness, color);
                for (int rung = 0; rung < 5; rung++) {
                    addBox(out, x + railInset, y + (2F + rung * 3F) / 16F, z,
                            1F - railInset * 2F, rungHeight,
                            thickness, color);
                }
            } else {
                addBox(out, x, y, z + railInset,
                        thickness, 1F, railWidth, color);
                addBox(out, x, y, z + 1F - railInset - railWidth,
                        thickness, 1F, railWidth, color);
                for (int rung = 0; rung < 5; rung++) {
                    addBox(out, x, y + (2F + rung * 3F) / 16F, z + railInset,
                            thickness, rungHeight,
                            1F - railInset * 2F, color);
                }
            }
        }

        private static void addScaffolding(
                FloatCollector out, float x, float y, float z, int color) {
            float leg = 2F / 16F;
            float inset = 1F / 16F;
            float top = 2F / 16F;
            addBox(out, x, y + 1F - top, z, 1F, top, 1F, color);
            addBox(out, x + inset, y, z + inset,
                    leg, 1F - top, leg, color);
            addBox(out, x + 1F - inset - leg, y, z + inset,
                    leg, 1F - top, leg, color);
            addBox(out, x + inset, y, z + 1F - inset - leg,
                    leg, 1F - top, leg, color);
            addBox(out, x + 1F - inset - leg, y,
                    z + 1F - inset - leg,
                    leg, 1F - top, leg, color);
        }

        private static void addFenceGate(
                FloatCollector out, float x, float y, float z,
                int shape, int color) {
            boolean spansX = shape == BlockRenderShape26_2.FENCE_GATE_NS_CLOSED
                    || shape == BlockRenderShape26_2.FENCE_GATE_NS_OPEN;
            boolean open = shape == BlockRenderShape26_2.FENCE_GATE_NS_OPEN
                    || shape == BlockRenderShape26_2.FENCE_GATE_EW_OPEN;
            float post = 3F / 16F;
            float depth = 2F / 16F;
            if (spansX) {
                addBox(out, x, y, z + 0.5F - depth / 2F,
                        post, 1.5F, depth, color);
                addBox(out, x + 1F - post, y, z + 0.5F - depth / 2F,
                        post, 1.5F, depth, color);
                if (!open) {
                    addBox(out, x + post, y + 5F / 16F,
                            z + 0.5F - depth / 2F,
                            1F - post * 2F, 2F / 16F, depth, color);
                    addBox(out, x + post, y + 12F / 16F,
                            z + 0.5F - depth / 2F,
                            1F - post * 2F, 2F / 16F, depth, color);
                }
            } else {
                addBox(out, x + 0.5F - depth / 2F, y, z,
                        depth, 1.5F, post, color);
                addBox(out, x + 0.5F - depth / 2F, y, z + 1F - post,
                        depth, 1.5F, post, color);
                if (!open) {
                    addBox(out, x + 0.5F - depth / 2F,
                            y + 5F / 16F, z + post,
                            depth, 2F / 16F, 1F - post * 2F, color);
                    addBox(out, x + 0.5F - depth / 2F,
                            y + 12F / 16F, z + post,
                            depth, 2F / 16F, 1F - post * 2F, color);
                }
            }
        }

        private static void addOrientedBox(
                FloatCollector out,
                float originX, float y, float originZ,
                float offsetX, float offsetZ,
                float width, float height, float depth,
                float yawDegrees, int color) {
            float radians = (float) Math.toRadians(yawDegrees);
            float cosine = (float) Math.cos(radians);
            float sine = (float) Math.sin(radians);
            int[] order = {0, 1, 2, 0, 2, 3};
            for (Face face : Face.values()) {
                float shade = switch (face) {
                    case TOP -> 1.08F;
                    case BOTTOM -> 0.64F;
                    case NORTH -> 0.86F;
                    case SOUTH -> 0.93F;
                    case WEST -> 0.76F;
                    case EAST -> 0.82F;
                };
                float red = Math.min(1F,
                        ((color >>> 16) & 0xFF) / 255F * shade);
                float green = Math.min(1F,
                        ((color >>> 8) & 0xFF) / 255F * shade);
                float blue = Math.min(1F,
                        (color & 0xFF) / 255F * shade);
                for (int index : order) {
                    float[] corner = face.corners[index];
                    float localX = offsetX
                            + (corner[0] - 0.5F) * width;
                    float localZ = offsetZ
                            + (corner[2] - 0.5F) * depth;
                    out.add(
                            originX + localX * cosine - localZ * sine,
                            y + corner[1] * height,
                            originZ + localX * sine + localZ * cosine,
                            red, green, blue);
                }
            }
        }

        private static void addBox(
                FloatCollector out, float x, float y, float z,
                float width, float height, float depth, int color) {
            addScaledFace(out, x, y, z, width, height, depth,
                    Face.TOP, color, 1.08F);
            addScaledFace(out, x, y, z, width, height, depth,
                    Face.BOTTOM, color, 0.64F);
            addScaledFace(out, x, y, z, width, height, depth,
                    Face.NORTH, color, 0.86F);
            addScaledFace(out, x, y, z, width, height, depth,
                    Face.SOUTH, color, 0.93F);
            addScaledFace(out, x, y, z, width, height, depth,
                    Face.WEST, color, 0.76F);
            addScaledFace(out, x, y, z, width, height, depth,
                    Face.EAST, color, 0.82F);
        }

        private static void addFace(
                FloatCollector out, float x, float y, float z,
                Face face, int color, float shade) {
            addScaledFace(out, x, y, z, 1F, 1F, 1F, face, color, shade);
        }

        private static void addScaledFace(
                FloatCollector out, float x, float y, float z,
                float width, float height, float depth,
                Face face, int color, float shade) {
            float red = Math.min(1F, ((color >>> 16) & 0xFF) / 255F * shade);
            float green = Math.min(1F, ((color >>> 8) & 0xFF) / 255F * shade);
            float blue = Math.min(1F, (color & 0xFF) / 255F * shade);
            float[][] corners = face.corners;
            int[] order = {0, 1, 2, 0, 2, 3};
            for (int index : order) {
                float[] corner = corners[index];
                out.add(x + corner[0] * width,
                        y + corner[1] * height,
                        z + corner[2] * depth,
                        red, green, blue);
            }
        }

        private void drawBuffer(FloatBuffer vertices, int vertexCount) {
            drawBuffer(vertices, vertexCount, GLES20.GL_TRIANGLES);
        }

        private void drawBuffer(
                FloatBuffer vertices, int vertexCount, int mode) {
            if (vertices == null || vertexCount == 0) return;
            vertices.position(0);
            GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT,
                    false, STRIDE, vertices);
            GLES20.glEnableVertexAttribArray(positionHandle);
            vertices.position(3);
            GLES20.glVertexAttribPointer(colorHandle, 3, GLES20.GL_FLOAT,
                    false, STRIDE, vertices);
            GLES20.glEnableVertexAttribArray(colorHandle);
            GLES20.glDrawArrays(mode, 0, vertexCount);
        }

        private static int snapOrigin(double coordinate) {
            return Math.floorDiv((int) Math.floor(coordinate), ORIGIN_GRID)
                    * ORIGIN_GRID;
        }

        private static int createProgram(String vertexSource, String fragmentSource) {
            int vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource);
            int fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource);
            if (vertex == 0 || fragment == 0) return 0;
            int program = GLES20.glCreateProgram();
            GLES20.glAttachShader(program, vertex);
            GLES20.glAttachShader(program, fragment);
            GLES20.glLinkProgram(program);
            int[] status = new int[1];
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
            GLES20.glDeleteShader(vertex);
            GLES20.glDeleteShader(fragment);
            if (status[0] != GLES20.GL_TRUE) {
                GLES20.glDeleteProgram(program);
                return 0;
            }
            return program;
        }

        private static int compileShader(int type, String source) {
            int shader = GLES20.glCreateShader(type);
            GLES20.glShaderSource(shader, source);
            GLES20.glCompileShader(shader);
            int[] status = new int[1];
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
            if (status[0] != GLES20.GL_TRUE) {
                GLES20.glDeleteShader(shader);
                return 0;
            }
            return shader;
        }

        private enum Face {
            TOP(new float[][] {
                    {0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}
            }),
            BOTTOM(new float[][] {
                    {0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}
            }),
            NORTH(new float[][] {
                    {1, 0, 0}, {0, 0, 0}, {0, 1, 0}, {1, 1, 0}
            }),
            SOUTH(new float[][] {
                    {0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}
            }),
            WEST(new float[][] {
                    {0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}
            }),
            EAST(new float[][] {
                    {1, 0, 1}, {1, 0, 0}, {1, 1, 0}, {1, 1, 1}
            });

            private final float[][] corners;

            Face(float[][] corners) {
                this.corners = corners;
            }
        }

        private static final class FloatCollector {
            private float[] values;
            private int size;

            private FloatCollector(int initialFloats) {
                values = new float[Math.max(FLOATS_PER_VERTEX, initialFloats)];
            }

            private void add(float x, float y, float z,
                             float red, float green, float blue) {
                ensureCapacity(FLOATS_PER_VERTEX);
                values[size++] = x;
                values[size++] = y;
                values[size++] = z;
                values[size++] = red;
                values[size++] = green;
                values[size++] = blue;
            }

            private int vertexCount() {
                return size / FLOATS_PER_VERTEX;
            }

            private int mark() {
                return size;
            }

            private void rollFrom(
                    int startFloat, float pivotX, float pivotY, float pivotZ,
                    float yawDegrees, float rollDegrees) {
                if (Math.abs(rollDegrees) < 0.001F) return;
                float yaw = (float) Math.toRadians(yawDegrees);
                float yawCos = (float) Math.cos(yaw);
                float yawSin = (float) Math.sin(yaw);
                float roll = (float) Math.toRadians(rollDegrees);
                float rollCos = (float) Math.cos(roll);
                float rollSin = (float) Math.sin(roll);
                for (int index = Math.max(0, startFloat);
                     index + 2 < size; index += FLOATS_PER_VERTEX) {
                    float worldX = values[index] - pivotX;
                    float localY = values[index + 1] - pivotY;
                    float worldZ = values[index + 2] - pivotZ;
                    float localX = worldX * yawCos + worldZ * yawSin;
                    float localZ = -worldX * yawSin + worldZ * yawCos;
                    // Vanilla applies the hurt wobble around the cart's
                    // longitudinal local X axis.
                    float rolledY = localY * rollCos - localZ * rollSin;
                    float rolledZ = localY * rollSin + localZ * rollCos;
                    values[index] = pivotX
                            + localX * yawCos - rolledZ * yawSin;
                    values[index + 1] = pivotY + rolledY;
                    values[index + 2] = pivotZ
                            + localX * yawSin + rolledZ * yawCos;
                }
            }

            private void hurtTintFrom(int startFloat) {
                for (int index = Math.max(0, startFloat);
                     index + 5 < size; index += FLOATS_PER_VERTEX) {
                    // Minecraft's hurt overlay keeps the original shading but
                    // blends a translucent red layer over the whole model.
                    values[index + 3] = Math.min(1F,
                            values[index + 3] * 0.58F + 0.42F);
                    values[index + 4] = Math.max(0F,
                            values[index + 4] * 0.58F + 0.04F);
                    values[index + 5] = Math.max(0F,
                            values[index + 5] * 0.58F + 0.04F);
                }
            }

            private FloatBuffer toBuffer() {
                FloatBuffer buffer = ByteBuffer
                        .allocateDirect(size * BYTES_PER_FLOAT)
                        .order(ByteOrder.nativeOrder())
                        .asFloatBuffer();
                buffer.put(values, 0, size);
                buffer.position(0);
                return buffer;
            }

            private void ensureCapacity(int additional) {
                int needed = size + additional;
                if (needed <= values.length) return;
                int next = Math.max(needed, values.length + values.length / 2);
                float[] replacement = new float[next];
                System.arraycopy(values, 0, replacement, 0, size);
                values = replacement;
            }
        }

        private static final class TextureCollector {
            private float[] values;
            private int size;

            private TextureCollector(int initialFloats) {
                values = new float[Math.max(
                        BREAK_FLOATS_PER_VERTEX, initialFloats)];
            }

            private void add(float x, float y, float z, float u, float v) {
                ensureCapacity(BREAK_FLOATS_PER_VERTEX);
                values[size++] = x;
                values[size++] = y;
                values[size++] = z;
                values[size++] = u;
                values[size++] = v;
            }

            private int vertexCount() {
                return size / BREAK_FLOATS_PER_VERTEX;
            }

            private FloatBuffer toBuffer() {
                FloatBuffer buffer = ByteBuffer
                        .allocateDirect(size * BYTES_PER_FLOAT)
                        .order(ByteOrder.nativeOrder())
                        .asFloatBuffer();
                buffer.put(values, 0, size);
                buffer.position(0);
                return buffer;
            }

            private void ensureCapacity(int additional) {
                int needed = size + additional;
                if (needed <= values.length) return;
                int next = Math.max(
                        needed, values.length + values.length / 2);
                float[] replacement = new float[next];
                System.arraycopy(values, 0, replacement, 0, size);
                values = replacement;
            }
        }

        private static final class LidAnimation {
            private final long startedAtMillis;
            private final float startValue;
            private final float targetValue;
            private final boolean targetOpen;

            private LidAnimation(
                    long startedAtMillis,
                    float startValue, float targetValue) {
                this.startedAtMillis = startedAtMillis;
                this.startValue = startValue;
                this.targetValue = targetValue;
                this.targetOpen = targetValue > 0.5F;
            }

            private float value(long nowMillis) {
                float progress = Math.max(0F, Math.min(1F,
                        (nowMillis - startedAtMillis)
                                / (float) CHEST_ANIMATION_MILLIS));
                float eased = 1F
                        - (1F - progress) * (1F - progress)
                        * (1F - progress);
                return startValue + (targetValue - startValue) * eased;
            }

            private boolean isActive(long nowMillis) {
                return nowMillis - startedAtMillis
                        < CHEST_ANIMATION_MILLIS
                        && Math.abs(targetValue - startValue) > 0.001F;
            }
        }
    }
}
