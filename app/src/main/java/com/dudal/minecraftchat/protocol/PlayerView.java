package com.dudal.minecraftchat.protocol;

import java.util.Objects;
import java.util.UUID;

public final class PlayerView {
    private final UUID id;
    private final String name;
    private final int latency;
    private final String skinUrl;
    private final boolean showHat;
    private final String profileName;
    private final boolean slim;

    public PlayerView(UUID id, String name, int latency) {
        this(id, name, latency, null, true, name, false);
    }

    public PlayerView(UUID id, String name, int latency, String skinUrl, boolean showHat) {
        this(id, name, latency, skinUrl, showHat, name, false);
    }

    public PlayerView(UUID id, String name, int latency, String skinUrl, boolean showHat,
                      String profileName) {
        this(id, name, latency, skinUrl, showHat, profileName, false);
    }

    public PlayerView(UUID id, String name, int latency,
                      String skinUrl, boolean showHat,
                      String profileName, boolean slim) {
        this.id = id;
        this.name = name;
        this.latency = latency;
        this.skinUrl = skinUrl;
        this.showHat = showHat;
        this.profileName = profileName;
        this.slim = slim;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public int getLatency() { return latency; }
    public String getSkinUrl() { return skinUrl; }
    public boolean isShowHat() { return showHat; }
    public String getProfileName() { return profileName; }
    public boolean isSlim() { return slim; }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PlayerView player)) {
            return false;
        }
        return latency == player.latency
                && showHat == player.showHat
                && slim == player.slim
                && Objects.equals(id, player.id)
                && Objects.equals(name, player.name)
                && Objects.equals(skinUrl, player.skinUrl)
                && Objects.equals(profileName, player.profileName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, latency, skinUrl,
                showHat, profileName, slim);
    }
}
