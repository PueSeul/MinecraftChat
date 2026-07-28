package com.dudal.minecraftchat.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Exact vanilla 26.2 GUI-pixel positions for inventory menu slots. */
public final class MinecraftContainerLayout26_2 {
    private static final int SLOT_SIZE = 18;
    public static final int CREATIVE_DESTROY_SLOT = 60_000;

    private MinecraftContainerLayout26_2() {
    }

    public record SlotPosition(int slot, int x, int y) {
    }

    public record Layout(
            String texturePath,
            int width,
            int height,
            int genericRows,
            int titleX,
            int titleBaseline,
            int inventoryLabelX,
            int inventoryLabelBaseline,
            List<SlotPosition> slots) {
        public Layout {
            slots = List.copyOf(slots);
        }

        public int slotSize() {
            return SLOT_SIZE;
        }

        public boolean isComposedGenericScreen() {
            return genericRows > 0;
        }
    }

    public static Layout forContainer(
            String rawType, int containerSlotCount) {
        String type = rawType == null
                ? "GENERIC_9X3"
                : rawType.toUpperCase(Locale.ROOT);
        return switch (type) {
            case "GENERIC_9X1" -> generic(1);
            case "GENERIC_9X2" -> generic(2);
            case "GENERIC_9X4" -> generic(4);
            case "GENERIC_9X5" -> generic(5);
            case "GENERIC_9X6" -> generic(6);
            case "GENERIC_3X3" -> dispenser();
            case "CRAFTER_3X3" -> crafter();
            case "ANVIL" -> anvil();
            case "BEACON" -> beacon();
            case "BLAST_FURNACE" -> furnace("blast_furnace.png");
            case "BREWING_STAND" -> brewingStand();
            case "CRAFTING" -> craftingTable();
            case "ENCHANTMENT" -> enchantingTable();
            case "FURNACE" -> furnace("furnace.png");
            case "GRINDSTONE" -> grindstone();
            case "HOPPER" -> hopper();
            case "LECTERN" -> lectern();
            case "LOOM" -> loom();
            case "MERCHANT" -> merchant();
            case "SHULKER_BOX" -> shulkerBox();
            case "SMITHING" -> smithing();
            case "SMOKER" -> furnace("smoker.png");
            case "CARTOGRAPHY" -> cartography();
            case "STONECUTTER" -> stonecutter();
            default -> containerSlotCount > 0
                    && containerSlotCount % 9 == 0
                    ? generic(Math.max(1,
                    Math.min(6, containerSlotCount / 9)))
                    : generic(3);
        };
    }

