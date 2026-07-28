package com.dudal.minecraftchat.protocol;

public enum MovementDirection {
    NORTH(0, -1),
    SOUTH(0, 1),
    WEST(-1, 0),
    EAST(1, 0);

    private final int x;
    private final int z;

    MovementDirection(int x, int z) {
        this.x = x;
        this.z = z;
    }

    int x() {
        return x;
    }

    int z() {
        return z;
    }
}
