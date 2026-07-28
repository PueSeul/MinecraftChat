package com.dudal.minecraftchat.protocol;

import java.util.Objects;

public final class PlayerVitalsSnapshot {
    private static final PlayerVitalsSnapshot DEFAULT =
            new PlayerVitalsSnapshot(20F, 20F, 20, 5F);

    private final float health;
    private final float maxHealth;
    private final int food;
    private final float saturation;

    PlayerVitalsSnapshot(float health, float maxHealth, int food, float saturation) {
        this.maxHealth = clamp(maxHealth, 1F, 1024F);
        this.health = clamp(health, 0F, this.maxHealth);
        this.food = Math.max(0, Math.min(20, food));
        this.saturation = clamp(saturation, 0F, this.food);
    }

    public static PlayerVitalsSnapshot defaults() {
        return DEFAULT;
    }

    public float getHealth() {
        return health;
    }

    public float getMaxHealth() {
        return maxHealth;
    }

    public int getFood() {
        return food;
    }

    public float getSaturation() {
        return saturation;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PlayerVitalsSnapshot snapshot
                && Float.compare(health, snapshot.health) == 0
                && Float.compare(maxHealth, snapshot.maxHealth) == 0
                && food == snapshot.food
                && Float.compare(saturation, snapshot.saturation) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(health, maxHealth, food, saturation);
    }

    private static float clamp(float value, float minimum, float maximum) {
        if (!Float.isFinite(value)) return minimum;
        return Math.max(minimum, Math.min(maximum, value));
    }
}
