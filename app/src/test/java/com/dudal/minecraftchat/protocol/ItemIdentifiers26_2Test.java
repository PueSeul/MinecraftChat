package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;

import org.junit.BeforeClass;
import org.junit.Test;

public final class ItemIdentifiers26_2Test {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void resolvesGlobalItemIdsUsedByThe26_2Protocol() {
        assertEquals("air", ItemIdentifiers26_2.identifier(0));
        assertEquals("stone", ItemIdentifiers26_2.identifier(1));
        assertEquals("polished_granite", ItemIdentifiers26_2.identifier(3));
    }

    @Test
    public void versionRegistryContainsHigh26_2ItemIds() {
        assertEquals("bucket", ItemIdentifiers26_2.identifier(1040));
        assertEquals("water_bucket", ItemIdentifiers26_2.identifier(1041));
    }
}
