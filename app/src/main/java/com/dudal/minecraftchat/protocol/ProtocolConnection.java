package com.dudal.minecraftchat.protocol;

import java.util.List;

public interface ProtocolConnection {
    void connect();
    void disconnect();
    void sendChat(String message) throws Exception;
    void requestCommandSuggestions(String input) throws Exception;
    void movePlayer(MovementDirection direction) throws Exception;
    void movePlayer(double x, double z) throws Exception;
    void lookPlayer(float yaw, float pitch) throws Exception;
    void jump() throws Exception;
    void descend() throws Exception;
    void setJumping(boolean jumping) throws Exception;
    void setShift(boolean shift) throws Exception;
    void toggleFlight() throws Exception;
    void leftClick() throws Exception;
    long estimateLeftClickHoldDurationMillis() throws Exception;
    void startLeftClickHold() throws Exception;
    boolean isLeftClickHoldTargetStillAimed() throws Exception;
    void finishLeftClickHold(boolean cancelled) throws Exception;
    void rightClick() throws Exception;
    void editBook(int inventorySlot, List<String> pages, String title)
            throws Exception;
    void moveInventoryItem(int containerId, int sourceSlot, int targetSlot)
            throws Exception;
    void moveInventoryItemAmount(
            int containerId, int sourceSlot, int targetSlot, int amount)
            throws Exception;
    void quickMoveInventoryItem(int containerId, int slot) throws Exception;
    void craftInventoryItemOnce(int containerId, int slot) throws Exception;
    void renameAnvilItem(int containerId, String name) throws Exception;
    void closeContainer(int containerId) throws Exception;
    void selectHotbarSlot(int slot) throws Exception;
    void dropHotbarItem(int slot) throws Exception;
    void equipHotbarItem(int slot) throws Exception;
    void equipInventoryItem(int containerId, int slot) throws Exception;
    void placeCreativeItem(InventorySlotView item, int hotbarSlot)
            throws Exception;
    void deleteCreativeInventoryItem(int menuSlot) throws Exception;
    void selectStonecutterRecipe(int containerId, int buttonId)
            throws Exception;
    void selectLoomPattern(int containerId, int buttonId)
            throws Exception;
    boolean isConnected();
}
