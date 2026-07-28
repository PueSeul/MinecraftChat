package com.dudal.minecraftchat.protocol;

import java.util.List;
import java.util.Objects;

/** Read-only view of the server container currently open for the player. */
public final class ContainerInventorySnapshot {
    private static final ContainerInventorySnapshot CLOSED =
            new ContainerInventorySnapshot(
                    false, -1, "", "GENERIC_9X3", 9,
                    List.of(), List.of(),
                    false, false, "", -1, 0, 0);

    private final boolean open;
    private final int containerId;
    private final String title;
    private final String menuType;
    private final int columns;
    private final List<InventorySlotView> slots;
    private final List<InventorySlotView> playerSlots;
    private final boolean craftingTable;
    private final boolean anvil;
    private final String anvilItemName;
    private final int anvilCost;
    private final int experienceLevel;
    private final int stateId;
    private final List<Integer> properties;
    private final List<StonecutterRecipeChoice> stonecutterChoices;
    private final List<LoomPatternChoice> loomPatternChoices;

    ContainerInventorySnapshot(
            boolean open, int containerId, String title, String menuType,
            int columns, List<InventorySlotView> slots,
            List<InventorySlotView> playerSlots,
            boolean craftingTable, boolean anvil,
            String anvilItemName, int anvilCost,
            int experienceLevel, int stateId) {
        this(open, containerId, title, menuType, columns,
                slots, playerSlots, craftingTable, anvil,
                anvilItemName, anvilCost, experienceLevel,
                stateId, List.of());
    }

    ContainerInventorySnapshot(
            boolean open, int containerId, String title, String menuType,
            int columns, List<InventorySlotView> slots,
            List<InventorySlotView> playerSlots,
            boolean craftingTable, boolean anvil,
            String anvilItemName, int anvilCost,
            int experienceLevel, int stateId,
            List<Integer> properties) {
        this(open, containerId, title, menuType, columns,
                slots, playerSlots, craftingTable, anvil,
                anvilItemName, anvilCost, experienceLevel,
                stateId, properties, List.of(), List.of());
    }

    ContainerInventorySnapshot(
            boolean open, int containerId, String title, String menuType,
            int columns, List<InventorySlotView> slots,
            List<InventorySlotView> playerSlots,
            boolean craftingTable, boolean anvil,
            String anvilItemName, int anvilCost,
            int experienceLevel, int stateId,
            List<Integer> properties,
            List<StonecutterRecipeChoice> stonecutterChoices) {
        this(open, containerId, title, menuType, columns,
                slots, playerSlots, craftingTable, anvil,
                anvilItemName, anvilCost, experienceLevel,
                stateId, properties, stonecutterChoices, List.of());
    }

    ContainerInventorySnapshot(
            boolean open, int containerId, String title, String menuType,
            int columns, List<InventorySlotView> slots,
            List<InventorySlotView> playerSlots,
            boolean craftingTable, boolean anvil,
            String anvilItemName, int anvilCost,
            int experienceLevel, int stateId,
            List<Integer> properties,
            List<StonecutterRecipeChoice> stonecutterChoices,
            List<LoomPatternChoice> loomPatternChoices) {
        this.open = open;
        this.containerId = containerId;
        this.title = title == null || title.isBlank() ? "보관함" : title;
        this.menuType = menuType == null || menuType.isBlank()
                ? "GENERIC_9X3" : menuType;
        this.columns = Math.max(1, columns);
        this.slots = List.copyOf(slots);
        this.playerSlots = List.copyOf(playerSlots);
        this.craftingTable = craftingTable;
        this.anvil = anvil;
        this.anvilItemName = anvilItemName == null ? "" : anvilItemName;
        this.anvilCost = anvilCost;
        this.experienceLevel = Math.max(0, experienceLevel);
        this.stateId = stateId;
        this.properties = properties == null
                ? List.of() : List.copyOf(properties);
        this.stonecutterChoices = stonecutterChoices == null
                ? List.of() : List.copyOf(stonecutterChoices);
        this.loomPatternChoices = loomPatternChoices == null
                ? List.of() : List.copyOf(loomPatternChoices);
    }

    public static ContainerInventorySnapshot closed() {
        return CLOSED;
    }

    public boolean isOpen() {
        return open;
    }

    public int getContainerId() {
        return containerId;
    }

    public String getTitle() {
        return title;
    }

    /** Protocol menu kind used to select the matching vanilla screen. */
    public String getMenuType() {
        return menuType;
    }

    public int getColumns() {
        return columns;
    }

    public List<InventorySlotView> getSlots() {
        return slots;
    }

    /** Player storage slots using this window's protocol slot numbers. */
    public List<InventorySlotView> getPlayerSlots() {
        return playerSlots;
    }

    public boolean isCraftingTable() {
        return craftingTable;
    }

    public boolean isAnvil() {
        return anvil;
    }

    public String getAnvilItemName() {
        return anvilItemName;
    }

    /** Server-authoritative level cost, or -1 while no result is available. */
    public int getAnvilCost() {
        return anvilCost;
    }

    public int getExperienceLevel() {
        return experienceLevel;
    }

    public boolean canAffordAnvilCost() {
        return anvilCost >= 0 && experienceLevel >= anvilCost;
    }

    public int getStateId() {
        return stateId;
    }

    public int getProperty(int index) {
        return index < 0 || index >= properties.size()
                ? 0 : properties.get(index);
    }

    public List<StonecutterRecipeChoice> getStonecutterChoices() {
        return stonecutterChoices;
    }

    public List<LoomPatternChoice> getLoomPatternChoices() {
        return loomPatternChoices;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof ContainerInventorySnapshot snapshot
                && open == snapshot.open
                && containerId == snapshot.containerId
                && columns == snapshot.columns
                && craftingTable == snapshot.craftingTable
                && anvil == snapshot.anvil
                && anvilCost == snapshot.anvilCost
                && experienceLevel == snapshot.experienceLevel
                && stateId == snapshot.stateId
                && properties.equals(snapshot.properties)
                && stonecutterChoices.equals(snapshot.stonecutterChoices)
                && loomPatternChoices.equals(snapshot.loomPatternChoices)
                && title.equals(snapshot.title)
                && menuType.equals(snapshot.menuType)
                && anvilItemName.equals(snapshot.anvilItemName)
                && slots.equals(snapshot.slots)
                && playerSlots.equals(snapshot.playerSlots);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                open, containerId, title, menuType, columns, slots,
                playerSlots, craftingTable, anvil,
                anvilItemName, anvilCost, experienceLevel, stateId,
                properties, stonecutterChoices, loomPatternChoices);
    }
}
