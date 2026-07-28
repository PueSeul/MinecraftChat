package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.kyori.adventure.text.Component;

import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket;
import org.junit.BeforeClass;
import org.junit.Test;

public final class ContainerInventoryTrackerTest {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void exposesOnlyContainerSlotsFromAChestWindow() {
        ContainerInventoryTracker tracker =
                new ContainerInventoryTracker();
        ContainerInventorySnapshot opened = tracker.open(
                new ClientboundOpenScreenPacket(
                        7, ContainerType.GENERIC_9X3,
                        Component.text("큰 상자")));
        ItemStack[] items = new ItemStack[63];
        items[0] = new ItemStack(1, 12);
        items[26] = new ItemStack(2, 1);
        items[27] = new ItemStack(3, 5);

        ContainerInventorySnapshot content = tracker.apply(
                new ClientboundContainerSetContentPacket(
                        7, 4, items, null));

        assertTrue(opened.isOpen());
        assertEquals(9, opened.getColumns());
        assertEquals(27, content.getSlots().size());
        assertEquals(12, content.getSlots().get(0).getAmount());
        assertEquals(1, content.getSlots().get(26).getAmount());
        assertEquals(36, content.getPlayerSlots().size());
        assertEquals(27, content.getPlayerSlots().get(0).getSlot());
        assertEquals(5, content.getPlayerSlots().get(0).getAmount());
        assertEquals(28, tracker.firstEmptyPlayerSlot(7, 27, -1));
        assertEquals(4, content.getStateId());
    }

    @Test
    public void identifiesCraftingTableResultAndThreeByThreeInputs() {
        ContainerInventoryTracker tracker =
                new ContainerInventoryTracker();
        tracker.open(new ClientboundOpenScreenPacket(
                9, ContainerType.CRAFTING,
                Component.text("제작")));
        ItemStack[] items = new ItemStack[46];
        items[0] = new ItemStack(8, 1);
        items[1] = new ItemStack(9, 2);

        ContainerInventorySnapshot snapshot = tracker.apply(
                new ClientboundContainerSetContentPacket(
                        9, 2, items, null));

        assertTrue(snapshot.isCraftingTable());
        assertEquals(10, snapshot.getSlots().size());
        assertEquals(0, snapshot.getSlots().get(0).getSlot());
        assertEquals(1, snapshot.getSlots().get(1).getSlot());
        assertEquals(36, snapshot.getPlayerSlots().size());
        assertEquals(10, snapshot.getPlayerSlots().get(0).getSlot());
        assertEquals(10, tracker.firstPlayerDestination(
                9, new ItemStack(8, 1)));
    }

    @Test
    public void exposesAnvilInputsResultAndEditableName() {
        ContainerInventoryTracker tracker = new ContainerInventoryTracker();
        tracker.open(new ClientboundOpenScreenPacket(
                11, ContainerType.ANVIL, Component.text("Anvil")));
        ItemStack[] items = new ItemStack[39];
        items[0] = new ItemStack(1, 1);
        items[1] = new ItemStack(2, 1);
        items[2] = new ItemStack(1, 1);

        ContainerInventorySnapshot snapshot = tracker.apply(
                new ClientboundContainerSetContentPacket(
                        11, 3, items, null));

        assertTrue(snapshot.isAnvil());
        assertFalse(snapshot.isCraftingTable());
        assertEquals(3, snapshot.getSlots().size());
        assertEquals(36, snapshot.getPlayerSlots().size());
        assertFalse(snapshot.getAnvilItemName().isBlank());

        ContainerInventorySnapshot cost = tracker.apply(
                new ClientboundContainerSetDataPacket(11, 0, 7));
        assertEquals(7, cost.getAnvilCost());
        assertFalse(cost.canAffordAnvilCost());
        ContainerInventorySnapshot affordable =
                tracker.setExperienceLevel(12);
        assertEquals(12, affordable.getExperienceLevel());
        assertTrue(affordable.canAffordAnvilCost());
    }

