package com.dudal.minecraftchat.protocol;

import org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Runtime ids assigned by the connected server's 26.2 registry packets. */
final class DynamicRegistryIds26_2 {
    private static final Map<String, RegistryIds> REGISTRIES =
            new ConcurrentHashMap<>();

    private DynamicRegistryIds26_2() {
    }

    static void update(String registry, List<RegistryEntry> entries) {
        if (registry == null || entries == null) return;
        HashMap<String, Integer> idsByKey = new HashMap<>();
        ArrayList<String> keysById = new ArrayList<>(entries.size());
        for (int id = 0; id < entries.size(); id++) {
            String key = entries.get(id).getId().asString();
            idsByKey.put(key, id);
            keysById.add(key);
        }
        REGISTRIES.put(registry,
                new RegistryIds(Map.copyOf(idsByKey), List.copyOf(keysById)));
    }

    static int idForKey(String registry, String key) {
        RegistryIds ids = REGISTRIES.get(registry);
        return ids == null ? -1 : ids.idsByKey().getOrDefault(key, -1);
    }

    static String keyForId(String registry, int id) {
        RegistryIds ids = REGISTRIES.get(registry);
        if (ids == null || id < 0 || id >= ids.keysById().size()) return "";
        return ids.keysById().get(id);
    }

    static void clear() {
        REGISTRIES.clear();
    }

    private record RegistryIds(
            Map<String, Integer> idsByKey, List<String> keysById) {
    }
}
