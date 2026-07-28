package com.dudal.minecraftchat.protocol;

import java.util.Objects;
import java.util.UUID;

public final class MiniMapPlayer {
    private final UUID id;
    private final String name;
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float movementSpeed;
    private final long lastMovementMillis;
    private final long hurtAnimationStartedAtMillis;

    MiniMapPlayer(UUID id, String name,
                  double x, double y, double z, float yaw) {
        this(id, name, x, y, z, yaw, 0F, 0L);
    }

    MiniMapPlayer(UUID id, String name,
                  double x, double y, double z, float yaw,
                  float movementSpeed, long lastMovementMillis) {
        this(id, name, x, y, z, yaw,
                movementSpeed, lastMovementMillis, 0L);
    }

    MiniMapPlayer(UUID id, String name,
                  double x, double y, double z, float yaw,
                  float movementSpeed, long lastMovementMillis,
                  long hurtAnimationStartedAtMillis) {
        this.id = id;
        this.name = name;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.movementSpeed = Math.max(0F, movementSpeed);
        this.lastMovementMillis = Math.max(0L, lastMovementMillis);
        this.hurtAnimationStartedAtMillis = Math.max(
                0L, hurtAnimationStartedAtMillis);
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public float getYaw() { return yaw; }
    public float getMovementSpeed() { return movementSpeed; }
    public long getLastMovementMillis() { return lastMovementMillis; }
    public long getHurtAnimationStartedAtMillis() {
        return hurtAnimationStartedAtMillis;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MiniMapPlayer player)) {
            return false;
        }
        return Double.compare(x, player.x) == 0
                && Double.compare(y, player.y) == 0
                && Double.compare(z, player.z) == 0
                && Float.compare(yaw, player.yaw) == 0
                && Float.compare(movementSpeed, player.movementSpeed) == 0
                && lastMovementMillis == player.lastMovementMillis
                && hurtAnimationStartedAtMillis
                == player.hurtAnimationStartedAtMillis
                && Objects.equals(id, player.id)
                && Objects.equals(name, player.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, x, y, z, yaw,
                movementSpeed, lastMovementMillis,
                hurtAnimationStartedAtMillis);
    }
}
