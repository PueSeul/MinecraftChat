package com.dudal.minecraftchat.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class MinecraftInventoryGridViewTest {
    @Test
    public void quantityDragStartsFullAndDecreasesToOneOnTheLeft() {
        assertEquals(16, MinecraftInventoryGridView.quantityForDrag(
                16, 0F, 100F));
        assertEquals(16, MinecraftInventoryGridView.quantityForDrag(
                16, 50F, 100F));
        assertEquals(9, MinecraftInventoryGridView.quantityForDrag(
                16, -50F, 100F));
        assertEquals(1, MinecraftInventoryGridView.quantityForDrag(
                16, -100F, 100F));
        assertEquals(1, MinecraftInventoryGridView.quantityForDrag(
                16, -300F, 100F));
    }
}
