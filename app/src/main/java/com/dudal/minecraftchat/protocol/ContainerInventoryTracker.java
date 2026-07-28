package com.dudal.minecraftchat.protocol;

import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundUpdateRecipesPacket;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemStackSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.SlotDisplay;
import net.kyori.adventure.key.Key;

import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;
import java.util.Map;

final class ContainerInventoryTracker {
    private static final List<String> LOOM_PATTERNS_WITHOUT_ITEM = List.of(
            "minecraft:square_bottom_left",
            "minecraft:square_bottom_right",
            "minecraft:square_top_left",
            "minecraft:square_top_right",
            "minecraft:stripe_bottom",
            "minecraft:stripe_top",
            "minecraft:stripe_left",
            "minecraft:stripe_right",
            "minecraft:stripe_center",
            "minecraft:stripe_middle",
            "minecraft:stripe_downright",
            "minecraft:stripe_downleft",
            "minecraft:small_stripes",
            "minecraft:cross",
            "minecraft:straight_cross",
            "minecraft:triangle_bottom",
            "minecraft:triangle_top",
            "minecraft:triangles_bottom",
            "minecraft:triangles_top",
            "minecraft:diagonal_left",
            "minecraft:diagonal_up_right",
            "minecraft:diagonal_up_left",
            "minecraft:diagonal_right",
            "minecraft:circle",
            "minecraft:rhombus",
            "minecraft:half_vertical",
            "minecraft:half_horizontal",
            "minecraft:half_vertical_right",
            "minecraft:half_horizontal_bottom",
            "minecraft:border",
            "minecraft:gradient",
            "minecraft:gradient_up");
    private boolean open;
    private int containerId = -1;
    private String title = "";
    private ContainerType type = ContainerType.GENERIC_9X3;
    private int stateId;
    private int containerSlotCount;
    private int anvilCost = -1;
    private int experienceLevel;
    private ItemStack carriedItem;
    private final List<InventorySlotView> slots = new ArrayList<>();
    private final List<ItemStack> rawSlots = new ArrayList<>();
    private final int[] properties = new int[16];
    private Map<Key, int[]> recipeItemSets = Map.of();
    private List<ClientboundUpdateRecipesPacket.SelectableRecipe>
            stonecutterRecipes = List.of();

    synchronized ContainerInventorySnapshot clear() {
        open = false;
        containerId = -1;
        title = "";
        type = ContainerType.GENERIC_9X3;
        stateId = 0;
        containerSlotCount = 0;
        anvilCost = -1;
        carriedItem = null;
        slots.clear();
        rawSlots.clear();
        Arrays.fill(properties, 0);
        return snapshot();
    }

    synchronized ContainerInventorySnapshot open(
            ClientboundOpenScreenPacket packet) {
        open = true;
        containerId = packet.getContainerId();
        type = packet.getType();
        title = ComponentText.plain(packet.getTitle());
        stateId = 0;
        containerSlotCount = containerSlotCount(type, 0);
        anvilCost = -1;
        carriedItem = null;
        slots.clear();
        rawSlots.clear();
        Arrays.fill(properties, 0);
        ensureSize(containerSlotCount);
        return snapshot();
    }

    synchronized ContainerInventorySnapshot apply(
            ClientboundContainerSetContentPacket packet) {
        if (!open || packet.getContainerId() != containerId) {
            return snapshot();
        }
        stateId = packet.getStateId();
        int count = containerSlotCount(type, packet.getItems().length);
        containerSlotCount = count;
        carriedItem = packet.getCarriedItem();
        slots.clear();
        rawSlots.clear();
        ensureSize(packet.getItems().length);
        ItemStack[] items = packet.getItems();
        for (int slot = 0; slot < items.length; slot++) {
            slots.set(slot, view(slot, items[slot]));
            rawSlots.set(slot, items[slot]);
        }
        return snapshot();
    }

    synchronized ContainerInventorySnapshot apply(
            ClientboundContainerSetSlotPacket packet) {
        if (!open || packet.getContainerId() != containerId
                || packet.getSlot() < 0
                || packet.getSlot() >= rawSlots.size()) {
            return snapshot();
        }
        stateId = packet.getStateId();
        slots.set(packet.getSlot(),
                view(packet.getSlot(), packet.getItem()));
        rawSlots.set(packet.getSlot(), packet.getItem());
        return snapshot();
    }

    synchronized ContainerInventorySnapshot apply(
            ClientboundContainerSetDataPacket packet) {
        if (!open || packet.getContainerId() != containerId) {
            return snapshot();
        }
        // Vanilla AnvilMenu exposes its server-calculated repair cost as
        // container property 0. A negative value means there is no result.
        if (type == ContainerType.ANVIL && packet.getRawProperty() == 0) {
            anvilCost = packet.getValue();
        }
        int property = packet.getRawProperty();
        if (property >= 0 && property < properties.length) {
            properties[property] = packet.getValue();
        }
        return snapshot();
    }

