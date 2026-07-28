package com.dudal.minecraftchat.protocol;

import org.junit.Test;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;

import static org.junit.Assert.assertEquals;

public final class MiniMapEntityTest {
    @Test
    public void classifiesMinecartsAndCommonEntityFamilies() {
        assertEquals(MiniMapEntity.Kind.MINECART,
                MiniMapEntity.classify("chest_minecart", false));
        assertEquals(MiniMapEntity.Kind.BOAT,
                MiniMapEntity.classify("oak_chest_boat", false));
        assertEquals(MiniMapEntity.Kind.HUMANOID,
                MiniMapEntity.classify("zombie_villager", false));
        assertEquals(MiniMapEntity.Kind.QUADRUPED,
                MiniMapEntity.classify("skeleton_horse", false));
        assertEquals(MiniMapEntity.Kind.AQUATIC,
                MiniMapEntity.classify("glow_squid", false));
        assertEquals(MiniMapEntity.Kind.PROJECTILE,
                MiniMapEntity.classify("breeze_wind_charge", true));
    }

    @Test
    public void unknownEntitiesUseVisibleGenericFallback() {
        assertEquals(MiniMapEntity.Kind.GENERIC,
                MiniMapEntity.classify("future_mob", false));
    }

    @Test
    public void everyProtocolEntityHasARenderFamily() {
        for (EntityType type : EntityType.values()) {
            if (type == EntityType.PLAYER) continue;
            MiniMapEntity.Kind kind = MiniMapEntity.classify(
                    type.name().toLowerCase(), type.isProjectile());
            org.junit.Assert.assertNotNull(type.name(), kind);
        }
    }
}
