package com.dudal.minecraftchat.protocol;

/** Vanilla default max-damage values used when an unchanged component is omitted. */
final class ItemDurability26_2 {
    private ItemDurability26_2() {
    }

    static int maximum(String identifier) {
        String path = path(identifier);
        if (path.isEmpty()) return 0;
        return switch (path) {
            case "shears" -> 238;
            case "flint_and_steel" -> 64;
            case "fishing_rod" -> 64;
            case "bow" -> 384;
            case "crossbow" -> 465;
            case "trident" -> 250;
            case "shield" -> 336;
            case "elytra" -> 432;
            case "brush" -> 64;
            case "mace" -> 500;
            case "carrot_on_a_stick", "warped_fungus_on_a_stick" -> 25;
            case "turtle_helmet" -> 275;
            case "wolf_armor" -> 64;
            default -> materialDurability(path);
        };
    }

    private static int materialDurability(String path) {
        String material = material(path);
        if (material.isEmpty()) return 0;
        String piece = piece(path);
        if (piece.isEmpty()) return 0;
        if (piece.equals("helmet")) return armor(material,
                55, 165, 77, 363, 407, 121);
        if (piece.equals("chestplate")) return armor(material,
                80, 240, 112, 528, 592, 176);
        if (piece.equals("leggings")) return armor(material,
                75, 225, 105, 495, 555, 165);
        if (piece.equals("boots")) return armor(material,
                65, 195, 91, 429, 481, 143);
        return switch (material) {
            case "wooden" -> 59;
            case "stone" -> 131;
            case "iron" -> 250;
            case "golden" -> 32;
            case "diamond" -> 1561;
            case "netherite" -> 2031;
            case "copper" -> 190;
            default -> 0;
        };
    }

    private static int armor(
            String material, int leather, int iron, int gold,
            int diamond, int netherite, int copper) {
        return switch (material) {
            case "leather" -> leather;
            case "chainmail", "iron" -> iron;
            case "golden" -> gold;
            case "diamond" -> diamond;
            case "netherite" -> netherite;
            case "copper" -> copper;
            default -> 0;
        };
    }

    private static String material(String path) {
        for (String material : new String[]{
                "netherite", "diamond", "chainmail", "leather",
                "copper", "golden", "wooden", "stone", "iron"}) {
            if (path.startsWith(material + "_")) return material;
        }
        return "";
    }

    private static String piece(String path) {
        for (String piece : new String[]{
                "helmet", "chestplate", "leggings", "boots",
                "sword", "pickaxe", "axe", "shovel", "hoe", "spear"}) {
            if (path.endsWith("_" + piece)) return piece;
        }
        return "";
    }

    private static String path(String identifier) {
        if (identifier == null) return "";
        int separator = identifier.indexOf(':');
        return separator >= 0 ? identifier.substring(separator + 1) : identifier;
    }
}
