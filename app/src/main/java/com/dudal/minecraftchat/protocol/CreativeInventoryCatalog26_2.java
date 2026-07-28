package com.dudal.minecraftchat.protocol;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Exact 26.2 creative tabs, including component-based item variants. */
public final class CreativeInventoryCatalog26_2 {
    public static final int DISPLAY_SLOT_BASE = 10_000;
    public static final int BUILDING_BLOCKS = 0;
    public static final int COLORED_BLOCKS = 1;
    public static final int NATURAL_BLOCKS = 2;
    public static final int FUNCTIONAL_BLOCKS = 3;
    public static final int REDSTONE_BLOCKS = 4;
    public static final int HOTBAR = 5;
    public static final int SEARCH = 6;
    public static final int TOOLS = 7;
    public static final int COMBAT = 8;
    public static final int FOOD = 9;
    public static final int INGREDIENTS = 10;
    public static final int SPAWN_EGGS = 11;
    public static final int OPERATOR = 12;
    public static final int INVENTORY = 13;

    private static final Map<Integer, List<Integer>> FALLBACK_TAB_ITEMS =
            loadIdentifierTabs();
    private static final Map<Integer, List<CreativeEntry>> VARIANT_ITEMS =
            loadOfficialVariants();
    private static final Map<String, Integer> POTION_COLORS =
            loadPotionColors();

    private CreativeInventoryCatalog26_2() {
    }

    public static int size() {
        return entriesForTab(SEARCH).size();
    }

    public static List<InventorySlotView> page(
            int firstItem, int maximumItems) {
        return page(SEARCH, "", firstItem, maximumItems);
    }

    public static int filteredSize(String query) {
        return filteredSize(SEARCH, query);
    }

    public static int filteredSize(int tab, String query) {
        return matchingEntries(tab, query).size();
    }

    public static List<InventorySlotView> page(
            String query, int firstItem, int maximumItems) {
        return page(SEARCH, query, firstItem, maximumItems);
    }

    public static List<InventorySlotView> page(
            int tab, String query, int firstItem, int maximumItems) {
        List<CreativeEntry> matching = matchingEntries(tab, query);
        int start = Math.max(0, Math.min(firstItem, matching.size()));
        int end = Math.min(matching.size(),
                start + Math.max(0, maximumItems));
        ArrayList<InventorySlotView> result = new ArrayList<>(end - start);
        for (int index = start; index < end; index++) {
            result.add(matching.get(index).toView(
                    DISPLAY_SLOT_BASE + index));
        }
        return List.copyOf(result);
    }

    private static List<CreativeEntry> matchingEntries(
            int tab, String query) {
        String normalized = query == null ? ""
                : query.trim().toLowerCase(Locale.ROOT)
                .replace(' ', '_');
        List<CreativeEntry> source = entriesForTab(tab);
        ArrayList<CreativeEntry> result = new ArrayList<>(source.size());
        for (CreativeEntry entry : source) {
            String identifier = entry.identifier().toLowerCase(Locale.ROOT);
            String displayName = entry.displayName()
                    .toLowerCase(Locale.ROOT).replace(' ', '_');
            String variant = (entry.potionKey() + " "
                    + entry.enchantmentKey() + " " + entry.paintingKey())
                    .toLowerCase(Locale.ROOT);
            if (normalized.isEmpty() || identifier.contains(normalized)
                    || displayName.contains(normalized)
                    || variant.contains(normalized)) {
                result.add(entry);
            }
        }
        return List.copyOf(result);
    }

    public static boolean isDisplaySlot(int slot) {
        return slot >= DISPLAY_SLOT_BASE;
    }

    public static String title(int tab) {
        return switch (tab) {
            case BUILDING_BLOCKS -> "건축 블록";
            case COLORED_BLOCKS -> "색깔 블록";
            case NATURAL_BLOCKS -> "자연 블록";
            case FUNCTIONAL_BLOCKS -> "기능 블록";
            case REDSTONE_BLOCKS -> "레드스톤 블록";
            case HOTBAR -> "저장된 도구 모음";
            case TOOLS -> "도구 및 유용한 물건";
            case COMBAT -> "전투";
            case FOOD -> "음식 및 음료";
            case INGREDIENTS -> "재료";
            case SPAWN_EGGS -> "생성 알";
            case OPERATOR -> "관리자 도구";
            case INVENTORY -> "서바이벌 보관함";
            default -> "아이템 검색";
        };
    }

