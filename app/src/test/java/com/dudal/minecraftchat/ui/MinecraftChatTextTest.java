package com.dudal.minecraftchat.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class MinecraftChatTextTest {
    @Test
    public void mutesMinecraftColorsWithoutChangingTheirHueOrder() {
        assertEquals(0xff6cc06e, MinecraftChatText.mutedColor(0x55ff55));
        assertEquals(0xffb9c06e, MinecraftChatText.mutedColor(0xffff55));
        assertEquals(0xffb99a48, MinecraftChatText.mutedColor(0xffaa00));
    }
}
