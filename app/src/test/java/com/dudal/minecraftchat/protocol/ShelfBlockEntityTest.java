package com.dudal.minecraftchat.protocol;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;

public final class ShelfBlockEntityTest {
    @Test
    public void readsDisplayedItemsFromVanillaShelfNbt() {
        NbtMap first = NbtMap.builder()
                .putByte("Slot", (byte) 0)
                .putString("id", "minecraft:diamond")
                .build();
        NbtMap third = NbtMap.builder()
                .putByte("slot", (byte) 2)
                .putCompound("item", NbtMap.builder()
                        .putString("id", "minecraft:writable_book")
                        .build())
                .build();
        NbtMap shelf = NbtMap.builder()
                .putList("Items", NbtType.COMPOUND, List.of(first, third))
                .build();

        assertEquals(List.of(
                        "minecraft:diamond", "", "minecraft:writable_book"),
                MiniMapTracker.parseShelfItems(shelf));
    }
}
