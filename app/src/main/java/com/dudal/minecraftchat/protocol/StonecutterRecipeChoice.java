package com.dudal.minecraftchat.protocol;

public record StonecutterRecipeChoice(
        int buttonId, InventorySlotView output) {
    public static final int DISPLAY_SLOT_BASE = 20_000;
}
