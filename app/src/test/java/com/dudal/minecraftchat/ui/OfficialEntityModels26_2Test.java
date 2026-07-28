package com.dudal.minecraftchat.ui;

import com.dudal.minecraftchat.protocol.MiniMapEntity;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class OfficialEntityModels26_2Test {
    @Test
    public void loadsOfficialRegisteredLayerGeometry() {
        assertEquals(10, model("cow", MiniMapEntity.Kind.QUADRUPED)
                .cubes().length);
        assertEquals(8, model("chicken", MiniMapEntity.Kind.QUADRUPED)
                .cubes().length);
        assertEquals(5, model("minecart", MiniMapEntity.Kind.MINECART)
                .cubes().length);
        // LayerDefinitions contains an 8x8 equipment alignment cube that the
        // runtime ArmorStandModel hides. The mobile mesh must omit it too.
        assertEquals(10, model("armor_stand", MiniMapEntity.Kind.ARMOR_STAND)
                .cubes().length);
        assertEquals(12, OfficialEntityModels26_2.player().cubes().length);
    }

    @Test
    public void mapsProtocolBoatNamesToOfficialWoodLayers() {
        assertEquals(9, model("oak_boat", MiniMapEntity.Kind.BOAT)
                .cubes().length);
        assertEquals(12, model("spruce_chest_boat", MiniMapEntity.Kind.BOAT)
                .cubes().length);
    }

    private static OfficialEntityModels26_2.Model model(
            String type, MiniMapEntity.Kind kind) {
        OfficialEntityModels26_2.Model model =
                OfficialEntityModels26_2.forEntity(type, kind);
        assertNotNull(model);
        return model;
    }
}