    synchronized ContainerInventorySnapshot setExperienceLevel(int level) {
        experienceLevel = Math.max(0, level);
        return snapshot();
    }

    synchronized ContainerInventorySnapshot apply(
            ClientboundUpdateRecipesPacket packet) {
        recipeItemSets = packet == null
                ? Map.of() : Map.copyOf(packet.getItemSets());
        stonecutterRecipes = packet == null
                ? List.of() : List.copyOf(packet.getStonecutterRecipes());
        return snapshot();
    }

    synchronized ContainerInventorySnapshot close(
            ClientboundContainerClosePacket packet) {
        if (open && packet.getContainerId() == containerId) {
            return clear();
        }
        return snapshot();
    }

    synchronized ContainerInventorySnapshot close(int id) {
        if (open && id == containerId) return clear();
        return snapshot();
    }

    synchronized ContainerInventorySnapshot snapshot() {
        if (!open) return ContainerInventorySnapshot.closed();
        int visibleCount = Math.min(containerSlotCount, slots.size());
        List<InventorySlotView> containerSlots =
                List.copyOf(slots.subList(0, visibleCount));
        int playerEnd = Math.min(slots.size(), visibleCount + 36);
        List<InventorySlotView> playerSlots = visibleCount < playerEnd
                ? List.copyOf(slots.subList(visibleCount, playerEnd))
                : List.of();
        return new ContainerInventorySnapshot(
                true, containerId, title, type.name(),
                columns(type), containerSlots, playerSlots,
                type == ContainerType.CRAFTING,
                type == ContainerType.ANVIL,
                type == ContainerType.ANVIL
                        ? anvilItemName() : "",
                type == ContainerType.ANVIL ? anvilCost : -1,
                experienceLevel,
                stateId,
                Arrays.stream(properties).boxed().toList(),
                currentStonecutterChoices(),
                currentLoomPatternChoices());
    }

    private List<LoomPatternChoice> currentLoomPatternChoices() {
        if (type != ContainerType.LOOM || rawSlots.size() < 3
                || rawSlots.get(0) == null || rawSlots.get(1) == null) {
            return List.of();
        }
        ItemStack patternItem = rawSlots.get(2);
        List<String> patterns;
        if (patternItem == null || patternItem.getAmount() <= 0) {
            patterns = LOOM_PATTERNS_WITHOUT_ITEM;
        } else {
            String pattern = loomPatternForItem(
                    ItemIdentifiers26_2.identifier(patternItem.getId()));
            patterns = pattern.isBlank() ? List.of() : List.of(pattern);
        }
        ArrayList<LoomPatternChoice> result =
                new ArrayList<>(patterns.size());
        for (int index = 0; index < patterns.size(); index++) {
            result.add(new LoomPatternChoice(index, patterns.get(index)));
        }
        return List.copyOf(result);
    }

    static String loomPatternForItem(String identifier) {
        if (identifier == null) return "";
        int separator = identifier.indexOf(':');
        String path = separator >= 0
                ? identifier.substring(separator + 1) : identifier;
        return switch (path) {
            case "field_masoned_banner_pattern" ->
                    "minecraft:bricks";
            case "bordure_indented_banner_pattern" ->
                    "minecraft:curly_border";
            case "flower_banner_pattern" -> "minecraft:flower";
            case "creeper_banner_pattern" -> "minecraft:creeper";
            case "skull_banner_pattern" -> "minecraft:skull";
            case "mojang_banner_pattern" -> "minecraft:mojang";
            case "globe_banner_pattern" -> "minecraft:globe";
            case "piglin_banner_pattern" -> "minecraft:piglin";
            case "flow_banner_pattern" -> "minecraft:flow";
            case "guster_banner_pattern" -> "minecraft:guster";
            default -> "";
        };
    }

    private List<StonecutterRecipeChoice> currentStonecutterChoices() {
        if (type != ContainerType.STONECUTTER || rawSlots.isEmpty()
                || rawSlots.get(0) == null) return List.of();
        int inputId = rawSlots.get(0).getId();
        ArrayList<StonecutterRecipeChoice> result = new ArrayList<>();
        for (ClientboundUpdateRecipesPacket.SelectableRecipe recipe
                : stonecutterRecipes) {
            int[] allowed = recipe.input().getValues().resolve(
                    key -> recipeItemSets.getOrDefault(key, new int[0]));
            if (!contains(allowed, inputId)) continue;
            ItemStack output = outputItem(recipe.recipe());
            if (output == null) continue;
            int buttonId = result.size();
            result.add(new StonecutterRecipeChoice(
                    buttonId,
                    InventorySlotView.fromItemStack(
                            StonecutterRecipeChoice.DISPLAY_SLOT_BASE
                                    + buttonId,
                            output)));
        }
        return List.copyOf(result);
    }

    private static boolean contains(int[] values, int item) {
        if (values == null) return false;
        for (int value : values) if (value == item) return true;
        return false;
    }

