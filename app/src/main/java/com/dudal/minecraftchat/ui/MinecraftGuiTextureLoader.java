package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import com.dudal.minecraftchat.BuildConfig;
import com.dudal.minecraftchat.util.BackgroundExecutors;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * Loads the original vanilla GUI sprites without bundling Minecraft assets in
 * the APK. Sprites are downloaded once from the same versioned asset mirror
 * used by item icons and then retained in memory and the app cache.
 */
final class MinecraftGuiTextureLoader {
    private static final String TEXTURE_ROOT =
            "https://assets.mcasset.cloud/26.2/assets/minecraft/textures/gui/sprites/";
    private static final String BLOCK_TEXTURE_ROOT =
            "https://assets.mcasset.cloud/26.2/assets/minecraft/textures/";
    private static final String CONTAINER_TEXTURE_ROOT =
            "https://assets.mcasset.cloud/26.2/assets/minecraft/textures/gui/container/";
    private static final int MAX_DOWNLOAD_BYTES = 128 * 1024;
    private static final int MAX_TEXTURE_DIMENSION = 1024;
    private static volatile MinecraftGuiTextureLoader instance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor =
            BackgroundExecutors.fixed("minecraft-gui", 3);
    private final LruCache<String, Bitmap> memoryCache =
            new LruCache<>(512);
    private final Map<String, List<WeakReference<Target>>> waiting =
            new HashMap<>();
    private final File diskCacheDirectory;
    private final MinecraftAssetPack26_2 assetPack;

    static MinecraftGuiTextureLoader get(Context context) {
        MinecraftGuiTextureLoader current = instance;
        if (current != null) return current;
        synchronized (MinecraftGuiTextureLoader.class) {
            if (instance == null) {
                instance = new MinecraftGuiTextureLoader(
                        context.getApplicationContext());
            }
            return instance;
        }
    }

    private MinecraftGuiTextureLoader(Context context) {
        diskCacheDirectory = new File(
                context.getCacheDir(), "minecraft-gui-26_2");
        assetPack = MinecraftAssetPack26_2.get(context);
    }

    void load(String path, Target target) {
        if (path == null || !path.matches("[a-z0-9_./-]+\\.png")) {
            target.onGuiTextureLoaded(path, null);
            return;
        }
        Bitmap cached = memoryCache.get(path);
        if (cached != null) {
            target.onGuiTextureLoaded(path, cached);
            return;
        }
        synchronized (this) {
            List<WeakReference<Target>> targets = waiting.get(path);
            if (targets != null) {
                targets.add(new WeakReference<>(target));
                return;
            }
            targets = new ArrayList<>();
            targets.add(new WeakReference<>(target));
            waiting.put(path, targets);
        }
        executor.execute(() -> {
            Bitmap bitmap = loadFromDisk(path);
            if (bitmap == null) {
                bitmap = download(path);
                if (bitmap != null) saveToDisk(path, bitmap);
            }
            Bitmap result = bitmap;
            mainHandler.post(() -> finish(path, result));
        });
    }

    private void finish(String path, Bitmap bitmap) {
        List<WeakReference<Target>> targets;
        synchronized (this) {
            targets = waiting.remove(path);
        }
        if (bitmap != null) memoryCache.put(path, bitmap);
        if (targets == null) return;
        for (WeakReference<Target> reference : targets) {
            Target target = reference.get();
            if (target != null) {
                target.onGuiTextureLoaded(path, bitmap);
            }
        }
    }

    private Bitmap download(String path) {
        String localPath = localAssetPath(path);
        byte[] local = assetPack.read(localPath, MAX_DOWNLOAD_BYTES);
        if (local != null) {
            Bitmap decoded = decode(local);
            if (decoded != null) return decoded;
        }
        HttpURLConnection connection = null;
        try {
            String requestPath = path;
            String root;
            if (path.startsWith("texture/")) {
                root = BLOCK_TEXTURE_ROOT;
                requestPath = path.substring("texture/".length());
            } else if (path.startsWith("block/")) {
                root = BLOCK_TEXTURE_ROOT;
            } else if (path.startsWith("container_background/")) {
                root = CONTAINER_TEXTURE_ROOT;
                requestPath = path.substring(
                        "container_background/".length());
            } else {
                root = TEXTURE_ROOT;
            }
            connection = (HttpURLConnection) new URL(
                    root + requestPath).openConnection();
            connection.setConnectTimeout(5_000);
            connection.setReadTimeout(7_000);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(true);
            connection.setRequestProperty("Accept", "image/png");
            connection.setRequestProperty("User-Agent",
                    "MinecraftChat/" + BuildConfig.VERSION_NAME + " Android");
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }
            String contentType = connection.getContentType();
            if (contentType == null || !contentType.startsWith("image/png")) {
                return null;
            }
            int length = connection.getContentLength();
            if (length > MAX_DOWNLOAD_BYTES) return null;
            try (InputStream input = connection.getInputStream()) {
                byte[] encoded = readLimited(input, length);
                return encoded == null ? null : decode(encoded);
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private Bitmap loadFromDisk(String path) {
        File file = cacheFile(path);
        if (!file.isFile() || file.length() <= 0
                || file.length() > MAX_DOWNLOAD_BYTES) {
            return null;
        }
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] encoded = readLimited(input, (int) file.length());
            return encoded == null ? null : decode(encoded);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void saveToDisk(String path, Bitmap bitmap) {
        try {
            if (!diskCacheDirectory.isDirectory()
                    && !diskCacheDirectory.mkdirs()) {
                return;
            }
            File target = cacheFile(path);
            File temporary = new File(target.getPath() + ".tmp");
            try (FileOutputStream output = new FileOutputStream(temporary)) {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    return;
                }
            }
            if (!temporary.renameTo(target)) {
                temporary.delete();
            }
        } catch (Exception ignored) {
            // A later render can retry the network source.
        }
    }

    private Bitmap decode(byte[] encoded) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(encoded, 0, encoded.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0
                || bounds.outWidth > MAX_TEXTURE_DIMENSION
                || bounds.outHeight > MAX_TEXTURE_DIMENSION) {
            return null;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        Bitmap bitmap = BitmapFactory.decodeByteArray(
                encoded, 0, encoded.length, options);
        if (bitmap != null) bitmap.setDensity(Bitmap.DENSITY_NONE);
        return bitmap;
    }

    private byte[] readLimited(InputStream input, int expectedLength)
            throws Exception {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream(
                expectedLength > 0 ? expectedLength : 4 * 1024)) {
            byte[] buffer = new byte[4 * 1024];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_DOWNLOAD_BYTES) return null;
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private File cacheFile(String path) {
        return new File(diskCacheDirectory, sha256(path) + ".png");
    }

    private static String localAssetPath(String path) {
        if (path == null) return null;
        if (path.startsWith("texture/")) {
            return "assets/minecraft/textures/"
                    + path.substring("texture/".length());
        }
        if (path.startsWith("block/")) {
            return "assets/minecraft/textures/" + path;
        }
        if (path.startsWith("container_background/")) {
            return "assets/minecraft/textures/gui/container/"
                    + path.substring("container_background/".length());
        }
        return "assets/minecraft/textures/gui/sprites/" + path;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                result.append(String.format(
                        Locale.ROOT, "%02x", item & 0xff));
            }
            return result.toString();
        } catch (Exception ignored) {
            return Integer.toHexString(value.hashCode());
        }
    }

    interface Target {
        void onGuiTextureLoaded(String path, Bitmap bitmap);
    }
}
