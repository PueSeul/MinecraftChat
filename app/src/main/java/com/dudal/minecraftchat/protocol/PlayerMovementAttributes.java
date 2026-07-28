package com.dudal.minecraftchat.protocol;

import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeModifier;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.ModifierOperation;

import java.util.List;

final class PlayerMovementAttributes {
    private static final double DEFAULT_MOVEMENT_SPEED = 0.7D;
    private static final double DEFAULT_FLYING_SPEED = 0.4D;
    private static final double DEFAULT_JUMP_STRENGTH = 0.42D;

    private double movementSpeed;
    private double flyingSpeed;
    private double jumpStrength;

    PlayerMovementAttributes() {
        reset();
    }

    synchronized void reset() {
        movementSpeed = DEFAULT_MOVEMENT_SPEED;
        flyingSpeed = DEFAULT_FLYING_SPEED;
        jumpStrength = DEFAULT_JUMP_STRENGTH;
    }

    synchronized void apply(List<Attribute> attributes) {
        if (attributes == null) return;
        for (Attribute attribute : attributes) {
            double value = value(attribute);
            if (attribute.getType() == AttributeType.Builtin.MOVEMENT_SPEED) {
                movementSpeed = value;
            } else if (attribute.getType() == AttributeType.Builtin.FLYING_SPEED) {
                flyingSpeed = value;
            } else if (attribute.getType() == AttributeType.Builtin.JUMP_STRENGTH) {
                jumpStrength = value;
            }
        }
    }

    synchronized double walkScale() {
        // ViaVersion keeps legacy servers' 0.1-based movement attribute,
        // while current 26.2 uses a 0.7 base. Normalize either representation
        // to the same vanilla walking speed.
        double base = movementSpeed < 0.35D ? 0.1D : DEFAULT_MOVEMENT_SPEED;
        return clamp(movementSpeed / base, 0D, 8D);
    }

    synchronized double flightScale() {
        return clamp(flyingSpeed / DEFAULT_FLYING_SPEED, 0D, 8D);
    }

    synchronized double jumpVelocity() {
        return clamp(jumpStrength, 0D, 4D);
    }

    static double value(Attribute attribute) {
        double base = attribute.getValue();
        double result = base;
        for (AttributeModifier modifier : attribute.getModifiers()) {
            if (modifier.getOperation() == ModifierOperation.ADD) {
                result += modifier.getAmount();
            }
        }
        double multipliedBase = result;
        for (AttributeModifier modifier : attribute.getModifiers()) {
            if (modifier.getOperation() == ModifierOperation.ADD_MULTIPLIED_BASE) {
                multipliedBase += base * modifier.getAmount();
            }
        }
        for (AttributeModifier modifier : attribute.getModifiers()) {
            if (modifier.getOperation() == ModifierOperation.ADD_MULTIPLIED_TOTAL) {
                multipliedBase *= 1D + modifier.getAmount();
            }
        }
        return multipliedBase;
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
