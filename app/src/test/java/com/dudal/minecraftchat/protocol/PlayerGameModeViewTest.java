package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.junit.Test;

public final class PlayerGameModeViewTest {
    @Test
    public void mapsEveryProtocolGameMode() {
        assertEquals(PlayerGameModeView.SURVIVAL,
                PlayerGameModeView.fromProtocol(GameMode.SURVIVAL));
        assertEquals(PlayerGameModeView.CREATIVE,
                PlayerGameModeView.fromProtocol(GameMode.CREATIVE));
        assertEquals(PlayerGameModeView.ADVENTURE,
                PlayerGameModeView.fromProtocol(GameMode.ADVENTURE));
        assertEquals(PlayerGameModeView.SPECTATOR,
                PlayerGameModeView.fromProtocol(GameMode.SPECTATOR));
    }

    @Test
    public void showsVitalsOnlyForModesThatUseSurvivalVitals() {
        assertTrue(PlayerGameModeView.SURVIVAL.showsVitals());
        assertTrue(PlayerGameModeView.ADVENTURE.showsVitals());
        assertFalse(PlayerGameModeView.CREATIVE.showsVitals());
        assertFalse(PlayerGameModeView.SPECTATOR.showsVitals());
    }

    @Test
    public void missingModeFallsBackToSurvival() {
        assertEquals(PlayerGameModeView.SURVIVAL,
                PlayerGameModeView.fromProtocol(null));
    }
}
