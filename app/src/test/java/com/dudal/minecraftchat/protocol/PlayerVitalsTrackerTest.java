package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;

import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeModifier;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.ModifierOperation;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundSetHealthPacket;
import org.junit.Test;

import java.util.List;

public final class PlayerVitalsTrackerTest {
    @Test
    public void tracksServerHealthFoodAndSaturation() {
        PlayerVitalsTracker tracker = new PlayerVitalsTracker();

        PlayerVitalsSnapshot snapshot = tracker.apply(
                new ClientboundSetHealthPacket(13.5F, 7, 2.5F));

        assertEquals(13.5F, snapshot.getHealth(), 0.0001F);
        assertEquals(20F, snapshot.getMaxHealth(), 0.0001F);
        assertEquals(7, snapshot.getFood());
        assertEquals(2.5F, snapshot.getSaturation(), 0.0001F);
    }

    @Test
    public void appliesModifiedMaximumHealthWithoutLosingRawHealth() {
        PlayerVitalsTracker tracker = new PlayerVitalsTracker();
        tracker.apply(new ClientboundSetHealthPacket(30F, 20, 5F));

        PlayerVitalsSnapshot beforeAttribute = tracker.snapshot();
        assertEquals(20F, beforeAttribute.getHealth(), 0.0001F);

        PlayerVitalsSnapshot afterAttribute = tracker.applyAttributes(List.of(
                new Attribute(
                        AttributeType.Builtin.MAX_HEALTH,
                        20D,
                        List.of(new AttributeModifier(
                                net.kyori.adventure.key.Key.key("test", "bonus"),
                                10D,
                                ModifierOperation.ADD)))));

        assertEquals(30F, afterAttribute.getHealth(), 0.0001F);
        assertEquals(30F, afterAttribute.getMaxHealth(), 0.0001F);
    }
}
