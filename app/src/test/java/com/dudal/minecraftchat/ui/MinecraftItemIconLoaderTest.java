package com.dudal.minecraftchat.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;
import com.dudal.minecraftchat.protocol.BannerPatternView;

import org.junit.Test;

import java.util.Map;
import java.util.List;

public final class MinecraftItemIconLoaderTest {
    @Test
    public void identifiesAllVanillaAnvilDamageVariants() {
        assertTrue(MinecraftItemIconLoader.isVanillaAnvil(
                "minecraft:anvil"));
        assertTrue(MinecraftItemIconLoader.isVanillaAnvil(
                "minecraft:chipped_anvil"));
        assertTrue(MinecraftItemIconLoader.isVanillaAnvil(
                "minecraft:damaged_anvil"));
        assertFalse(MinecraftItemIconLoader.isVanillaAnvil(
                "minecraft:iron_block"));
    }

    @Test
    public void identifiesEveryShulkerBoxColorAsAThreeDimensionalBlock() {
        assertTrue(MinecraftItemIconLoader.isShulkerBox(
                "minecraft:shulker_box"));
        assertTrue(MinecraftItemIconLoader.isShulkerBox(
                "minecraft:purple_shulker_box"));
        assertFalse(MinecraftItemIconLoader.isShulkerBox(
                "minecraft:shulker_shell"));
    }

    @Test
    public void identifiesSpecialChestAndButtonInventoryModels() {
        assertTrue(MinecraftItemIconLoader.isChest("minecraft:chest"));
        assertTrue(MinecraftItemIconLoader.isChest(
                "minecraft:ender_chest"));
        assertTrue(MinecraftItemIconLoader.isChest(
                "minecraft:copper_chest"));
        assertTrue(MinecraftItemIconLoader.isChest(
                "minecraft:weathered_copper_chest"));
        assertTrue(MinecraftItemIconLoader.isChest(
                "minecraft:waxed_oxidized_copper_chest"));
        assertFalse(MinecraftItemIconLoader.isChest(
                "minecraft:oak_planks"));
        assertTrue(MinecraftItemIconLoader.isButton(
                "minecraft:oak_button"));
        assertTrue(MinecraftItemIconLoader.isButton(
                "minecraft:polished_blackstone_button"));
        assertFalse(MinecraftItemIconLoader.isButton(
                "minecraft:oak_planks"));
    }

    @Test
    public void resolvesTheBaseModelOfSpecialItemDefinitions() {
        String definition = "{\"type\":\"minecraft:special\","
                + "\"base\":\"minecraft:item/template_skull\","
                + "\"model\":{\"type\":\"minecraft:head\"}}";

        assertEquals("minecraft:item/template_skull",
                MinecraftItemIconLoader.findModelIdentifier(
                        JsonParser.parseString(definition)));
    }

    @Test
    public void identifiesEveryLayeredPotionItem() {
        assertTrue(MinecraftItemIconLoader.isPotionLayered(
                "minecraft:potion"));
        assertTrue(MinecraftItemIconLoader.isPotionLayered(
                "minecraft:splash_potion"));
        assertTrue(MinecraftItemIconLoader.isPotionLayered(
                "minecraft:lingering_potion"));
        assertTrue(MinecraftItemIconLoader.isPotionLayered(
                "minecraft:tipped_arrow"));
        assertFalse(MinecraftItemIconLoader.isPotionLayered(
                "minecraft:glass_bottle"));
    }

    @Test
    public void statefulItemDefinitionsSelectTheExactVanillaModel() {
        String light = "{\"type\":\"minecraft:select\"," +
                "\"block_state_property\":\"level\"," +
                "\"cases\":[" +
                "{\"when\":\"15\",\"model\":{" +
                "\"type\":\"minecraft:model\"," +
                "\"model\":\"minecraft:item/light_15\"}}]," +
                "\"fallback\":{\"type\":\"minecraft:model\"," +
                "\"model\":\"minecraft:item/light_0\"}}";

        assertEquals("minecraft:item/light_15",
                MinecraftItemIconLoader.findModelIdentifier(
                        JsonParser.parseString(light),
                        Map.of("level", "15")));
        assertEquals("minecraft:item/light_0",
                MinecraftItemIconLoader.findModelIdentifier(
                        JsonParser.parseString(light),
                        Map.of("level", "2")));
    }

    @Test
    public void potionTintAndBlockStateArePartOfTheIconCacheKey() {
        assertFalse(MinecraftItemIconLoader.iconKey(
                "minecraft:potion", 0xc2ff66).equals(
                MinecraftItemIconLoader.iconKey(
                        "minecraft:potion", 0xff0000)));
        assertFalse(MinecraftItemIconLoader.iconKey(
                "minecraft:light", -1, Map.of("level", "15")).equals(
                MinecraftItemIconLoader.iconKey(
                        "minecraft:light", -1,
                        Map.of("level", "0"))));
    }

    @Test
    public void orderedBannerLayersArePartOfTheIconCacheKey() {
        String blueBricks = MinecraftItemIconLoader.iconKey(
                "minecraft:white_banner", -1, Map.of(),
                List.of(new BannerPatternView(
                        "minecraft:bricks", 11)));
        String redBricks = MinecraftItemIconLoader.iconKey(
                "minecraft:white_banner", -1, Map.of(),
                List.of(new BannerPatternView(
                        "minecraft:bricks", 14)));
        String blueBorder = MinecraftItemIconLoader.iconKey(
                "minecraft:white_banner", -1, Map.of(),
                List.of(new BannerPatternView(
                        "minecraft:border", 11)));

        assertFalse(blueBricks.equals(redBricks));
        assertFalse(blueBricks.equals(blueBorder));
    }
}
