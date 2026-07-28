package com.dudal.minecraftchat.ui;

import org.junit.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class MinecraftContainerLayout26_2Test {
    @Test
    public void mapsEveryProtocolMenuToAnOfficialTexture() {
        String[] types = {
                "GENERIC_9X1", "GENERIC_9X2", "GENERIC_9X3",
                "GENERIC_9X4", "GENERIC_9X5", "GENERIC_9X6",
                "GENERIC_3X3", "CRAFTER_3x3", "ANVIL", "BEACON",
                "BLAST_FURNACE", "BREWING_STAND", "CRAFTING",
                "ENCHANTMENT", "FURNACE", "GRINDSTONE", "HOPPER",
                "LECTERN", "LOOM", "MERCHANT", "SHULKER_BOX",
                "SMITHING", "SMOKER", "CARTOGRAPHY", "STONECUTTER"
        };
        for (String type : types) {
            MinecraftContainerLayout26_2.Layout layout =
                    MinecraftContainerLayout26_2.forContainer(type, 27);
            assertTrue(type, layout.texturePath().startsWith(
                    "container_background/"));
            assertTrue(type, layout.width() > 0 && layout.height() > 0);
            assertTrue(type, layout.slots().size() >= 37);
        }
    }

    @Test
    public void keepsCorrectSmithingAndStonecutterProtocolSlots() {
        Set<Integer> smithing = MinecraftContainerLayout26_2
                .forContainer("SMITHING", 4).slots().stream()
                .map(MinecraftContainerLayout26_2.SlotPosition::slot)
                .collect(Collectors.toSet());
        assertTrue(smithing.containsAll(Set.of(0, 1, 2, 3, 4, 39)));

        Set<Integer> stonecutter = MinecraftContainerLayout26_2
                .forContainer("STONECUTTER", 2).slots().stream()
                .map(MinecraftContainerLayout26_2.SlotPosition::slot)
                .collect(Collectors.toSet());
        assertTrue(stonecutter.containsAll(Set.of(0, 1, 2, 37)));
    }

    @Test
    public void composesLargeChestWithoutMovingItsPlayerSlots() {
        MinecraftContainerLayout26_2.Layout large =
                MinecraftContainerLayout26_2.forContainer(
                        "GENERIC_9X6", 54);
        assertEquals(6, large.genericRows());
        assertEquals(222, large.height());
        assertEquals(90, large.slots().size());
        MinecraftContainerLayout26_2.SlotPosition firstPlayer =
                large.slots().stream().filter(slot -> slot.slot() == 54)
                        .findFirst().orElseThrow();
        assertEquals(7, firstPlayer.x());
        assertEquals(139, firstPlayer.y());
    }

    @Test
    public void creativeInventoryUsesVanilla26_2SlotCoordinates() {
        MinecraftContainerLayout26_2.Layout inventory =
                MinecraftContainerLayout26_2.creativeInventory();
        assertEquals("container_background/creative_inventory/"
                + "tab_inventory.png", inventory.texturePath());
        assertEquals(195, inventory.width());
        assertEquals(200, inventory.height());
        MinecraftContainerLayout26_2.SlotPosition helmet =
                inventory.slots().stream()
                        .filter(slot -> slot.slot() == 5)
                        .findFirst().orElseThrow();
        assertEquals(53, helmet.x());
        assertEquals(37, helmet.y());
        MinecraftContainerLayout26_2.SlotPosition firstMain =
                inventory.slots().stream()
                        .filter(slot -> slot.slot() == 9)
                        .findFirst().orElseThrow();
        assertEquals(8, firstMain.x());
        assertEquals(85, firstMain.y());
        MinecraftContainerLayout26_2.SlotPosition firstHotbar =
                inventory.slots().stream()
                        .filter(slot -> slot.slot() == 36)
                        .findFirst().orElseThrow();
        assertEquals(8, firstHotbar.x());
        assertEquals(143, firstHotbar.y());
        MinecraftContainerLayout26_2.SlotPosition destroy =
                inventory.slots().stream()
                        .filter(slot -> slot.slot()
                                == MinecraftContainerLayout26_2
                                .CREATIVE_DESTROY_SLOT)
                        .findFirst().orElseThrow();
        assertEquals(173, destroy.x());
        assertEquals(112, destroy.y());
    }

    @Test
    public void placesSmithingAndAnvilTitlesAwayFromTheirHammerArt() {
        MinecraftContainerLayout26_2.Layout smithing =
                MinecraftContainerLayout26_2.forContainer(
                        "SMITHING", 4);
        MinecraftContainerLayout26_2.Layout anvil =
                MinecraftContainerLayout26_2.forContainer(
                        "ANVIL", 3);

        assertEquals(60, smithing.titleX());
        assertEquals(21, smithing.titleBaseline());
        assertEquals(60, anvil.titleX());
        assertEquals(14, anvil.titleBaseline());
    }
}
