package com.dudal.minecraftchat.protocol;

import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.BlockStateProperties;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.BannerPatternLayer;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.ItemEnchantments;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.PotionContents;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class InventorySlotView {
    private final int slot;
    private final int itemId;
    private final int amount;
    private final String identifier;
    private final int maxDamage;
    private final int damage;
    private final boolean enchanted;
    private final int mapId;
    private final String displayName;
    private final String potionKey;
    private final int potionColor;
    private final String storedEnchantmentKey;
    private final int storedEnchantmentLevel;
    private final Map<String, String> blockState;
    private final String paintingKey;
    private final List<BannerPatternView> bannerPatterns;

    InventorySlotView(int slot, int itemId, int amount, String identifier) {
        this(slot, itemId, amount, identifier,
                0, 0, false, -1);
    }

    InventorySlotView(
            int slot, int itemId, int amount, String identifier,
            int maxDamage, int damage, boolean enchanted, int mapId) {
        this(slot, itemId, amount, identifier, maxDamage, damage,
                enchanted, mapId, "", "", -1, "", 0, Map.of(), "",
                List.of());
    }

    private InventorySlotView(
            int slot, int itemId, int amount, String identifier,
            int maxDamage, int damage, boolean enchanted, int mapId,
            String displayName, String potionKey, int potionColor,
            String storedEnchantmentKey, int storedEnchantmentLevel,
            Map<String, String> blockState, String paintingKey,
            List<BannerPatternView> bannerPatterns) {
        this.slot = slot;
        this.itemId = itemId;
        this.amount = amount;
        this.identifier = identifier == null ? "" : identifier;
        this.maxDamage = Math.max(0, maxDamage);
        this.damage = Math.max(0, Math.min(this.maxDamage, damage));
        this.enchanted = enchanted;
        this.mapId = mapId;
        this.displayName = displayName == null ? "" : displayName;
        this.potionKey = potionKey == null ? "" : potionKey;
        this.potionColor = potionColor;
        this.storedEnchantmentKey = storedEnchantmentKey == null
                ? "" : storedEnchantmentKey;
        this.storedEnchantmentLevel = Math.max(0, storedEnchantmentLevel);
        this.blockState = blockState == null || blockState.isEmpty()
                ? Map.of() : Map.copyOf(blockState);
        this.paintingKey = paintingKey == null ? "" : paintingKey;
        this.bannerPatterns = bannerPatterns == null
                ? List.of() : List.copyOf(bannerPatterns);
    }

    public static InventorySlotView empty(int slot) {
        return new InventorySlotView(slot, -1, 0, "");
    }

    public static InventorySlotView creative(
            int slot, int itemId, int amount) {
        return new InventorySlotView(
                slot, itemId, amount,
                ItemIdentifiers26_2.identifier(itemId));
    }

    public static InventorySlotView creativeVariant(
            int slot, int itemId, int amount, String displayName,
            String potionKey, int potionColor,
            String storedEnchantmentKey, int storedEnchantmentLevel,
            Map<String, String> blockState, String paintingKey) {
        boolean enchanted = storedEnchantmentKey != null
                && !storedEnchantmentKey.isBlank();
        return new InventorySlotView(
                slot, itemId, amount, ItemIdentifiers26_2.identifier(itemId),
                0, 0, enchanted, -1, displayName,
                potionKey, potionColor, storedEnchantmentKey,
                storedEnchantmentLevel, blockState, paintingKey, List.of());
    }

    public int getSlot() {
        return slot;
    }

    public int getItemId() {
        return itemId;
    }

    public int getAmount() {
        return amount;
    }

    public String getIdentifier() {
        return identifier;
    }

    public int getMaxDamage() { return maxDamage; }
    public int getDamage() { return damage; }
    public boolean isEnchanted() { return enchanted; }
    public int getMapId() { return mapId; }
    public int getPotionColor() { return potionColor; }
    public String getPotionKey() { return potionKey; }
    public String getStoredEnchantmentKey() {
        return storedEnchantmentKey;
    }
    public int getStoredEnchantmentLevel() {
        return storedEnchantmentLevel;
    }
    public Map<String, String> getBlockState() { return blockState; }
    public String getPaintingKey() { return paintingKey; }
    public List<BannerPatternView> getBannerPatterns() {
        return bannerPatterns;
    }

    public String getIconKey() {
        return potionColor < 0 ? identifier
                : identifier + "@" + Integer.toHexString(potionColor);
    }

    public String getDisplayName() {
        if (isEmpty()) return "";
        return displayName.isBlank()
                ? MinecraftItemName26_2.forIdentifier(identifier)
                : displayName;
    }

    public boolean hasVisibleDurability() {
        return maxDamage > 0 && damage > 0;
    }

    public float getRemainingDurabilityFraction() {
        return maxDamage <= 0 ? 1F
                : Math.max(0F, Math.min(1F,
                (maxDamage - damage) / (float) maxDamage));
    }

    public boolean isEmpty() {
        return itemId < 0 || amount <= 0;
    }

    public String getShortName() {
        if (isEmpty()) return "";
        String value = identifier;
        int namespace = value.indexOf(':');
        if (namespace >= 0 && namespace + 1 < value.length()) {
            value = value.substring(namespace + 1);
        }
        return value.replace('_', ' ');
    }

    public boolean isPlayerWearable() {
        return playerEquipmentSlot() >= 0;
    }

    public int playerEquipmentSlot() {
        if (isEmpty()) return -1;
        return playerEquipmentSlot(identifier);
    }

    static int playerEquipmentSlot(String identifier) {
        if (identifier == null || identifier.isBlank()) return -1;
        String path = identifier;
        int namespace = path.indexOf(':');
        if (namespace >= 0 && namespace + 1 < path.length()) {
            path = path.substring(namespace + 1);
        }
        if (path.endsWith("_helmet")
                || path.equals("carved_pumpkin")
                || path.equals("player_head")
                || path.endsWith("_skull")
                || path.equals("zombie_head")
                || path.equals("creeper_head")
                || path.equals("dragon_head")
                || path.equals("piglin_head")) {
            return 5;
        }
        if (path.endsWith("_chestplate") || path.equals("elytra")) {
            return 6;
        }
        if (path.endsWith("_leggings")) return 7;
        if (path.endsWith("_boots")) return 8;
        return -1;
    }

    static InventorySlotView fromItemStack(int slot, ItemStack item) {
        if (item == null) return empty(slot);
        String identifier = ItemIdentifiers26_2.identifier(item.getId());
        int maximum = ItemDurability26_2.maximum(identifier);
        int damage = 0;
        boolean enchanted = false;
        int mapId = -1;
        String displayName = "";
        String potionKey = "";
        int potionColor = -1;
        String storedEnchantmentKey = "";
        int storedEnchantmentLevel = 0;
        Map<String, String> blockState = Map.of();
        String paintingKey = "";
        List<BannerPatternView> bannerPatterns = List.of();
        var patch = item.getDataComponentsPatch();
        if (patch != null) {
            Integer patchedMaximum = patch.get(DataComponentTypes.MAX_DAMAGE);
            if (patchedMaximum != null) maximum = patchedMaximum;
            Integer patchedDamage = patch.get(DataComponentTypes.DAMAGE);
            if (patchedDamage != null) damage = patchedDamage;
            Boolean glintOverride = patch.get(
                    DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE);
            var enchantments = patch.get(DataComponentTypes.ENCHANTMENTS);
            var storedEnchantments = patch.get(
                    DataComponentTypes.STORED_ENCHANTMENTS);
            boolean hasEnchantments = enchantments != null
                    && !enchantments.getEnchantments().isEmpty()
                    || storedEnchantments != null
                    && !storedEnchantments.getEnchantments().isEmpty();
            enchanted = glintOverride != null
                    ? glintOverride : hasEnchantments;
            if (storedEnchantments != null
                    && !storedEnchantments.getEnchantments().isEmpty()) {
                var first = storedEnchantments.getEnchantments()
                        .entrySet().iterator().next();
                storedEnchantmentKey = DynamicRegistryIds26_2.keyForId(
                        "minecraft:enchantment", first.getKey());
                storedEnchantmentLevel = first.getValue();
            }
            PotionContents potion = patch.get(
                    DataComponentTypes.POTION_CONTENTS);
            if (potion != null && potion.getPotionId() >= 0) {
                potionKey = DynamicRegistryIds26_2.keyForId(
                        "minecraft:potion", potion.getPotionId());
                potionColor = potion.getCustomColor() >= 0
                        ? potion.getCustomColor()
                        : CreativeInventoryCatalog26_2.potionColor(potionKey);
            }
            BlockStateProperties patchedState = patch.get(
                    DataComponentTypes.BLOCK_STATE);
            if (patchedState != null) {
                blockState = patchedState.getProperties();
            }
            var painting = patch.get(DataComponentTypes.PAINTING_VARIANT);
            if (painting != null && painting.isId()) {
                paintingKey = DynamicRegistryIds26_2.keyForId(
                        "minecraft:painting_variant", painting.id());
            }
            List<BannerPatternLayer> patchedPatterns = patch.get(
                    DataComponentTypes.BANNER_PATTERNS);
            if (patchedPatterns != null && !patchedPatterns.isEmpty()) {
                var parsedPatterns = new java.util.ArrayList<
                        BannerPatternView>(patchedPatterns.size());
                for (BannerPatternLayer layer : patchedPatterns) {
                    if (layer == null || layer.getPattern() == null) continue;
                    String assetIdentifier;
                    if (layer.getPattern().isId()) {
                        assetIdentifier = DynamicRegistryIds26_2.keyForId(
                                "minecraft:banner_pattern",
                                layer.getPattern().id());
                    } else {
                        BannerPatternLayer.BannerPattern pattern =
                                layer.getPattern().custom();
                        assetIdentifier = pattern == null
                                || pattern.getAssetId() == null
                                ? "" : pattern.getAssetId().asString();
                    }
                    if (!assetIdentifier.isBlank()) {
                        parsedPatterns.add(new BannerPatternView(
                                assetIdentifier, layer.getColorId()));
                    }
                }
                bannerPatterns = List.copyOf(parsedPatterns);
            }
            Integer patchedMapId = patch.get(DataComponentTypes.MAP_ID);
            if (patchedMapId != null) mapId = patchedMapId;
            var customName = patch.get(DataComponentTypes.CUSTOM_NAME);
            if (customName != null) {
                displayName = ComponentText.plain(customName);
            }
            if (displayName.isBlank()) {
                var itemName = patch.get(DataComponentTypes.ITEM_NAME);
                if (itemName != null) {
                    displayName = ComponentText.plain(itemName);
                }
            }
            if (!storedEnchantmentKey.isBlank()) {
                displayName = CreativeInventoryCatalog26_2.enchantedBookName(
                        storedEnchantmentKey, storedEnchantmentLevel);
            } else if (!potionKey.isBlank()) {
                displayName = CreativeInventoryCatalog26_2.potionName(
                        identifier, potionKey);
            } else if (!paintingKey.isBlank()) {
                displayName = CreativeInventoryCatalog26_2.paintingName(
                        paintingKey);
            }
        }
        return new InventorySlotView(
                slot, item.getId(), item.getAmount(), identifier,
                maximum, damage, enchanted, mapId, displayName,
                potionKey, potionColor, storedEnchantmentKey,
                storedEnchantmentLevel, blockState, paintingKey,
                bannerPatterns);
    }

    ItemStack toCreativeItemStack(int amount) {
        DataComponents components = new DataComponents(new HashMap<>());
        // Never serialize a count above the item's effective maximum. Servers
        // reject the whole creative-slot packet when that invariant is broken.
        int defaultMaximum = ItemStackRules26_2.maxStackSize(
                new ItemStack(itemId, 1));
        if (amount > defaultMaximum) {
            amount = defaultMaximum;
        }
        if (!potionKey.isBlank()) {
            int potionId = DynamicRegistryIds26_2.idForKey(
                    "minecraft:potion", potionKey);
            if (potionId >= 0) {
                components.put(DataComponentTypes.POTION_CONTENTS,
                        new PotionContents(potionId, -1, List.of(), null));
            }
        }
        if (!storedEnchantmentKey.isBlank()) {
            int enchantmentId = DynamicRegistryIds26_2.idForKey(
                    "minecraft:enchantment", storedEnchantmentKey);
            if (enchantmentId >= 0) {
                components.put(DataComponentTypes.STORED_ENCHANTMENTS,
                        new ItemEnchantments(Map.of(
                                enchantmentId, storedEnchantmentLevel)));
            }
        }
        if (!blockState.isEmpty()) {
            components.put(DataComponentTypes.BLOCK_STATE,
                    new BlockStateProperties(blockState));
        }
        if (!paintingKey.isBlank()) {
            int paintingId = DynamicRegistryIds26_2.idForKey(
                    "minecraft:painting_variant", paintingKey);
            if (paintingId >= 0) {
                components.put(DataComponentTypes.PAINTING_VARIANT,
                        Holder.ofId(paintingId));
            }
        }
        if (!bannerPatterns.isEmpty()) {
            var serializedPatterns = new java.util.ArrayList<
                    BannerPatternLayer>(bannerPatterns.size());
            for (BannerPatternView pattern : bannerPatterns) {
                int patternId = DynamicRegistryIds26_2.idForKey(
                        "minecraft:banner_pattern",
                        pattern.assetIdentifier());
                Holder<BannerPatternLayer.BannerPattern> holder =
                        patternId >= 0
                                ? Holder.ofId(patternId)
                                : Holder.ofCustom(new BannerPatternLayer
                                .BannerPattern(
                                net.kyori.adventure.key.Key.key(
                                        pattern.assetIdentifier()), ""));
                serializedPatterns.add(new BannerPatternLayer(
                        holder, pattern.colorId()));
            }
            components.put(DataComponentTypes.BANNER_PATTERNS,
                    List.copyOf(serializedPatterns));
        }
        return new ItemStack(itemId, amount,
                components.getDataComponents().isEmpty() ? null : components);
    }

    public InventorySlotView asCreativeDisplay(int displaySlot) {
        return new InventorySlotView(
                displaySlot, itemId, amount, identifier,
                maxDamage, damage, enchanted, mapId, displayName,
                potionKey, potionColor, storedEnchantmentKey,
                storedEnchantmentLevel, blockState, paintingKey,
                bannerPatterns);
    }

    InventorySlotView withAmount(int newAmount) {
        return new InventorySlotView(
                slot, itemId, newAmount, identifier,
                maxDamage, damage, enchanted, mapId, displayName,
                potionKey, potionColor, storedEnchantmentKey,
                storedEnchantmentLevel, blockState, paintingKey,
                bannerPatterns);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof InventorySlotView slotView
                && slot == slotView.slot
                && itemId == slotView.itemId
                && amount == slotView.amount
                && maxDamage == slotView.maxDamage
                && damage == slotView.damage
                && enchanted == slotView.enchanted
                && mapId == slotView.mapId
                && potionColor == slotView.potionColor
                && storedEnchantmentLevel == slotView.storedEnchantmentLevel
                && displayName.equals(slotView.displayName)
                && potionKey.equals(slotView.potionKey)
                && storedEnchantmentKey.equals(
                        slotView.storedEnchantmentKey)
                && blockState.equals(slotView.blockState)
                && paintingKey.equals(slotView.paintingKey)
                && bannerPatterns.equals(slotView.bannerPatterns)
                && identifier.equals(slotView.identifier);
    }

    @Override
    public int hashCode() {
        return Objects.hash(slot, itemId, amount, identifier,
                maxDamage, damage, enchanted, mapId, displayName,
                potionKey, potionColor, storedEnchantmentKey,
                storedEnchantmentLevel, blockState, paintingKey,
                bannerPatterns);
    }
}
