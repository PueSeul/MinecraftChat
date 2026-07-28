package com.dudal.minecraftchat.protocol;

import java.util.Objects;

/** Lightweight world entity data used by the mobile 3D renderer. */
public final class MiniMapEntity {
    public enum Kind {
        ARMOR_STAND,
        ITEM,
        MINECART,
        BOAT,
        HUMANOID,
        QUADRUPED,
        FLYING,
        AQUATIC,
        PROJECTILE,
        DISPLAY,
        GENERIC
    }

    private final int entityId;
    private final Kind kind;
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final String itemIdentifier;
    private final String typeIdentifier;
    private final long hitAnimationStartedAtMillis;
    private final int hitDirection;
    private final float hitDamage;
    private final float movementSpeed;
    private final long lastMovementMillis;

    MiniMapEntity(int entityId, Kind kind,
                  double x, double y, double z, float yaw) {
        this(entityId, kind, x, y, z, yaw, "");
    }

    MiniMapEntity(int entityId, Kind kind,
                  double x, double y, double z, float yaw,
                  String itemIdentifier) {
        this(entityId, kind, x, y, z, yaw, itemIdentifier,
                kind.name().toLowerCase());
    }

    MiniMapEntity(int entityId, Kind kind,
                  double x, double y, double z, float yaw,
                  String itemIdentifier, String typeIdentifier) {
        this(entityId, kind, x, y, z, yaw, itemIdentifier, typeIdentifier,
                0L, 1, 0F, 0F, 0L);
    }

    MiniMapEntity(int entityId, Kind kind,
                  double x, double y, double z, float yaw,
                  String itemIdentifier, String typeIdentifier,
                  long hitAnimationStartedAtMillis,
                  int hitDirection, float hitDamage) {
        this(entityId, kind, x, y, z, yaw,
                itemIdentifier, typeIdentifier,
                hitAnimationStartedAtMillis, hitDirection, hitDamage,
                0F, 0L);
    }

    MiniMapEntity(int entityId, Kind kind,
                  double x, double y, double z, float yaw,
                  String itemIdentifier, String typeIdentifier,
                  long hitAnimationStartedAtMillis,
                  int hitDirection, float hitDamage,
                  float movementSpeed, long lastMovementMillis) {
        this.entityId = entityId;
        this.kind = Objects.requireNonNull(kind);
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.itemIdentifier = itemIdentifier == null ? "" : itemIdentifier;
        this.typeIdentifier = typeIdentifier == null ? "" : typeIdentifier;
        this.hitAnimationStartedAtMillis = hitAnimationStartedAtMillis;
        this.hitDirection = hitDirection < 0 ? -1 : 1;
        this.hitDamage = Math.max(0F, hitDamage);
        this.movementSpeed = Math.max(0F, movementSpeed);
        this.lastMovementMillis = Math.max(0L, lastMovementMillis);
    }

    public int getEntityId() { return entityId; }
    public Kind getKind() { return kind; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public float getYaw() { return yaw; }
    public String getItemIdentifier() { return itemIdentifier; }
    public String getTypeIdentifier() { return typeIdentifier; }
    public long getHitAnimationStartedAtMillis() {
        return hitAnimationStartedAtMillis;
    }
    public int getHitDirection() { return hitDirection; }
    public float getHitDamage() { return hitDamage; }
    public float getMovementSpeed() { return movementSpeed; }
    public long getLastMovementMillis() { return lastMovementMillis; }

    /** Maps every protocol entity to a cheap, recognizable low-poly family. */
    public static Kind classify(String typeIdentifier, boolean projectile) {
        String type = typeIdentifier == null
                ? "" : typeIdentifier.toLowerCase();
        if (type.equals("armor_stand")) return Kind.ARMOR_STAND;
        if (type.equals("item")) return Kind.ITEM;
        if (type.contains("minecart")) return Kind.MINECART;
        if (type.contains("boat") || type.contains("raft")) return Kind.BOAT;
        if (projectile || type.contains("arrow") || type.contains("fireball")
                || type.contains("potion") || type.contains("snowball")
                || type.contains("wind_charge") || type.equals("trident")) {
            return Kind.PROJECTILE;
        }
        if (type.contains("display") || type.equals("item_frame")
                || type.equals("glow_item_frame") || type.equals("painting")) {
            return Kind.DISPLAY;
        }
        if (containsAny(type, "cod", "salmon", "pufferfish", "tropical_fish",
                "squid", "dolphin", "guardian", "axolotl", "tadpole",
                "nautilus")) return Kind.AQUATIC;
        if (containsAny(type, "bat", "bee", "allay", "parrot", "phantom",
                "vex", "ghast", "blaze", "ender_dragon")) return Kind.FLYING;
        if (containsAny(type, "cow", "pig", "sheep", "horse", "donkey",
                "mule", "llama", "camel", "goat", "wolf", "cat", "fox",
                "rabbit", "panda", "bear", "hoglin", "zoglin", "ravager",
                "sniffer", "armadillo", "turtle", "spider", "chicken",
                "frog", "strider", "ocelot", "mooshroom")) {
            return Kind.QUADRUPED;
        }
        if (containsAny(type, "zombie", "skeleton", "villager", "piglin",
                "pillager", "vindicator", "evoker", "witch", "enderman",
                "creeper", "player", "mannequin", "giant", "warden",
                "snow_golem", "iron_golem", "copper_golem", "bogged",
                "breeze", "drowned", "husk", "stray", "wither")) {
            return Kind.HUMANOID;
        }
        return Kind.GENERIC;
    }

    private static boolean containsAny(String value, String... needles) {
        for (String needle : needles) {
            if (value.contains(needle)) return true;
        }
        return false;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof MiniMapEntity entity)) return false;
        return entityId == entity.entityId
                && Double.compare(x, entity.x) == 0
                && Double.compare(y, entity.y) == 0
                && Double.compare(z, entity.z) == 0
                && Float.compare(yaw, entity.yaw) == 0
                && kind == entity.kind
                && itemIdentifier.equals(entity.itemIdentifier)
                && typeIdentifier.equals(entity.typeIdentifier)
                && hitAnimationStartedAtMillis
                == entity.hitAnimationStartedAtMillis
                && hitDirection == entity.hitDirection
                && Float.compare(hitDamage, entity.hitDamage) == 0
                && Float.compare(movementSpeed, entity.movementSpeed) == 0
                && lastMovementMillis == entity.lastMovementMillis;
    }

    @Override
    public int hashCode() {
        return Objects.hash(entityId, kind, x, y, z, yaw,
                itemIdentifier, typeIdentifier,
                hitAnimationStartedAtMillis, hitDirection, hitDamage,
                movementSpeed, lastMovementMillis);
    }
}
