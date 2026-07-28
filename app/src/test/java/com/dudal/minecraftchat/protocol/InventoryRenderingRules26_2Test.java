package com.dudal.minecraftchat.protocol;

import org.junit.Test;
import org.junit.BeforeClass;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class InventoryRenderingRules26_2Test {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void durabilityIsOnlyVisibleAfterDamage() {
        InventorySlotView pristine = new InventorySlotView(
                0, 1, 1, "minecraft:diamond_pickaxe",
                1561, 0, false, -1);
        InventorySlotView damaged = new InventorySlotView(
                0, 1, 1, "minecraft:diamond_pickaxe",
                1561, 100, false, -1);
        assertFalse(pristine.hasVisibleDurability());
        assertTrue(damaged.hasVisibleDurability());
        assertTrue(damaged.getRemainingDurabilityFraction() < 1F);
    }

    @Test
    public void creativePickerUsesServerAcceptedStackSizes() {
        assertEquals(64, ItemStackRules26_2.creativePickAmount(
                "minecraft:stone"));
        assertEquals(16, ItemStackRules26_2.creativePickAmount(
                "minecraft:ender_pearl"));
        assertEquals(1, ItemStackRules26_2.creativePickAmount(
                "minecraft:diamond_sword"));
        assertEquals(1, ItemStackRules26_2.creativePickAmount(
                "minecraft:iron_chestplate"));
    }

    @Test
    public void creativeBannerUsesItsServerAcceptedMaximum() {
        int bannerId = findItem("white_banner");
        InventorySlotView banner = InventorySlotView.creative(
                CreativeInventoryCatalog26_2.DISPLAY_SLOT_BASE,
                bannerId, 1);
        ItemStack stack = banner.toCreativeItemStack(
                ItemStackRules26_2.creativePickAmount(
                        "minecraft:white_banner"));

        assertEquals(16, ItemStackRules26_2.maxStackSize(
                new ItemStack(bannerId, 1)));
        assertEquals(16, stack.getAmount());
        assertEquals(null, stack.getDataComponentsPatch());
    }

    @Test
    public void smithingAndLoomRejectInvalidSpecialSlots() {
        ContainerInventorySnapshot smithing = snapshot("SMITHING", 4);
        assertTrue(ContainerSlotRules26_2.accepts(
                smithing, 0, "minecraft:coast_armor_trim_smithing_template"));
        assertFalse(ContainerSlotRules26_2.accepts(
                smithing, 0, "minecraft:diamond_helmet"));
        assertFalse(ContainerSlotRules26_2.accepts(
                smithing, 3, "minecraft:diamond_helmet"));

        ContainerInventorySnapshot loom = snapshot("LOOM", 4);
        assertTrue(ContainerSlotRules26_2.accepts(
                loom, 0, "minecraft:white_banner"));
        assertTrue(ContainerSlotRules26_2.accepts(
                loom, 1, "minecraft:red_dye"));
        assertFalse(ContainerSlotRules26_2.accepts(
                loom, 2, "minecraft:diamond_helmet"));
    }

    @Test
    public void cartographyAcceptsVanillaInputsAndRejectsItsOutput() {
        ContainerInventorySnapshot cartography =
                snapshot("CARTOGRAPHY", 3);
        assertTrue(ContainerSlotRules26_2.accepts(
                cartography, 0, "minecraft:filled_map"));
        assertFalse(ContainerSlotRules26_2.accepts(
                cartography, 0, "minecraft:map"));
        assertTrue(ContainerSlotRules26_2.accepts(
                cartography, 1, "minecraft:map"));
        assertTrue(ContainerSlotRules26_2.accepts(
                cartography, 1, "minecraft:paper"));
        assertTrue(ContainerSlotRules26_2.accepts(
                cartography, 1, "minecraft:glass_pane"));
        assertFalse(ContainerSlotRules26_2.accepts(
                cartography, 2, "minecraft:filled_map"));
    }

    private static ContainerInventorySnapshot snapshot(
            String menu, int slotCount) {
        java.util.ArrayList<InventorySlotView> slots = new java.util.ArrayList<>();
        for (int slot = 0; slot < slotCount; slot++) {
            slots.add(InventorySlotView.empty(slot));
        }
        return new ContainerInventorySnapshot(
                true, 1, "", menu, 9,
                slots, List.of(), false, false,
                "", -1, 0, 0);
    }

    private static int findItem(String suffix) {
        for (int item = 0; item < ItemIdentifiers26_2.size(); item++) {
            if (ItemIdentifiers26_2.identifier(item).endsWith(suffix)) {
                return item;
            }
        }
        throw new AssertionError("Missing item: " + suffix);
    }
}
