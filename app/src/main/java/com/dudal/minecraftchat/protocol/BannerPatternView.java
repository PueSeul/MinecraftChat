package com.dudal.minecraftchat.protocol;

/** One ordered, dyed layer painted on a Minecraft banner. */
public record BannerPatternView(String assetIdentifier, int colorId) {
    public BannerPatternView {
        assetIdentifier = assetIdentifier == null ? "" : assetIdentifier;
        colorId = Math.max(0, Math.min(15, colorId));
    }
}
