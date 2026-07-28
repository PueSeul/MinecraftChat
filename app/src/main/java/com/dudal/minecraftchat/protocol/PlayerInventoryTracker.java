package com.dudal.minecraftchat.protocol;

import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundSetPlayerInventoryPacket;

import java.util.ArrayList;
import java.util.List;

final class PlayerInventoryTracker {
    private static final int DEFAULT_SLOT_COUNT = 46;
    private final List<InventorySlotView> slots = new ArrayList<>();
    private final List<ItemStack> rawSlots = new ArrayList<>();
    private int selectedHotbarSlot;
    private int stateId;
    private ItemStack carriedItem;

    PlayerInventoryTracker() {
        clear();
    }

    synchronized PlayerInventorySnapshot clear() {
        slots.clear();
        rawSlots.clear();
        ensureSize(DEFAULT_SLOT_COUNT);
        selectedHotbarSlot = 0;
        stateId = 0;
        carriedItem = null;
        return snapshot();
    }

    synchronized PlayerInventorySnapshot apply(ClientboundContainerSetContentPacket packet) {
        if (packet.getContainerId() != 0) return snapshot();
        slots.clear();
        rawSlots.clear();
        ItemStack[] items = packet.getItems();
        ensureSize(Math.max(DEFAULT_SLOT_COUNT, items.length));
        for (int slot = 0; slot < items.length; slot++) {
            slots.set(slot, view(slot, items[slot]));
            rawSlots.set(slot, items[slot]);
        }
        stateId = packet.getStateId();
        carriedItem = packet.getCarriedItem();
        return snapshot();
    }

    synchronized PlayerInventorySnapshot apply(ClientboundContainerSetSlotPacket packet) {
        if (packet.getContainerId() != 0 && packet.getContainerId() != -2) {
            return snapshot();
        }
        set(packet.getSlot(), packet.getItem());
        stateId = packet.getStateId();
        return snapshot();
    }

    synchronized PlayerInventorySnapshot apply(ClientboundSetPlayerInventoryPacket packet) {
        set(playerMenuSlot(packet.getSlot()), packet.getContents());
        return snapshot();
    }

    /**
     * Mirrors the 36 player slots appended to an open container window into
     * the persistent player inventory. Window slots are main inventory first
     * and hotbar last, while the player inventory uses slots 9..44.
     */
    synchronized PlayerInventorySnapshot applyOpenContainer(
            ClientboundContainerSetContentPacket packet,
            int playerSlotsStart) {
        if (packet.getContainerId() <= 0 || playerSlotsStart < 0) {
            return snapshot();
        }
        ItemStack[] items = packet.getItems();
        int available = Math.min(36,
                Math.max(0, items.length - playerSlotsStart));
        for (int index = 0; index < available; index++) {
            set(playerInventorySlot(index),
                    items[playerSlotsStart + index]);
        }
        return snapshot();
    }

    synchronized PlayerInventorySnapshot applyOpenContainer(
            ClientboundContainerSetSlotPacket packet,
            int playerSlotsStart) {
        int index = packet.getSlot() - playerSlotsStart;
        if (packet.getContainerId() <= 0
                || playerSlotsStart < 0
                || index < 0 || index >= 36) {
            return snapshot();
        }
        set(playerInventorySlot(index), packet.getItem());
        return snapshot();
    }

    synchronized PlayerInventorySnapshot select(int hotbarSlot) {
        if (hotbarSlot < 0 || hotbarSlot >= PlayerInventorySnapshot.HOTBAR_SIZE) {
            throw new IllegalArgumentException("Hotbar slot must be between 0 and 8");
        }
        selectedHotbarSlot = hotbarSlot;
        return snapshot();
    }

    synchronized PlayerInventorySnapshot dropOneFromHotbar(int hotbarSlot) {
        if (hotbarSlot < 0
                || hotbarSlot >= PlayerInventorySnapshot.HOTBAR_SIZE) {
            return snapshot();
        }
        int slot = PlayerInventorySnapshot.HOTBAR_START + hotbarSlot;
        ItemStack current = itemAt(slot);
        if (current == null) return snapshot();
        ItemStack remaining = current.getAmount() <= 1
                ? null
                : new ItemStack(current.getId(), current.getAmount() - 1,
                current.getDataComponentsPatch());
        set(slot, remaining);
        selectedHotbarSlot = hotbarSlot;
        return snapshot();
    }

    synchronized PlayerInventorySnapshot setCreativeHotbarItem(
            int hotbarSlot, ItemStack item) {
        if (hotbarSlot < 0
                || hotbarSlot >= PlayerInventorySnapshot.HOTBAR_SIZE) {
            return snapshot();
        }
        set(PlayerInventorySnapshot.HOTBAR_START + hotbarSlot, item);
        return snapshot();
    }

    synchronized PlayerInventorySnapshot setCreativeMenuSlot(
            int menuSlot, ItemStack item) {
        if (menuSlot < 5 || menuSlot > 45) return snapshot();
        set(menuSlot, item);
        return snapshot();
    }

    synchronized PlayerInventorySnapshot snapshot() {
        return new PlayerInventorySnapshot(slots, selectedHotbarSlot, stateId);
    }

    synchronized ItemStack itemAt(int slot) {
        return slot >= 0 && slot < rawSlots.size() ? rawSlots.get(slot) : null;
    }

    synchronized ItemStack carriedItem() {
        return carriedItem;
    }

    synchronized BookView book(Hand hand) {
        boolean offhand = hand == Hand.OFF_HAND;
        int protocolSlot = offhand
                ? 45 : PlayerInventorySnapshot.HOTBAR_START
                + selectedHotbarSlot;
        int inventorySlot = offhand ? 40 : selectedHotbarSlot;
        return BookView.fromItemStack(
                inventorySlot, itemAt(protocolSlot));
    }

    synchronized int firstEmptyStorageSlot(int firstExcluded,
                                           int secondExcluded) {
        for (int slot = 9; slot <= 44; slot++) {
            if (slot != firstExcluded && slot != secondExcluded
                    && itemAt(slot) == null) {
                return slot;
            }
        }
        return -1;
    }

    private void set(int slot, ItemStack item) {
        if (slot < 0) return;
        ensureSize(slot + 1);
        slots.set(slot, view(slot, item));
        rawSlots.set(slot, item);
    }

    private static int playerInventorySlot(int windowIndex) {
        return windowIndex < 27
                ? 9 + windowIndex
                : 36 + windowIndex - 27;
    }

    /**
     * ClientboundSetPlayerInventoryPacket addresses the Inventory object:
     * hotbar 0..8, storage 9..35, armor 36..39 (feet to head), offhand 40.
     * PlayerMenu uses a different numbering scheme for those same stacks.
     */
    static int playerMenuSlot(int inventorySlot) {
        if (inventorySlot >= 0 && inventorySlot <= 8) {
            return PlayerInventorySnapshot.HOTBAR_START + inventorySlot;
        }
        if (inventorySlot >= 9 && inventorySlot <= 35) {
            return inventorySlot;
        }
        if (inventorySlot >= 36 && inventorySlot <= 39) {
            return 8 - (inventorySlot - 36);
        }
        if (inventorySlot == 40) return 45;
        return inventorySlot;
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
