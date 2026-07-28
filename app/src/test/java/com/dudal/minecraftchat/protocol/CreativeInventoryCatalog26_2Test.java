package com.dudal.minecraftchat.protocol;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class CreativeInventoryCatalog26_2Test {
    @org.junit.BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void officialCategoryListsLoadFromBundledData() {
        assertContains(CreativeInventoryCatalog26_2.BUILDING_BLOCKS,
                "oak_log");
        assertContains(CreativeInventoryCatalog26_2.COLORED_BLOCKS,
                "white_wool");
        assertContains(CreativeInventoryCatalog26_2.REDSTONE_BLOCKS,
                "repeater");
        assertContains(CreativeInventoryCatalog26_2.COMBAT,
                "netherite_sword");
        assertContains(CreativeInventoryCatalog26_2.SPAWN_EGGS,
                "creeper_spawn_egg");
    }

    @Test
    public void searchExcludesAirAndMatchesIdentifier() {
        List<InventorySlotView> result = CreativeInventoryCatalog26_2.page(
                CreativeInventoryCatalog26_2.SEARCH,
                "diamond_sword", 0, 45);
        assertTrue(result.stream().anyMatch(item ->
                item.getIdentifier().equals("diamond_sword")));
        assertFalse(result.stream().anyMatch(item ->
                item.getIdentifier().equals("air")));
    }

    @Test
    public void coloredTabUsesVanillaMaterialThenDyeOrder() {
        List<InventorySlotView> items = CreativeInventoryCatalog26_2.page(
                CreativeInventoryCatalog26_2.COLORED_BLOCKS,
                "", 0, 40);
        assertEquals("white_wool", items.get(0).getIdentifier());
        assertEquals("light_gray_wool", items.get(1).getIdentifier());
        assertEquals("pink_wool", items.get(15).getIdentifier());
        assertEquals("white_carpet", items.get(16).getIdentifier());
        assertEquals("pink_carpet", items.get(31).getIdentifier());
        assertEquals("terracotta", items.get(32).getIdentifier());
        assertEquals("white_terracotta", items.get(33).getIdentifier());
    }

    @Test
    public void foodTabContainsEveryOfficialPotionVariantWithNamesAndColors() {
        List<InventorySlotView> items = CreativeInventoryCatalog26_2.page(
                CreativeInventoryCatalog26_2.FOOD, "", 0, 1_000);
        List<InventorySlotView> potions = items.stream()
                .filter(item -> !item.getPotionKey().isBlank())
                .toList();

        assertEquals(138, potions.size());
        InventorySlotView regular = potions.stream()
                .filter(item -> item.getIdentifier().equals("potion"))
                .filter(item -> item.getPotionKey().equals(
                        "minecraft:night_vision"))
                .findFirst().orElseThrow();
        InventorySlotView longVersion = potions.stream()
                .filter(item -> item.getPotionKey().equals(
                        "minecraft:long_night_vision"))
                .findFirst().orElseThrow();
        assertTrue(regular.getDisplayName().contains("야간 투시"));
        assertTrue(longVersion.getDisplayName().contains("지속시간 연장"));
        assertEquals(0xc2ff66, regular.getPotionColor());
    }

    @Test
    public void ingredientsTabContainsEveryNamedEnchantedBook() {
        List<InventorySlotView> books = CreativeInventoryCatalog26_2.page(
                CreativeInventoryCatalog26_2.INGREDIENTS,
                        "", 0, 1_000).stream()
                .filter(item -> item.getIdentifier().equals(
                        "enchanted_book"))
                .toList();

        assertEquals(43, books.size());
        assertEquals(43, new HashSet<>(books.stream()
                .map(InventorySlotView::getStoredEnchantmentKey)
                .toList()).size());
        assertTrue(books.stream().allMatch(item ->
                item.getDisplayName().startsWith("마법이 부여된 책 · ")
                        && item.getStoredEnchantmentLevel() > 0));
        assertTrue(books.stream().anyMatch(item ->
                item.getDisplayName().contains("효율 V")));
    }

    @Test
    public void operatorTabKeepsEveryStatefulVariantDistinct() {
        List<InventorySlotView> items = CreativeInventoryCatalog26_2.page(
                CreativeInventoryCatalog26_2.OPERATOR, "", 0, 1_000);
        List<InventorySlotView> lights = items.stream()
                .filter(item -> item.getIdentifier().equals("light"))
                .toList();
        List<InventorySlotView> tests = items.stream()
                .filter(item -> item.getIdentifier().equals("test_block"))
                .toList();
        List<InventorySlotView> paintings = items.stream()
                .filter(item -> !item.getPaintingKey().isBlank())
                .toList();

        assertEquals(16, lights.size());
        assertEquals("15", lights.get(0).getBlockState().get("level"));
        assertEquals("0", lights.get(15).getBlockState().get("level"));
        assertEquals(4, tests.size());
        assertTrue(tests.stream().anyMatch(item ->
                item.getBlockState().equals(Map.of("mode", "fail"))));
        assertEquals(51, paintings.size());
        assertTrue(paintings.stream().allMatch(item ->
                item.getDisplayName().contains(" · ")));
    }

    private static void assertContains(int tab, String identifier) {
        List<InventorySlotView> items = CreativeInventoryCatalog26_2.page(
                tab, "", 0, 1_000);
        assertTrue(identifier, items.stream().anyMatch(item ->
                item.getIdentifier().equals(identifier)));
    }
}
