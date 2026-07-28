package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;

import net.kyori.adventure.key.Key;

import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeModifier;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.ModifierOperation;
import org.junit.Test;

import java.util.List;

public final class PlayerMovementAttributesTest {
    @Test
    public void defaultsMatchVanillaPlayerMovement() {
        PlayerMovementAttributes attributes = new PlayerMovementAttributes();

        assertEquals(1D, attributes.walkScale(), 0.0001D);
        assertEquals(1D, attributes.flightScale(), 0.0001D);
        assertEquals(0.42D, attributes.jumpVelocity(), 0.0001D);
    }

    @Test
    public void appliesServerMovementAndJumpAttributes() {
        PlayerMovementAttributes attributes = new PlayerMovementAttributes();
        attributes.apply(List.of(
                new Attribute(AttributeType.Builtin.MOVEMENT_SPEED, 0.35D),
                new Attribute(AttributeType.Builtin.FLYING_SPEED, 0.8D),
                new Attribute(AttributeType.Builtin.JUMP_STRENGTH, 0.6D)));

        assertEquals(0.5D, attributes.walkScale(), 0.0001D);
        assertEquals(2D, attributes.flightScale(), 0.0001D);
        assertEquals(0.6D, attributes.jumpVelocity(), 0.0001D);
    }

    @Test
    public void normalizesLegacyPointOneMovementBase() {
        PlayerMovementAttributes attributes = new PlayerMovementAttributes();
        attributes.apply(List.of(new Attribute(
                AttributeType.Builtin.MOVEMENT_SPEED, 0.1D)));

        assertEquals(1D, attributes.walkScale(), 0.0001D);
    }

    @Test
    public void evaluatesVanillaModifierOrder() {
        Attribute attribute = new Attribute(
                AttributeType.Builtin.MOVEMENT_SPEED,
                0.7D,
                List.of(
                        modifier("add", 0.1D, ModifierOperation.ADD),
                        modifier("base", 0.5D, ModifierOperation.ADD_MULTIPLIED_BASE),
                        modifier("total", 0.25D, ModifierOperation.ADD_MULTIPLIED_TOTAL)));

        assertEquals(1.4375D, PlayerMovementAttributes.value(attribute), 0.0001D);
    }

    private static AttributeModifier modifier(
            String name, double amount, ModifierOperation operation) {
        return new AttributeModifier(Key.key("test", name), amount, operation);
    }
}
