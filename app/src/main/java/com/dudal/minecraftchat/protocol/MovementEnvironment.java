package com.dudal.minecraftchat.protocol;

final class MovementEnvironment {
    static final MovementEnvironment NORMAL =
            new MovementEnvironment(false, false, false, false);

    private final boolean water;
    private final boolean lava;
    private final boolean climbable;
    private final boolean scaffolding;

    MovementEnvironment(boolean water, boolean lava,
                        boolean climbable, boolean scaffolding) {
        this.water = water;
        this.lava = lava;
        this.climbable = climbable;
        this.scaffolding = scaffolding;
    }

    boolean isWater() {
        return water;
    }

    boolean isLava() {
        return lava;
    }

    boolean isClimbable() {
        return climbable;
    }

    boolean isScaffolding() {
        return scaffolding;
    }

    boolean isFluid() {
        return water || lava;
    }
}
