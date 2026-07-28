package com.dudal.minecraftchat.protocol;

import java.util.List;

public interface ConnectionListener {
    void onStateChanged(ConnectionState state, String detail);
    void onChat(ChatLine line);
    void onPlayersChanged(List<PlayerView> players);
    void onMiniMapChanged(MiniMapSnapshot snapshot);
    void onInventoryChanged(PlayerInventorySnapshot inventory);
    void onContainerChanged(ContainerInventorySnapshot container);
    void onBookOpened(BookView book);
    void onVitalsChanged(PlayerVitalsSnapshot vitals);
    void onGameModeChanged(PlayerGameModeView gameMode);
    void onAbilitiesChanged(PlayerAbilitiesView abilities);
    void onCommandSuggestions(CommandSuggestions suggestions);
}
