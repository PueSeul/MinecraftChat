package com.dudal.minecraftchat.protocol;

import org.geysermc.mcprotocollib.protocol.data.game.entity.object.Direction;

/**
 * Server interaction target found along the center of the first-person view.
 */
record CrosshairTarget(
        Kind kind,
        int entityId,
        double entityX,
        double entityY,
        double entityZ,
        int blockX,
        int blockY,
        int blockZ,
        Direction face,
        double hitX,
        double hitY,
        double hitZ,
        double distance) {

    enum Kind {
        MISS,
        BLOCK,
        ENTITY
    }

    static CrosshairTarget miss() {
        return new CrosshairTarget(
                Kind.MISS, -1, 0D, 0D, 0D,
                0, 0, 0, Direction.UP,
                0D, 0D, 0D, Double.POSITIVE_INFINITY);
    }

    static CrosshairTarget block(
            int blockX, int blockY, int blockZ,
            Direction face,
            double hitX, double hitY, double hitZ,
            double distance) {
        return new CrosshairTarget(
                Kind.BLOCK, -1, 0D, 0D, 0D,
                blockX, blockY, blockZ, face,
                hitX, hitY, hitZ, distance);
    }

    static CrosshairTarget entity(
            int entityId,
            double entityX, double entityY, double entityZ,
            double hitX, double hitY, double hitZ,
            double distance) {
        return new CrosshairTarget(
                Kind.ENTITY, entityId, entityX, entityY, entityZ,
                0, 0, 0, Direction.UP,
                hitX, hitY, hitZ, distance);
    }
}
