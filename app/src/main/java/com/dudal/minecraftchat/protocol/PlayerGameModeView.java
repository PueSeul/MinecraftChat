package com.dudal.minecraftchat.protocol;

import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;

/**
 * UI-facing copy of the server-authoritative player game mode.
 */
public enum PlayerGameModeView {
    SURVIVAL(true),
    CREATIVE(false),
    ADVENTURE(true),
    SPECTATOR(false);

    private final boolean showsVitals;

    PlayerGameModeView(boolean showsVitals) {
        this.showsVitals = showsVitals;
    }

    public boolean showsVitals() {
        return showsVitals;
    }

    public static PlayerGameModeView defaults() {
        return SURVIVAL;
    }

    static PlayerGameModeView fromProtocol(GameMode gameMode) {
        if (gameMode == null) return defaults();
        return switch (gameMode) {
            case SURVIVAL -> SURVIVAL;
            case CREATIVE -> CREATIVE;
            case ADVENTURE -> ADVENTURE;
            case SPECTATOR -> SPECTATOR;
        };
    }
}
