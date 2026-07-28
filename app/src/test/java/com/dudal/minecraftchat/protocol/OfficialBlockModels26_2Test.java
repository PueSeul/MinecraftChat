package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.BeforeClass;

public final class OfficialBlockModels26_2Test {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void loadsThinOfficialButtonGeometry() {
        int state = findState("oak_button");
        OfficialBlockModels26_2.Model model =
                OfficialBlockModels26_2.forState(state);
        assertNotNull(model);
        assertTrue(model.vertices().length >= 18);
        Bounds bounds = bounds(model.vertices());
        assertTrue(bounds.width() < .6F
                || bounds.height() < .25F
                || bounds.depth() < .6F);
    }

    @Test
    public void loadsDetailedOfficialAnvilGeometry() {
        int state = findState("anvil");
        OfficialBlockModels26_2.Model model =
                OfficialBlockModels26_2.forState(state);
        assertNotNull(model);
        assertTrue(model.vertices().length > 36);
        Bounds bounds = bounds(model.vertices());
        assertTrue(bounds.width() > .7F || bounds.depth() > .7F);
        assertTrue(bounds.height() > .7F);
    }

    @Test
    public void doorCollisionTracksEveryOfficialOpenAndHingePosition() {
        int firstOakDoorState = 5655;
        for (int state = firstOakDoorState;
             state < firstOakDoorState + 64; state++) {
            OfficialBlockModels26_2.Model model =
                    OfficialBlockModels26_2.forState(state);
            assertNotNull(model);
            Bounds rendered = bounds(model.vertices());
            BlockMovementProperties26_2.CollisionBox collision =
                    BlockMovementProperties26_2.collisionBox(
                            state, 0, 0, 0);
            assertNotNull(collision);
            assertNear(rendered.minX(), (float) collision.minX());
            assertNear(rendered.maxX(), (float) collision.maxX());
            assertNear(rendered.minZ(), (float) collision.minZ());
            assertNear(rendered.maxZ(), (float) collision.maxZ());
        }
    }

    private static void assertNear(float expected, float actual) {
        assertTrue("expected=" + expected + " actual=" + actual,
                Math.abs(expected - actual) < .001F);
    }

    private static int findState(String suffix) {
        for (int state = 0;
             state < BlockStateRegistry26_2.stateCount(); state++) {
            if (BlockStateTerrainColors.identifier(state)
                    .endsWith(suffix)) return state;
        }
        throw new AssertionError("Missing state: " + suffix);
    }

    private static Bounds bounds(float[] vertices) {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (int index = 0; index < vertices.length; index += 3) {
            minX = Math.min(minX, vertices[index]);
            minY = Math.min(minY, vertices[index + 1]);
            minZ = Math.min(minZ, vertices[index + 2]);
            maxX = Math.max(maxX, vertices[index]);
            maxY = Math.max(maxY, vertices[index + 1]);
            maxZ = Math.max(maxZ, vertices[index + 2]);
        }
        return new Bounds(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private record Bounds(
            float minX, float minY, float minZ,
            float maxX, float maxY, float maxZ) {
        private float width() { return maxX - minX; }
        private float height() { return maxY - minY; }
        private float depth() { return maxZ - minZ; }
    }
}
