package com.dudal.minecraftchat.protocol;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Complete Minecraft Java 26.2 Korean client translations.
 *
 * <p>The server can place a translation key inside a plain text argument. A
 * regular Minecraft client resolves that value through its language table, so
 * this app needs the same fallback in addition to translating the outer
 * component.</p>
 */
final class KoreanTranslations26_2 {
    private static final String RESOURCE = "minecraft_ko_kr_26_2.json";
    private static final Type TRANSLATION_MAP_TYPE =
            new TypeToken<Map<String, String>>() {}.getType();

    private KoreanTranslations26_2() {}

    static String get(String key) {
        return Holder.TRANSLATIONS.get(key);
    }

    static int size() {
        return Holder.TRANSLATIONS.size();
    }

    private static Map<String, String> load() {
        try (InputStream stream =
                     KoreanTranslations26_2.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) return Map.of();
            try (InputStreamReader reader =
                         new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                Map<String, String> parsed =
                        new Gson().fromJson(reader, TRANSLATION_MAP_TYPE);
                if (parsed == null || parsed.isEmpty()) return Map.of();
                return Collections.unmodifiableMap(new HashMap<>(parsed));
            }
        } catch (IOException | RuntimeException ignored) {
            return Map.of();
        }
    }

    private static final class Holder {
        private static final Map<String, String> TRANSLATIONS = load();
    }
}
