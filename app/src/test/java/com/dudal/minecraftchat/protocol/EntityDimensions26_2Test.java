package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class EntityDimensions26_2Test {
    @Test
    public void commonFarmAnimalsKeepDistinctVanillaDimensions() {
        EntityDimensions26_2.Size chicken = EntityDimensions26_2.forEntity(
                "chicken", MiniMapEntity.Kind.QUADRUPED);
        EntityDimensions26_2.Size cow = EntityDimensions26_2.forEntity(
                "cow", MiniMapEntity.Kind.QUADRUPED);
        EntityDimensions26_2.Size pig = EntityDimensions26_2.forEntity(
                "pig", MiniMapEntity.Kind.QUADRUPED);

        assertEquals(0.4F, chicken.width(), 0.0001F);
        assertEquals(0.7F, chicken.height(), 0.0001F);
        assertEquals(1.4F, cow.height(), 0.0001F);
        assertEquals(0.9F, pig.height(), 0.0001F);
        assertTrue(cow.height() > pig.height());
    }

    @Test
    public void minecartUsesVanillaEntityEnvelope() {
        EntityDimensions26_2.Size size = EntityDimensions26_2.forEntity(
                "chest_minecart", MiniMapEntity.Kind.MINECART);
        assertEquals(0.98F, size.width(), 0.0001F);
        assertEquals(0.7F, size.height(), 0.0001F);
    }
}