    @Test
    public void findsRoomForOneCraftButCancelsWhenPlayerInventoryIsFull() {
        ContainerInventoryTracker tracker = new ContainerInventoryTracker();
        tracker.open(new ClientboundOpenScreenPacket(
                9, ContainerType.CRAFTING, Component.text("Craft")));
        ItemStack[] full = new ItemStack[46];
        for (int slot = 0; slot < full.length; slot++) {
            full[slot] = new ItemStack(2, 64);
        }
        full[0] = new ItemStack(1, 4);
        tracker.apply(new ClientboundContainerSetContentPacket(
                9, 2, full, null));
        assertEquals(-1, tracker.firstPlayerDestination(
                9, full[0]));

        full[12] = new ItemStack(1, 60);
        tracker.apply(new ClientboundContainerSetContentPacket(
                9, 3, full, null));
        assertEquals(12, tracker.firstPlayerDestination(
                9, full[0]));
    }

    @Test
    public void appliesSlotChangesAndClosesTheActiveWindow() {
        ContainerInventoryTracker tracker =
                new ContainerInventoryTracker();
        tracker.open(new ClientboundOpenScreenPacket(
                3, ContainerType.HOPPER, Component.text("호퍼")));

        ContainerInventorySnapshot changed = tracker.apply(
                new ClientboundContainerSetSlotPacket(
                        3, 8, 2, new ItemStack(4, 6)));
        ContainerInventorySnapshot closed = tracker.close(
                new ClientboundContainerClosePacket(3));

        assertEquals(5, changed.getSlots().size());
        assertEquals(6, changed.getSlots().get(2).getAmount());
        assertEquals(8, changed.getStateId());
        assertFalse(closed.isOpen());
    }

    @Test
    public void usesVanillaSlotCountsForSmithingLoomAndStonecutter() {
        assertEquals(4, ContainerInventoryTracker.containerSlotCount(
                ContainerType.SMITHING, 0));
        assertEquals(4, ContainerInventoryTracker.containerSlotCount(
                ContainerType.LOOM, 0));
        assertEquals(2, ContainerInventoryTracker.containerSlotCount(
                ContainerType.STONECUTTER, 0));
    }

    @Test
    public void exposesVanillaLoomPatternOrderAndPatternItemChoice() {
        ContainerInventoryTracker tracker = new ContainerInventoryTracker();
        tracker.open(new ClientboundOpenScreenPacket(
                15, ContainerType.LOOM, Component.text("Loom")));
        ItemStack[] items = new ItemStack[40];
        items[0] = new ItemStack(findItem("white_banner"), 1);
        items[1] = new ItemStack(findItem("red_dye"), 1);

        ContainerInventorySnapshot normal = tracker.apply(
                new ClientboundContainerSetContentPacket(
                        15, 1, items, null));

        assertEquals(32, normal.getLoomPatternChoices().size());
        assertEquals("minecraft:square_bottom_left",
                normal.getLoomPatternChoices().get(0).patternIdentifier());
        assertEquals("minecraft:gradient_up",
                normal.getLoomPatternChoices().get(31).patternIdentifier());

        int creeperPattern = findItem("creeper_banner_pattern");
        items[2] = new ItemStack(creeperPattern, 1);
        ContainerInventorySnapshot special = tracker.apply(
                new ClientboundContainerSetContentPacket(
                        15, 2, items, null));
        assertEquals(1, special.getLoomPatternChoices().size());
        assertEquals("minecraft:creeper",
                special.getLoomPatternChoices().get(0).patternIdentifier());
    }

    private static int findItem(String suffix) {
        for (int id = 0; id < ItemIdentifiers26_2.size(); id++) {
            if (ItemIdentifiers26_2.identifier(id).endsWith(suffix)) {
                return id;
            }
        }
        throw new AssertionError("Missing item: " + suffix);
    }
}
