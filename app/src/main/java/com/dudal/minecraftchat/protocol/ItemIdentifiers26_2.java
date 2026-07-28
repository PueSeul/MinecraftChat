package com.dudal.minecraftchat.protocol;

import android.content.Context;
import android.util.Log;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.data.MappingDataLoader;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.util.List;

final class ItemIdentifiers26_2 {
    private static volatile List<String> identifiers = List.of();

    private ItemIdentifiers26_2() {}

    static void initializeAndroidAssets(Context context) {
        if (!identifiers.isEmpty()) return;
        synchronized (ItemIdentifiers26_2.class) {
            if (!identifiers.isEmpty()) return;
            try (InputStream raw = context.getAssets().open(
                    "viaversion/data/identifiers-26.2.nbt");
                 BufferedInputStream input = new BufferedInputStream(raw)) {
                MappingDataLoader loader = MappingDataLoader.INSTANCE;
                CompoundTag data =
                        MappingDataLoader.MAPPINGS_READER.read(input);
                List<String> loaded =
                        loader.identifiersFromGlobalIds(data, "items");
                if (loaded == null || loaded.isEmpty()) {
                    throw new IllegalStateException(
                            "The 26.2 item registry is empty");
                }
                identifiers = List.copyOf(loaded);
                Log.i("MinecraftItemIds", "Loaded "
                        + identifiers.size() + " item identifiers");
            } catch (Throwable error) {
                Log.e("MinecraftItemIds",
                        "Unable to load the Android 26.2 item registry", error);
            }
        }
    }

    static String identifier(int itemId) {
        List<String> current = identifiers();
        if (itemId >= 0 && itemId < current.size()) {
            String identifier = current.get(itemId);
            if (identifier != null && !identifier.isBlank()) {
                return identifier;
            }
        }
        try {
            String identifier = MappingDataLoader.INSTANCE
                    .identifierFromGlobalId("items", itemId);
            if (identifier != null && !identifier.isBlank()) {
                return identifier;
            }
        } catch (Throwable ignored) {
            // The protocol runtime may still be starting. Keep a stable fallback.
        }
        return "item_" + itemId;
    }

    static int size() {
        return identifiers().size();
    }

    private static List<String> identifiers() {
        List<String> current = identifiers;
        if (!current.isEmpty()) return current;
        synchronized (ItemIdentifiers26_2.class) {
            if (!identifiers.isEmpty()) return identifiers;
            try {
                MappingDataLoader loader = MappingDataLoader.INSTANCE;
                CompoundTag data = loader.loadNBT("identifiers-26.2.nbt");
                List<String> loaded =
                        loader.identifiersFromGlobalIds(data, "items");
                identifiers = loaded == null
                        ? List.of() : List.copyOf(loaded);
            } catch (Throwable ignored) {
                identifiers = List.of();
            }
            return identifiers;
        }
    }
}
