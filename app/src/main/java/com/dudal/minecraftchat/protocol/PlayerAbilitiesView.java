package com.dudal.minecraftchat.protocol;

import java.util.Objects;

public final class PlayerAbilitiesView {
    private static final PlayerAbilitiesView DEFAULT =
            new PlayerAbilitiesView(false, false, false, false, 0.05F, 0.1F);

    private final boolean invincible;
    private final boolean canFly;
    private final boolean flying;
    private final boolean creative;
    private final float flySpeed;
    private final float walkSpeed;

    PlayerAbilitiesView(boolean invincible, boolean canFly, boolean flying,
                        boolean creative, float flySpeed, float walkSpeed) {
        this.invincible = invincible;
        this.canFly = canFly;
        this.flying = flying;
        this.creative = creative;
        this.flySpeed = flySpeed;
        this.walkSpeed = walkSpeed;
    }

    public static PlayerAbilitiesView defaults() {
        return DEFAULT;
    }

    public boolean isInvincible() {
        return invincible;
    }

    public boolean canFly() {
        return canFly;
    }

    public boolean isFlying() {
        return flying;
    }

    public boolean isCreative() {
        return creative;
    }

    public float getFlySpeed() {
        return flySpeed;
    }

    public float getWalkSpeed() {
        return walkSpeed;
    }

    PlayerAbilitiesView withFlying(boolean value) {
        return new PlayerAbilitiesView(
                invincible, canFly, value, creative, flySpeed, walkSpeed);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PlayerAbilitiesView view
                && invincible == view.invincible
                && canFly == view.canFly
                && flying == view.flying
                && creative == view.creative
                && Float.compare(flySpeed, view.flySpeed) == 0
                && Float.compare(walkSpeed, view.walkSpeed) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(invincible, canFly, flying, creative, flySpeed, walkSpeed);
    }
}
