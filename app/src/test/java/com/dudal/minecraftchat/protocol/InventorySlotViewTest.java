package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;

import net.kyori.adventure.key.Key;

import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.BannerPatternLayer;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

public final class InventorySlotViewTest {
    @org.junit.BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void identifiesOnlyPlayerWearableItemsForDoubleTap() {
        assertTrue(new InventorySlotView(
                36, 1, 1, "minecraft:diamond_helmet")
                .isPlayerWearable());
        assertTrue(new InventorySlotView(
                36, 2, 1, "minecraft:elytra")
                .isPlayerWearable());
        assertTrue(new InventorySlotView(
                36, 3, 1, "minecraft:creeper_head")
                .isPlayerWearable());
        assertFalse(new InventorySlotView(
                36, 4, 1, "minecraft:diamond_sword")
                .isPlayerWearable());
        assertFalse(InventorySlotView.empty(36).isPlayerWearable());
        assertEquals(5, new InventorySlotView(
                36, 1, 1, "minecraft:diamond_helmet")
                .playerEquipmentSlot());
        assertEquals(6, new InventorySlotView(
                36, 2, 1, "minecraft:elytra")
                .playerEquipmentSlot());
        assertEquals(7, new InventorySlotView(
                36, 3, 1, "minecraft:iron_leggings")
                .playerEquipmentSlot());
        assertEquals(8, new InventorySlotView(
                36, 4, 1, "minecraft:leather_boots")
                .playerEquipmentSlot());
    }

    @Test
    public void resolvesOfficialKoreanItemAndBlockNames() {
        assertEquals("다이아몬드 검", new InventorySlotView(
                36, 1, 1, "minecraft:diamond_sword")
                .getDisplayName());
        assertEquals("하얀색 현수막", new InventorySlotView(
                36, 2, 1, "minecraft:white_banner")
                .getDisplayName());
    }

    @Test
    public void creativeVariantsUseIdsFromTheConnectedServerRegistry() {
        DynamicRegistryIds26_2.clear();
        DynamicRegistryIds26_2.update("minecraft:potion", List.of(
                new RegistryEntry(Key.key("minecraft:water"), null),
                new RegistryEntry(Key.key("minecraft:night_vision"), null)));
        DynamicRegistryIds26_2.update("minecraft:enchantment", List.of(
                new RegistryEntry(Key.key("minecraft:flame"), null),
                new RegistryEntry(Key.key("minecraft:efficiency"), null)));

        InventorySlotView potion = InventorySlotView.creativeVariant(
                10_000, 1, 1, "야간 투시의 물약",
                "minecraft:night_vision", 0xc2ff66,
                "", 0, Map.of(), "");
        ItemStack potionStack = potion.toCreativeItemStack(1);
        assertEquals(1, potionStack.getDataComponentsPatch()
                .get(DataComponentTypes.POTION_CONTENTS).getPotionId());

        InventorySlotView book = InventorySlotView.creativeVariant(
                10_001, 2, 1, "마법이 부여된 책 · 효율 V",
                "", -1, "minecraft:efficiency", 5,
                Map.of(), "");
        ItemStack bookStack = book.toCreativeItemStack(1);
        assertEquals(Integer.valueOf(5), bookStack.getDataComponentsPatch()
                .get(DataComponentTypes.STORED_ENCHANTMENTS)
                .getEnchantments().get(1));
        DynamicRegistryIds26_2.clear();
    }

    @Test
    public void preservesOrderedBannerPatternColorsFromLoomOutput() {
        DataComponents components = new DataComponents(new HashMap<>());
        components.put(DataComponentTypes.BANNER_PATTERNS, List.of(
                new BannerPatternLayer(Holder.ofCustom(
                        new BannerPatternLayer.BannerPattern(
                                Key.key("minecraft:bricks"), "")), 11),
                new BannerPatternLayer(Holder.ofCustom(
                        new BannerPatternLayer.BannerPattern(
                                Key.key("minecraft:border"), "")), 14)));

        InventorySlotView result = InventorySlotView.fromItemStack(
                3, new ItemStack(1, 1, components));

        assertEquals(List.of(
                new BannerPatternView("minecraft:bricks", 11),
                new BannerPatternView("minecraft:border", 14)),
                result.getBannerPatterns());
    }
}
