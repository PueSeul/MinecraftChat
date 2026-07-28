package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.junit.BeforeClass;
import org.junit.Test;

public final class ItemStackRules26_2Test {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void comparesTypeAndComponentsButNotAmount() {
        assertTrue(ItemStackRules26_2.sameItem(
                new ItemStack(1, 3), new ItemStack(1, 40)));
        assertFalse(ItemStackRules26_2.sameItem(
                new ItemStack(1, 3), new ItemStack(2, 3)));
    }

    @Test
    public void exposesSafeVanillaStackLimits() {
        assertEquals(64, ItemStackRules26_2.maxStackSize(
                new ItemStack(1, 1)));
        int bucketId = -1;
        for (int id = 0; id < 1200; id++) {
            if ("bucket".equals(ItemIdentifiers26_2.identifier(id))) {
                bucketId = id;
                break;
            }
        }
        assertTrue(bucketId >= 0);
        assertEquals(16, ItemStackRules26_2.maxStackSize(
                new ItemStack(bucketId, 1)));
    }
}
