package com.dudal.minecraftchat.protocol;

/** Resolves the name shown by the official Korean 26.2 client. */
public final class MinecraftItemName26_2 {
    private MinecraftItemName26_2() {
    }

    public static String forIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) return "";
        int separator = identifier.indexOf(':');
        String namespace = separator >= 0
                ? identifier.substring(0, separator) : "minecraft";
        String path = separator >= 0
                ? identifier.substring(separator + 1) : identifier;
        String translated = KoreanTranslations26_2.get(
                "item." + namespace + "." + path);
        if (translated == null || translated.isBlank()) {
            translated = KoreanTranslations26_2.get(
                    "block." + namespace + "." + path);
        }
        if (translated != null && !translated.isBlank()) return translated;

        StringBuilder readable = new StringBuilder(path.length());
        boolean capitalize = true;
        for (int index = 0; index < path.length(); index++) {
            char value = path.charAt(index);
            if (value == '_') {
                readable.append(' ');
                capitalize = true;
            } else {
                readable.append(capitalize
                        ? Character.toUpperCase(value) : value);
                capitalize = false;
            }
        }
        return readable.toString();
    }
}