    static int potionColor(String potionKey) {
        return POTION_COLORS.getOrDefault(potionKey, 0x385dc6);
    }

    static String potionName(String identifier, String potionKey) {
        String suffix = path(potionKey);
        String detail = "";
        if (suffix.startsWith("long_")) {
            suffix = suffix.substring(5);
            detail = " · 지속시간 연장";
        } else if (suffix.startsWith("strong_")) {
            suffix = suffix.substring(7);
            detail = " · 효과 강화";
        }
        String translated = KoreanTranslations26_2.get(
                "item.minecraft." + path(identifier) + ".effect." + suffix);
        if (translated == null || translated.isBlank()) {
            translated = MinecraftItemName26_2.forIdentifier(identifier);
        }
        return translated + detail;
    }

    static String enchantedBookName(String enchantmentKey, int level) {
        String translated = KoreanTranslations26_2.get(
                "enchantment.minecraft." + path(enchantmentKey));
        if (translated == null || translated.isBlank()) {
            translated = path(enchantmentKey).replace('_', ' ');
        }
        String levelText = KoreanTranslations26_2.get(
                "enchantment.level." + level);
        if (levelText == null || levelText.isBlank()) {
            levelText = Integer.toString(level);
        }
        return MinecraftItemName26_2.forIdentifier(
                "minecraft:enchanted_book") + " · "
                + translated + " " + levelText;
    }

    static String paintingName(String paintingKey) {
        String base = MinecraftItemName26_2.forIdentifier(
                "minecraft:painting");
        String translated = KoreanTranslations26_2.get(
                "painting.minecraft." + path(paintingKey) + ".title");
        return translated == null || translated.isBlank()
                ? base : base + " · " + translated;
    }

    private static String path(String identifier) {
        if (identifier == null) return "";
        int separator = identifier.indexOf(':');
        return separator >= 0 ? identifier.substring(separator + 1)
                : identifier;
    }

    private static List<CreativeEntry> entriesForTab(int tab) {
        if (tab == SEARCH) return SearchHolder.ITEMS;
        List<CreativeEntry> variants = VARIANT_ITEMS == null
                ? null : VARIANT_ITEMS.get(tab);
        if (variants != null && !variants.isEmpty()) return variants;
        List<Integer> itemIds = FALLBACK_TAB_ITEMS == null
                ? List.of()
                : FALLBACK_TAB_ITEMS.getOrDefault(tab, List.of());
        if (itemIds.isEmpty() && tab == SEARCH) return allDisplayItems();
        ArrayList<CreativeEntry> result = new ArrayList<>(itemIds.size());
        for (int itemId : itemIds) result.add(CreativeEntry.basic(itemId));
        return List.copyOf(result);
    }

    private static List<CreativeEntry> buildSearchEntries() {
        ArrayList<CreativeEntry> result = new ArrayList<>(allDisplayItems());
        result.removeIf(entry -> entry.identifier().endsWith(":potion")
                || entry.identifier().equals("potion")
                || entry.identifier().endsWith(":splash_potion")
                || entry.identifier().equals("splash_potion")
                || entry.identifier().endsWith(":lingering_potion")
                || entry.identifier().equals("lingering_potion")
                || entry.identifier().endsWith(":enchanted_book")
                || entry.identifier().equals("enchanted_book"));
        LinkedHashSet<String> seenVariants = new LinkedHashSet<>();
        for (Map.Entry<Integer, List<CreativeEntry>> tab
                : VARIANT_ITEMS.entrySet()) {
            if (tab.getKey() == SEARCH) continue;
            for (CreativeEntry entry : tab.getValue()) {
                if (!entry.hasComponents()) continue;
                String key = entry.identifier() + '|' + entry.potionKey()
                        + '|' + entry.enchantmentKey() + '|'
                        + entry.enchantmentLevel() + '|' + entry.blockState()
                        + '|' + entry.paintingKey();
                if (seenVariants.add(key)) result.add(entry);
            }
        }
        return List.copyOf(result);
    }

    private static final class SearchHolder {
        private static final List<CreativeEntry> ITEMS = buildSearchEntries();
    }