    public static Layout playerInventory() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 153, 27));
        slots.add(new SlotPosition(1, 97, 17));
        slots.add(new SlotPosition(2, 115, 17));
        slots.add(new SlotPosition(3, 97, 35));
        slots.add(new SlotPosition(4, 115, 35));
        for (int slot = 5; slot <= 8; slot++) {
            slots.add(new SlotPosition(slot, 7, 7 + (slot - 5) * 18));
        }
        slots.add(new SlotPosition(45, 76, 61));
        addPlayerInventory(slots, 9, 7, 83);
        return fixed("inventory.png", 176, 166,
                86, 16, 7, 77, slots);
    }

    /** Search tab of the original 26.2 creative inventory screen. */
    public static Layout creativeItems(List<Integer> displaySlots) {
        return creativeItems(displaySlots, true);
    }

    /** Original 26.2 creative item/search background and slot positions. */
    public static Layout creativeItems(
            List<Integer> displaySlots, boolean searchTab) {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        int count = Math.min(45,
                displaySlots == null ? 0 : displaySlots.size());
        for (int index = 0; index < count; index++) {
            slots.add(new SlotPosition(
                    displaySlots.get(index),
                    8 + index % 9 * 18,
                    49 + index / 9 * 18));
        }
        for (int index = 0; index < 9; index++) {
            slots.add(new SlotPosition(36 + index,
                    8 + index * 18, 143));
        }
        return fixed("creative_inventory/"
                        + (searchTab ? "tab_item_search.png" : "tab_items.png"),
                195, 200, 0, 0, 0, 0, slots);
    }

    /**
     * Vanilla 26.2 creative inventory tab. Coordinates below are the
     * positions assigned by CreativeModeInventoryScreen, shifted down by
     * the 32 GUI pixels reserved for the top creative tabs.
     */
    public static Layout creativeInventory() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        for (int slot = 5; slot <= 8; slot++) {
            int equipmentIndex = slot - 5;
            slots.add(new SlotPosition(slot,
                    53 + equipmentIndex / 2 * 54,
                    37 + equipmentIndex % 2 * 27));
        }
        slots.add(new SlotPosition(45, 34, 51));
        addGrid(slots, 9, 9, 3, 8, 85);
        addGrid(slots, 36, 9, 1, 8, 143);
        // CreativeModeInventoryScreen places its destroy-item slot directly
        // over the red X painted into tab_inventory.png.
        slots.add(new SlotPosition(CREATIVE_DESTROY_SLOT, 173, 112));
        return fixed("creative_inventory/tab_inventory.png",
                195, 200, 0, 0, 0, 0, slots);
    }

    private static Layout generic(int rows) {
        int safeRows = Math.max(1, Math.min(6, rows));
        ArrayList<SlotPosition> slots = new ArrayList<>();
        addGrid(slots, 0, 9, safeRows, 7, 17);
        int playerY = safeRows * 18 + 31;
        addPlayerInventory(slots, safeRows * 9, 7, playerY);
        return new Layout(
                background("generic_54.png"),
                176, 114 + safeRows * 18, safeRows,
                8, 14, 8, playerY - 7,
                slots);
    }

    private static Layout shulkerBox() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        addGrid(slots, 0, 9, 3, 7, 17);
        addPlayerInventory(slots, 27, 7, 83);
        return fixed("shulker_box.png", 176, 166,
                8, 14, 8, 76, slots);
    }

    private static Layout dispenser() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        addGrid(slots, 0, 3, 3, 61, 16);
        addPlayerInventory(slots, 9, 7, 83);
        return standard("dispenser.png", slots);
    }

    private static Layout crafter() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        addGrid(slots, 0, 3, 3, 26, 17);
        slots.add(new SlotPosition(9, 134, 35));
        addPlayerInventory(slots, 10, 7, 83);
        return standard("crafter.png", slots);
    }

    private static Layout craftingTable() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 123, 34));
        addGrid(slots, 1, 3, 3, 29, 16);
        addPlayerInventory(slots, 10, 7, 83);
        return standard("crafting_table.png", slots);
    }

    private static Layout anvil() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 26, 46));
        slots.add(new SlotPosition(1, 75, 46));
        slots.add(new SlotPosition(2, 133, 46));
        addPlayerInventory(slots, 3, 7, 83);
        // Keep the title above the rename field instead of over the hammer
        // illustration on the left side of the vanilla texture.
        return fixed("anvil.png", 176, 166,
                60, 14, 8, 76, slots);
    }

    private static Layout furnace(String texture) {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 55, 16));
        slots.add(new SlotPosition(1, 55, 52));
        slots.add(new SlotPosition(2, 115, 34));
        addPlayerInventory(slots, 3, 7, 83);
        return standard(texture, slots);
    }

    private static Layout brewingStand() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 56, 51));
        slots.add(new SlotPosition(1, 79, 58));
        slots.add(new SlotPosition(2, 102, 51));
        slots.add(new SlotPosition(3, 79, 17));
        slots.add(new SlotPosition(4, 17, 17));
        addPlayerInventory(slots, 5, 7, 83);
        return standard("brewing_stand.png", slots);
    }

    private static Layout enchantingTable() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 14, 46));
        slots.add(new SlotPosition(1, 34, 46));
        addPlayerInventory(slots, 2, 7, 83);
        return standard("enchanting_table.png", slots);
    }

    private static Layout grindstone() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 49, 19));
        slots.add(new SlotPosition(1, 49, 40));
        slots.add(new SlotPosition(2, 128, 33));
        addPlayerInventory(slots, 3, 7, 83);
        return standard("grindstone.png", slots);
    }

    private static Layout hopper() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        addGrid(slots, 0, 5, 1, 43, 19);
        addPlayerInventory(slots, 5, 7, 50);
        return fixed("hopper.png", 176, 133,
                8, 14, 8, 43, slots);
    }

    private static Layout cartography() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 14, 14));
        slots.add(new SlotPosition(1, 14, 51));
        slots.add(new SlotPosition(2, 145, 39));
        addPlayerInventory(slots, 3, 7, 83);
        return standard("cartography_table.png", slots);
    }

    private static Layout loom() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 12, 25));
        slots.add(new SlotPosition(1, 32, 25));
        slots.add(new SlotPosition(2, 22, 44));
        slots.add(new SlotPosition(3, 143, 58));
        addPlayerInventory(slots, 4, 7, 83);
        return standard("loom.png", slots);
    }

    private static Layout stonecutter() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 19, 32));
        slots.add(new SlotPosition(1, 143, 33));
        for (int index = 0; index < 12; index++) {
            slots.add(new SlotPosition(20_000 + index,
                    52 + index % 4 * 18,
                    14 + index / 4 * 18));
        }
        addPlayerInventory(slots, 2, 7, 83);
        return standard("stonecutter.png", slots);
    }

    private static Layout smithing() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 7, 47));
        slots.add(new SlotPosition(1, 25, 47));
        slots.add(new SlotPosition(2, 43, 47));
        slots.add(new SlotPosition(3, 97, 47));
        addPlayerInventory(slots, 4, 7, 83);
        // The vanilla hammer occupies the upper-left header. Place the
        // translated title beside it and vertically align both.
        return fixed("smithing.png", 176, 166,
                60, 21, 8, 76, slots);
    }

    private static Layout beacon() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 135, 109));
        addPlayerInventory(slots, 1, 35, 136);
        return fixed("beacon.png", 230, 219,
                10, 14, 36, 130, slots);
    }

    private static Layout merchant() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 135, 36));
        slots.add(new SlotPosition(1, 161, 36));
        slots.add(new SlotPosition(2, 219, 36));
        addPlayerInventory(slots, 3, 107, 83);
        return fixed("villager.png", 276, 166,
                108, 14, 108, 76, slots);
    }

    private static Layout lectern() {
        ArrayList<SlotPosition> slots = new ArrayList<>();
        slots.add(new SlotPosition(0, 76, 61));
        addPlayerInventory(slots, 1, 7, 83);
        return standard("inventory.png", slots);
    }

    private static Layout standard(
            String texture, List<SlotPosition> slots) {
        return fixed(texture, 176, 166,
                8, 14, 8, 76, slots);
    }

    private static Layout fixed(
            String texture, int width, int height,
            int titleX, int titleBaseline,
            int inventoryX, int inventoryBaseline,
            List<SlotPosition> slots) {
        return new Layout(background(texture), width, height, 0,
                titleX, titleBaseline,
                inventoryX, inventoryBaseline, slots);
    }

    private static String background(String file) {
        return "container_background/" + file;
    }

    private static void addGrid(
            List<SlotPosition> result, int firstSlot,
            int columns, int rows, int x, int y) {
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                result.add(new SlotPosition(
                        firstSlot + row * columns + column,
                        x + column * SLOT_SIZE,
                        y + row * SLOT_SIZE));
            }
        }
    }

    private static void addPlayerInventory(
            List<SlotPosition> result, int firstSlot,
            int x, int y) {
        addGrid(result, firstSlot, 9, 3, x, y);
        addGrid(result, firstSlot + 27, 9, 1, x, y + 58);
    }
}
