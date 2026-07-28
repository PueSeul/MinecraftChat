package com.dudal.minecraftchat.protocol;

/** One server-selectable banner pattern in the open 26.2 loom menu. */
public record LoomPatternChoice(int buttonId, String patternIdentifier) {
    public LoomPatternChoice {
        if (buttonId < 0) {
            throw new IllegalArgumentException("buttonId must be non-negative");
        }
        patternIdentifier = patternIdentifier == null
                ? "" : patternIdentifier;
    }
}
