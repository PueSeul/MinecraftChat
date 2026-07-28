package com.dudal.minecraftchat.protocol;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class PlayerInventorySnapshot {
    public static final int HOTBAR_START = 36;
    public static final int HOTBAR_SIZE = 9;
    private static final PlayerInventorySnapshot EMPTY =
            new PlayerInventorySnapshot(emptySlots(), 0, 0);

    private final List<InventorySlotView> slots;
    private final int selectedHotbarSlot;
    private final int stateId;

    PlayerInventorySnapshot(List<InventorySlotView> slots,
                            int selectedHotbarSlot, int stateId) {
        this.slots = List.copyOf(slots);
        this.selectedHotbarSlot = Math.max(0, Math.min(HOTBAR_SIZE - 1,
                selectedHotbarSlot));
        this.stateId = stateId;
    }

    public static PlayerInventorySnapshot empty() {
        return EMPTY;
    }

    public List<InventorySlotView> getSlots() {
        return slots;
    }

    public List<InventorySlotView> getHotbar() {
        List<InventorySlotView> result = new ArrayList<>(HOTBAR_SIZE);
        for (int index = 0; index < HOTBAR_SIZE; index++) {
            int slot = HOTBAR_START + index;
            result.add(slot < slots.size()
                    ? slots.get(slot) : InventorySlotView.empty(slot));
        }
        return List.copyOf(result);
    }

    /** Main 3-row inventory followed by the 9-slot hotbar. */
    public List<InventorySlotView> getStorageSlots() {
        List<InventorySlotView> result = new ArrayList<>(36);
        for (int slot = 9; slot <= 44; slot++) {
            result.add(slot < slots.size()
                    ? slots.get(slot) : InventorySlotView.empty(slot));
        }
        return List.copyOf(result);
    }

    /** Helmet through boots, followed by the off-hand slot. */
    public List<InventorySlotView> getEquipmentSlots() {
        List<InventorySlotView> result = new ArrayList<>(5);
        for (int slot = 5; slot <= 8; slot++) {
            result.add(slot < slots.size()
                    ? slots.get(slot) : InventorySlotView.empty(slot));
        }
        int offhand = 45;
        result.add(offhand < slots.size()
                ? slots.get(offhand)
                : InventorySlotView.empty(offhand));
        return List.copyOf(result);
    }

    public int getSelectedHotbarSlot() {
        return selectedHotbarSlot;
    }

    public int getStateId() {
        return stateId;
    }

    public PlayerInventorySnapshot withSelectedHotbarSlot(int slot) {
        return new PlayerInventorySnapshot(slots, slot, stateId);
    }

    public PlayerInventorySnapshot withDroppedHotbarItem(int hotbarSlot) {
        if (hotbarSlot < 0 || hotbarSlot >= HOTBAR_SIZE) return this;
        int slot = HOTBAR_START + hotbarSlot;
        if (slot >= slots.size()) return this;
        InventorySlotView current = slots.get(slot);
        if (current.isEmpty()) return this;
        List<InventorySlotView> updated = new ArrayList<>(slots);
        updated.set(slot, current.getAmount() <= 1
                ? InventorySlotView.empty(slot)
                : current.withAmount(current.getAmount() - 1));
        return new PlayerInventorySnapshot(updated, hotbarSlot, stateId);
    }

    private static List<InventorySlotView> emptySlots() {
        List<InventorySlotView> result = new ArrayList<>(46);
        for (int slot = 0; slot < 46; slot++) {
            result.add(InventorySlotView.empty(slot));
        }
        return result;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PlayerInventorySnapshot snapshot
                && selectedHotbarSlot == snapshot.selectedHotbarSlot
                && stateId == snapshot.stateId
                && slots.equals(snapshot.slots);
    }

    @Override
    public int hashCode() {
        return Objects.hash(slots, selectedHotbarSlot, stateId);
    }
}
