package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.Filterable;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.WritableBookContent;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.WrittenBookContent;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import net.kyori.adventure.text.Component;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundSetPlayerInventoryPacket;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.HashMap;
import java.util.List;

public final class PlayerInventoryTrackerTest {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void tracksFullInventoryAndExposesActualHotbarSlots() {
        PlayerInventoryTracker tracker = new PlayerInventoryTracker();
        ItemStack[] items = new ItemStack[46];
        items[36] = new ItemStack(1, 12);
        items[44] = new ItemStack(2, 1);

        PlayerInventorySnapshot snapshot = tracker.apply(
                new ClientboundContainerSetContentPacket(0, 7, items, null));

        assertEquals(9, snapshot.getHotbar().size());
        assertEquals(12, snapshot.getHotbar().get(0).getAmount());
        assertFalse(snapshot.getHotbar().get(0).isEmpty());
        assertFalse(snapshot.getHotbar().get(8).isEmpty());
        assertEquals(7, snapshot.getStateId());
    }

    @Test
    public void appliesIndividualSlotPacketsAndLocalSelection() {
        PlayerInventoryTracker tracker = new PlayerInventoryTracker();
        tracker.apply(new ClientboundContainerSetSlotPacket(
                0, 3, 38, new ItemStack(4, 6)));
        tracker.apply(new ClientboundSetPlayerInventoryPacket(
                3, new ItemStack(5, 2)));
        PlayerInventorySnapshot selected = tracker.select(3);

        assertEquals(6, selected.getHotbar().get(2).getAmount());
        assertEquals(2, selected.getHotbar().get(3).getAmount());
        assertEquals(3, selected.getSelectedHotbarSlot());
        assertTrue(selected.getHotbar().get(0).isEmpty());
    }

    @Test
    public void mapsDirectPlayerInventorySlotsIntoPlayerMenuSlots() {
        PlayerInventoryTracker tracker = new PlayerInventoryTracker();

        PlayerInventorySnapshot hotbar = tracker.apply(
                new ClientboundSetPlayerInventoryPacket(
                        5, new ItemStack(5, 2)));
        PlayerInventorySnapshot helmet = tracker.apply(
                new ClientboundSetPlayerInventoryPacket(
                        39, new ItemStack(6, 1)));
        PlayerInventorySnapshot offhand = tracker.apply(
                new ClientboundSetPlayerInventoryPacket(
                        40, new ItemStack(7, 1)));

        assertEquals(2, hotbar.getSlots().get(41).getAmount());
        assertEquals(1, helmet.getSlots().get(5).getAmount());
        assertEquals(1, offhand.getSlots().get(45).getAmount());
    }

    @Test
    public void mirrorsPlayerSlotsFromAnOpenContainerWithoutReordering() {
        PlayerInventoryTracker tracker = new PlayerInventoryTracker();
        ItemStack[] items = new ItemStack[63];
        items[27] = new ItemStack(8, 14);
        items[53] = new ItemStack(9, 3);
        items[54] = new ItemStack(10, 7);

        PlayerInventorySnapshot content = tracker.applyOpenContainer(
                new ClientboundContainerSetContentPacket(
                        7, 4, items, null), 27);
        PlayerInventorySnapshot changed = tracker.applyOpenContainer(
                new ClientboundContainerSetSlotPacket(
                        7, 5, 28, new ItemStack(11, 2)), 27);

        assertEquals(14, content.getSlots().get(9).getAmount());
        assertEquals(3, content.getSlots().get(35).getAmount());
        assertEquals(7, content.getSlots().get(36).getAmount());
        assertEquals(2, changed.getSlots().get(10).getAmount());
        assertEquals(8, changed.getSlots().get(9).getItemId());
    }

    @Test
    public void optimisticDropImmediatelyDecrementsAndClearsHotbarStacks() {
        PlayerInventoryTracker tracker = new PlayerInventoryTracker();
        ItemStack[] items = new ItemStack[46];
        items[36] = new ItemStack(1, 2);
        items[37] = new ItemStack(2, 1);
        tracker.apply(new ClientboundContainerSetContentPacket(
                0, 7, items, null));

        PlayerInventorySnapshot oneLeft = tracker.dropOneFromHotbar(0);
        PlayerInventorySnapshot cleared = tracker.dropOneFromHotbar(1);

        assertEquals(1, oneLeft.getHotbar().get(0).getAmount());
        assertTrue(cleared.getHotbar().get(1).isEmpty());
    }

    @Test
    public void creativePlacementDoesNotChangeSelectedHotbarSlot() {
        PlayerInventoryTracker tracker = new PlayerInventoryTracker();
        tracker.select(3);

        PlayerInventorySnapshot snapshot = tracker.setCreativeHotbarItem(
                5, new ItemStack(1, 64));

        assertEquals(3, snapshot.getSelectedHotbarSlot());
        assertEquals(64, snapshot.getHotbar().get(5).getAmount());
    }

    @Test
    public void exposesWritableAndSignedBookContentsFromTheHeldSlot() {
        int writableId = findItem("writable_book");
        int writtenId = findItem("written_book");
        DataComponents writableComponents =
                new DataComponents(new HashMap<>());
        writableComponents.put(DataComponentTypes.WRITABLE_BOOK_CONTENT,
                new WritableBookContent(List.of(
                        new Filterable<>("첫 페이지", null),
                        new Filterable<>("둘째 페이지", null))));
        DataComponents writtenComponents =
                new DataComponents(new HashMap<>());
        writtenComponents.put(DataComponentTypes.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(
                        new Filterable<>("제목", null), "작성자", 0,
                        List.of(new Filterable<>(
                                Component.text("읽을 내용"), null)), true));

        PlayerInventoryTracker tracker = new PlayerInventoryTracker();
        ItemStack[] items = new ItemStack[46];
        items[38] = new ItemStack(
                writableId, 1, writableComponents);
        items[45] = new ItemStack(
                writtenId, 1, writtenComponents);
        tracker.apply(new ClientboundContainerSetContentPacket(
                0, 1, items, null));
        tracker.select(2);

        BookView writable = tracker.book(Hand.MAIN_HAND);
        BookView written = tracker.book(Hand.OFF_HAND);
        assertTrue(writable.isWritable());
        assertEquals(2, writable.getInventorySlot());
        assertEquals(List.of("첫 페이지", "둘째 페이지"),
                writable.getPages());
        assertFalse(written.isWritable());
        assertEquals(40, written.getInventorySlot());
        assertEquals("제목", written.getTitle());
        assertEquals("작성자", written.getAuthor());
        assertEquals(List.of("읽을 내용"), written.getPages());
    }

    private static int findItem(String suffix) {
        for (int item = 0; item < 4_096; item++) {
            if (ItemIdentifiers26_2.identifier(item).endsWith(suffix)) {
                return item;
            }
        }
        throw new AssertionError("Missing item: " + suffix);
    }
}
