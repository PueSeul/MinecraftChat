package com.dudal.minecraftchat.protocol;

/** Client-side guard for slots whose item predicate is known in vanilla. */
public final class ContainerSlotRules26_2 {
    private ContainerSlotRules26_2() {
    }

    public static boolean accepts(
            ContainerInventorySnapshot snapshot,
            int targetSlot, String itemIdentifier) {
        if (snapshot == null || targetSlot < 0) return false;
        if (targetSlot >= snapshot.getSlots().size()) return true;
        String path = path(itemIdentifier);
        return switch (snapshot.getMenuType()) {
            case "SMITHING" -> switch (targetSlot) {
                case 0 -> path.endsWith("_smithing_template");
                case 1 -> !path.endsWith("_smithing_template")
                        && !isSmithingMaterial(path);
                case 2 -> isSmithingMaterial(path);
                default -> false;
            };
            case "LOOM" -> switch (targetSlot) {
                case 0 -> path.endsWith("_banner");
                case 1 -> path.endsWith("_dye");
                case 2 -> path.endsWith("_banner_pattern");
                default -> false;
            };
            case "ANVIL" -> targetSlot < 2;
            case "GRINDSTONE" -> targetSlot < 2;
            case "CRAFTING" -> targetSlot > 0;
            case "STONECUTTER" -> targetSlot == 0;
            case "CARTOGRAPHY" -> switch (targetSlot) {
                case 0 -> path.equals("filled_map");
                case 1 -> path.equals("paper")
                        || path.equals("map")
                        || path.equals("glass_pane");
                default -> false;
            };
            case "FURNACE", "SMOKER", "BLAST_FURNACE" -> targetSlot < 2;
            default -> true;
        };
    }

    private static boolean isSmithingMaterial(String path) {
        return path.endsWith("_ingot")
                || path.endsWith("_crystal")
                || path.endsWith("_shard")
                || path.endsWith("_gem")
                || path.equals("diamond")
                || path.equals("emerald")
                || path.equals("quartz");
    }

    private static String path(String identifier) {
        if (identifier == null) return "";
        int separator = identifier.indexOf(':');
        return separator < 0 ? identifier
                : identifier.substring(separator + 1);
    }
}
