package com.dudal.minecraftchat.protocol;

import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundSetHealthPacket;

import java.util.List;

final class PlayerVitalsTracker {
    private float health;
    private float maxHealth;
    private int food;
    private float saturation;

    PlayerVitalsTracker() {
        reset();
    }

    synchronized PlayerVitalsSnapshot reset() {
        health = 20F;
        maxHealth = 20F;
        food = 20;
        saturation = 5F;
        return snapshot();
    }

    synchronized PlayerVitalsSnapshot apply(ClientboundSetHealthPacket packet) {
        health = packet.getHealth();
        food = packet.getFood();
        saturation = packet.getSaturation();
        return snapshot();
    }

    synchronized PlayerVitalsSnapshot applyAttributes(List<Attribute> attributes) {
        if (attributes != null) {
            for (Attribute attribute : attributes) {
                if (attribute.getType() == AttributeType.Builtin.MAX_HEALTH) {
                    maxHealth = (float) PlayerMovementAttributes.value(attribute);
                }
            }
        }
        return snapshot();
    }

    synchronized PlayerVitalsSnapshot snapshot() {
        return new PlayerVitalsSnapshot(health, maxHealth, food, saturation);
    }
}
