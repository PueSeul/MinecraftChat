package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.UUID;

public final class MountedVehicleTrackerTest {
    @Test
    public void followsMountedMinecartInsteadOfMovingBodySeparately() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(7, UUID.randomUUID());
        tracker.setSelfPosition(0D, 64D, 0D, 0F, 0F, true);
        tracker.addEntity(12, MiniMapEntity.Kind.MINECART,
                "minecart", 3D, 65D, 4D, 90F);

        MiniMapSnapshot mounted = tracker.setPassengers(12, new int[]{7});
        assertNotNull(tracker.mountedVehicle());
        assertEquals(3D, mounted.getSelfX(), .0001D);
        assertEquals(65.35D, mounted.getSelfY(), .0001D);

        MiniMapSnapshot moved = tracker.moveEntity(12, .5D, 0D, -.25D);
        assertEquals(3.5D, moved.getSelfX(), .0001D);
        assertEquals(3.75D, moved.getSelfZ(), .0001D);
    }

    @Test
    public void stopsFollowingAfterPassengerRemoval() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(7, UUID.randomUUID());
        tracker.setSelfPosition(0D, 64D, 0D, 0F, 0F, true);
        tracker.addEntity(12, MiniMapEntity.Kind.MINECART,
                "minecart", 3D, 65D, 4D, 90F);
        tracker.setPassengers(12, new int[]{7});
        MiniMapSnapshot unmounted = tracker.setPassengers(12, new int[0]);

        assertNull(tracker.mountedVehicle());
        tracker.moveEntity(12, 1D, 0D, 0D);
        assertEquals(unmounted.getSelfX(),
                tracker.snapshot().getSelfX(), .0001D);
    }
}