    private static ItemStack outputItem(SlotDisplay display) {
        if (display instanceof ItemStackSlotDisplay stack) {
            return stack.itemStack();
        }
        if (display instanceof ItemSlotDisplay item) {
            return new ItemStack(item.item(), 1);
        }
        return null;
    }

    private String anvilItemName() {
        if (rawSlots.isEmpty()) return "";
        ItemStack input = rawSlots.get(0);
        if (input == null) return "";
        if (input.getDataComponentsPatch() != null) {
            var customName = input.getDataComponentsPatch().get(
                    DataComponentTypes.CUSTOM_NAME);
            if (customName != null) {
                String plain = ComponentText.plain(customName);
                if (!plain.isBlank()) return plain;
            }
            var itemName = input.getDataComponentsPatch().get(
                    DataComponentTypes.ITEM_NAME);
            if (itemName != null) {
                String plain = ComponentText.plain(itemName);
                if (!plain.isBlank()) return plain;
            }
        }
        String identifier = ItemIdentifiers26_2.identifier(input.getId());
        int separator = identifier.indexOf(':');
        String path = separator >= 0
                ? identifier.substring(separator + 1) : identifier;
        StringBuilder readable = new StringBuilder(path.length());
        boolean capitalize = true;
        for (int index = 0; index < path.length(); index++) {
            char current = path.charAt(index);
            if (current == '_') {
                readable.append(' ');
                capitalize = true;
            } else {
                readable.append(capitalize
                        ? Character.toUpperCase(current) : current);
                capitalize = false;
            }
        }
        return readable.toString();
    }

    synchronized ItemStack itemAt(int id, int slot) {
        if (!open || id != containerId
                || slot < 0 || slot >= rawSlots.size()) {
            return null;
        }
        return rawSlots.get(slot);
    }

    synchronized int stateId(int id) {
        return open && id == containerId ? stateId : 0;
    }

    synchronized int containerSlotCount(int id) {
        return open && id == containerId ? containerSlotCount : -1;
    }

    synchronized ItemStack carriedItem(int id) {
        return open && id == containerId ? carriedItem : null;
    }

    synchronized int firstEmptyPlayerSlot(
            int id, int firstExcluded, int secondExcluded) {
        if (!open || id != containerId) return -1;
        int end = Math.min(rawSlots.size(), containerSlotCount + 36);
        for (int slot = containerSlotCount; slot < end; slot++) {
            if (slot != firstExcluded && slot != secondExcluded
                    && rawSlots.get(slot) == null) {
                return slot;
            }
        }
        return -1;
    }

    synchronized int firstPlayerDestination(
            int id, ItemStack incoming) {
        if (!open || id != containerId || incoming == null) return -1;
        int end = Math.min(rawSlots.size(), containerSlotCount + 36);
        int maximum = ItemStackRules26_2.maxStackSize(incoming);
        for (int slot = containerSlotCount; slot < end; slot++) {
            ItemStack current = rawSlots.get(slot);
            if (ItemStackRules26_2.sameItem(current, incoming)
                    && current.getAmount() + incoming.getAmount() <= maximum) {
                return slot;
            }
        }
        for (int slot = containerSlotCount; slot < end; slot++) {
            if (rawSlots.get(slot) == null) return slot;
        }
        return -1;
    }

    static int columns(ContainerType type) {
        return type == ContainerType.GENERIC_3X3
                || type == ContainerType.CRAFTER_3x3 ? 3 : 9;
    }

    static int containerSlotCount(
            ContainerType type, int receivedSlotCount) {
        int known = switch (type) {
            case GENERIC_9X1 -> 9;
            case GENERIC_9X2 -> 18;
            case GENERIC_9X3, SHULKER_BOX -> 27;
            case GENERIC_9X4 -> 36;
            case GENERIC_9X5 -> 45;
            case GENERIC_9X6 -> 54;
            case GENERIC_3X3 -> 9;
            case CRAFTER_3x3 -> 10;
            case HOPPER -> 5;
            case FURNACE, BLAST_FURNACE, SMOKER -> 3;
            case BREWING_STAND -> 5;
            case ANVIL, GRINDSTONE, MERCHANT, CARTOGRAPHY -> 3;
            case SMITHING, LOOM -> 4;
            case BEACON, LECTERN -> 1;
            case CRAFTING -> 10;
            case ENCHANTMENT, STONECUTTER -> 2;
        };
        if (receivedSlotCount <= 0) return known;
        int withoutPlayerInventory =
                Math.max(0, receivedSlotCount - 36);
        return Math.min(receivedSlotCount,
                Math.max(known, withoutPlayerInventory));
    }

    private void ensureSize(int size) {
        while (slots.size() < size) {
            slots.add(InventorySlotView.empty(slots.size()));
            rawSlots.add(null);
        }
    }

    private static InventorySlotView view(int slot, ItemStack item) {
        return InventorySlotView.fromItemStack(slot, item);
    }
}