    private static List<CreativeEntry> allDisplayItems() {
        ArrayList<CreativeEntry> result = new ArrayList<>(
                ItemIdentifiers26_2.size());
        for (int itemId = 0; itemId < ItemIdentifiers26_2.size(); itemId++) {
            String identifier = ItemIdentifiers26_2.identifier(itemId);
            if (!identifier.equals("air")
                    && !identifier.equals("cave_air")
                    && !identifier.equals("void_air")) {
                result.add(CreativeEntry.basic(itemId));
            }
        }
        return List.copyOf(result);
    }

    private static Map<Integer, List<CreativeEntry>> loadOfficialVariants() {
        HashMap<String, Integer> ids = itemIdsByIdentifier();
        HashMap<Integer, ArrayList<CreativeEntry>> mutable = new HashMap<>();
        String resource = "/com/dudal/minecraftchat/protocol/"
                + "creative_variants_26_2.txt";
        try (InputStream input = CreativeInventoryCatalog26_2.class
                .getResourceAsStream(resource)) {
            if (input == null) return Map.of();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] values = line.split("\\|", -1);
                    if (values.length < 3) continue;
                    int tab = Integer.parseInt(values[0]);
                    String identifier = values[1];
                    Integer itemId = ids.get(identifier);
                    if (itemId == null) continue;
                    String potionKey = "";
                    int potionColor = -1;
                    String enchantmentKey = "";
                    int enchantmentLevel = 0;
                    String paintingKey = "";
                    HashMap<String, String> state = new HashMap<>();
                    for (int index = 3; index < values.length; index++) {
                        String value = values[index];
                        if (value.startsWith("potion=")) {
                            potionKey = value.substring(7);
                        } else if (value.startsWith("color=")) {
                            potionColor = Integer.parseInt(
                                    value.substring(6), 16);
                        } else if (value.startsWith("stored=")) {
                            String stored = value.substring(7);
                            int levelSeparator = stored.lastIndexOf(':');
                            int idSeparator = stored.lastIndexOf(
                                    ':', levelSeparator - 1);
                            if (idSeparator > 0 && levelSeparator > 0) {
                                enchantmentKey = stored.substring(0, idSeparator);
                                enchantmentLevel = Integer.parseInt(
                                        stored.substring(levelSeparator + 1));
                            }
                        } else if (value.startsWith("state=")) {
                            for (String property : value.substring(6)
                                    .split(",")) {
                                int separator = property.indexOf(':');
                                if (separator > 0) {
                                    state.put(property.substring(0, separator),
                                            property.substring(separator + 1));
                                }
                            }
                        } else if (value.startsWith("painting=")) {
                            paintingKey = value.substring(9);
                        }
                    }
                    String displayName = variantName(
                            identifier, potionKey, enchantmentKey,
                            enchantmentLevel, state, paintingKey);
                    mutable.computeIfAbsent(tab,
                            ignored -> new ArrayList<>()).add(
                            new CreativeEntry(itemId, identifier, displayName,
                                    potionKey, potionColor, enchantmentKey,
                                    enchantmentLevel, Map.copyOf(state),
                                    paintingKey));
                }
            }
        } catch (Exception ignored) {
            return Map.of();
        }
        HashMap<Integer, List<CreativeEntry>> result = new HashMap<>();
        mutable.forEach((tab, entries) ->
                result.put(tab, List.copyOf(entries)));
        return Map.copyOf(result);
    }

    private static String variantName(
            String identifier, String potionKey, String enchantmentKey,
            int enchantmentLevel, Map<String, String> state,
            String paintingKey) {
        if (!potionKey.isBlank()) return potionName(identifier, potionKey);
        if (!enchantmentKey.isBlank()) {
            return enchantedBookName(enchantmentKey, enchantmentLevel);
        }
        String base = MinecraftItemName26_2.forIdentifier(identifier);
        if (!paintingKey.isBlank()) {
            return paintingName(paintingKey);
        }
        String level = state.get("level");
        if (identifier.equals("minecraft:light") && level != null) {
            return base + " · 밝기 " + level;
        }
        String mode = state.get("mode");
        if (identifier.equals("minecraft:test_block") && mode != null) {
            return base + " · " + switch (mode) {
                case "start" -> "시작";
                case "log" -> "기록";
                case "fail" -> "실패";
                case "accept" -> "성공";
                default -> mode;
            };
        }
        return base;
    }

    private static Map<String, Integer> loadPotionColors() {
        HashMap<String, Integer> result = new HashMap<>();
        for (List<CreativeEntry> entries : VARIANT_ITEMS.values()) {
            for (CreativeEntry entry : entries) {
                if (!entry.potionKey().isBlank()
                        && entry.potionColor() >= 0) {
                    result.putIfAbsent(
                            entry.potionKey(), entry.potionColor());
                }
            }
        }
        return Map.copyOf(result);
    }

    private static Map<Integer, List<Integer>> loadIdentifierTabs() {
        HashMap<String, Integer> idsByIdentifier = itemIdsByIdentifier();
        HashMap<Integer, List<Integer>> result = new HashMap<>();
        String resource = "/com/dudal/minecraftchat/protocol/"
                + "creative_tabs_26_2.txt";
        try (InputStream input = CreativeInventoryCatalog26_2.class
                .getResourceAsStream(resource)) {
            if (input == null) return Map.of();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    int separator = line.indexOf('=');
                    if (separator <= 0) continue;
                    int tab = Integer.parseInt(line.substring(0, separator));
                    LinkedHashSet<Integer> itemIds = new LinkedHashSet<>();
                    for (String identifier : line.substring(separator + 1)
                            .split(",")) {
                        Integer itemId = idsByIdentifier.get(identifier);
                        if (itemId != null) itemIds.add(itemId);
                    }
                    result.put(tab, List.copyOf(itemIds));
                }
            }
        } catch (Exception ignored) {
            return Map.of();
        }
        result.put(COLORED_BLOCKS,
                officialColoredItems(idsByIdentifier));
        return Map.copyOf(result);
    }

    private static HashMap<String, Integer> itemIdsByIdentifier() {
        HashMap<String, Integer> result = new HashMap<>();
        for (int itemId = 0; itemId < ItemIdentifiers26_2.size(); itemId++) {
            String identifier = ItemIdentifiers26_2.identifier(itemId);
            result.put(identifier, itemId);
            if (!identifier.contains(":")) {
                result.put("minecraft:" + identifier, itemId);
            }
        }
        return result;
    }

    private static List<Integer> officialColoredItems(
            Map<String, Integer> idsByIdentifier) {
        String[] colors = {
                "white", "light_gray", "gray", "black", "brown", "red",
                "orange", "yellow", "lime", "green", "cyan", "light_blue",
                "blue", "purple", "magenta", "pink"
        };
        ArrayList<String> identifiers = new ArrayList<>();
        addColored(identifiers, colors, "wool");
        addColored(identifiers, colors, "carpet");
        identifiers.add("terracotta");
        addColored(identifiers, colors, "terracotta");
        addColored(identifiers, colors, "concrete");
        addColored(identifiers, colors, "concrete_powder");
        addColored(identifiers, colors, "glazed_terracotta");
        identifiers.add("glass");
        identifiers.add("tinted_glass");
        addColored(identifiers, colors, "stained_glass");
        identifiers.add("glass_pane");
        addColored(identifiers, colors, "stained_glass_pane");
        identifiers.add("shulker_box");
        addColored(identifiers, colors, "shulker_box");
        addColored(identifiers, colors, "bed");
        identifiers.add("candle");
        addColored(identifiers, colors, "candle");
        addColored(identifiers, colors, "banner");

        ArrayList<Integer> result = new ArrayList<>(identifiers.size());
        for (String identifier : identifiers) {
            Integer itemId = idsByIdentifier.get(identifier);
            if (itemId != null) result.add(itemId);
        }
        return List.copyOf(result);
    }

    private static void addColored(
            List<String> output, String[] colors, String suffix) {
        for (String color : colors) output.add(color + '_' + suffix);
    }

    private record CreativeEntry(
            int itemId, String identifier, String displayName,
            String potionKey, int potionColor,
            String enchantmentKey, int enchantmentLevel,
            Map<String, String> blockState, String paintingKey) {
        static CreativeEntry basic(int itemId) {
            String identifier = ItemIdentifiers26_2.identifier(itemId);
            return new CreativeEntry(itemId, identifier,
                    MinecraftItemName26_2.forIdentifier(identifier),
                    "", -1, "", 0, Map.of(), "");
        }

        InventorySlotView toView(int slot) {
            return InventorySlotView.creativeVariant(
                    slot, itemId, 1, displayName,
                    potionKey, potionColor, enchantmentKey,
                    enchantmentLevel, blockState, paintingKey);
        }

        boolean hasComponents() {
            return !potionKey.isBlank() || !enchantmentKey.isBlank()
                    || !blockState.isEmpty() || !paintingKey.isBlank();
        }
    }
}
