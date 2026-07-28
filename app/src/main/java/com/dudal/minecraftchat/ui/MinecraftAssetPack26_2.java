package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Fast local access to the exact vanilla 26.2 item/model/texture assets. */
final class MinecraftAssetPack26_2 {
    private static final String LOG_TAG = "MinecraftAssets";
    private static final String RESOURCE =
            "/com/dudal/minecraftchat/ui/minecraft_assets_26_2.zip";
    private static final String CACHE_NAME =
            "minecraft-assets-26_2-r2.zip";
    private static final String LEGACY_CACHE_NAME =
            "minecraft-assets-26_2-r1.zip";
    private static volatile MinecraftAssetPack26_2 instance;

    private final ZipFile archive;

    static MinecraftAssetPack26_2 get(Context context) {
        MinecraftAssetPack26_2 current = instance;
        if (current != null) return current;
        synchronized (MinecraftAssetPack26_2.class) {
            if (instance == null) {
                instance = new MinecraftAssetPack26_2(
                        context.getApplicationContext());
            }
            return instance;
        }
    }

    private MinecraftAssetPack26_2(Context context) {
        ZipFile opened = null;
        File cached = new File(context.getCacheDir(), CACHE_NAME);
        try {
            if (!cached.isFile() || cached.length() == 0L) {
                File temporary = new File(cached.getPath() + ".tmp");
                try (InputStream input = MinecraftAssetPack26_2.class
                        .getResourceAsStream(RESOURCE);
                     FileOutputStream output = new FileOutputStream(temporary)) {
                    if (input == null) {
                        throw new IllegalStateException(
                                "Bundled 26.2 asset pack is missing");
                    }
                    byte[] buffer = new byte[32 * 1024];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        output.write(buffer, 0, read);
                    }
                }
                if (!temporary.renameTo(cached)) {
                    throw new IllegalStateException(
                            "Unable to activate the 26.2 asset pack");
                }
            }
            opened = new ZipFile(cached);
            // The application cache survives an APK replacement. Remove the
            // previous pack only after the new bundled revision opened, so an
            // update cannot keep serving stale or incomplete item models.
            new File(context.getCacheDir(), LEGACY_CACHE_NAME).delete();
        } catch (Exception error) {
            Log.w(LOG_TAG, "Unable to open bundled assets", error);
        }
        archive = opened;
    }

    byte[] read(String path, int maximumBytes) {
        if (archive == null || path == null
                || !path.matches("[a-z0-9_./-]+")) {
            return null;
        }
        try {
            ZipEntry entry = archive.getEntry(path);
            if (entry == null || entry.isDirectory()
                    || entry.getSize() > maximumBytes) {
                return null;
            }
            int initial = entry.getSize() > 0
                    ? (int) entry.getSize() : 4 * 1024;
            try (InputStream input = archive.getInputStream(entry);
                 ByteArrayOutputStream output =
                         new ByteArrayOutputStream(initial)) {
                byte[] buffer = new byte[8 * 1024];
                int total = 0;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > maximumBytes) return null;
                    output.write(buffer, 0, read);
                }
                return output.toByteArray();
            }
        } catch (Exception error) {
            Log.w(LOG_TAG, "Unable to read " + path, error);
            return null;
        }
    }
}
