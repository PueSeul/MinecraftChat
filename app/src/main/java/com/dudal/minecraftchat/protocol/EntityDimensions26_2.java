package com.dudal.minecraftchat.protocol;

/** Vanilla-sized hit/render dimensions for lightweight entity models. */
public final class EntityDimensions26_2 {
    private EntityDimensions26_2() {}

    public record Size(float width, float height) {}

    public static Size forEntity(String identifier, MiniMapEntity.Kind kind) {
        String type = identifier == null ? "" : identifier.toLowerCase();
        return switch (type) {
            case "chicken" -> new Size(0.4F, 0.7F);
            case "cow", "mooshroom" -> new Size(0.9F, 1.4F);
            case "pig" -> new Size(0.9F, 0.9F);
            case "sheep", "goat" -> new Size(0.9F, 1.3F);
            case "horse", "skeleton_horse", "zombie_horse" ->
                    new Size(1.3965F, 1.6F);
            case "donkey", "mule" -> new Size(1.3965F, 1.5F);
            case "llama", "trader_llama" -> new Size(0.9F, 1.87F);
            case "camel" -> new Size(1.7F, 2.375F);
            case "wolf" -> new Size(0.6F, 0.85F);
            case "cat", "ocelot", "fox" -> new Size(0.6F, 0.7F);
            case "rabbit" -> new Size(0.4F, 0.5F);
            case "panda" -> new Size(1.3F, 1.25F);
            case "polar_bear" -> new Size(1.4F, 1.4F);
            case "hoglin", "zoglin" -> new Size(1.3965F, 1.4F);
            case "ravager" -> new Size(1.95F, 2.2F);
            case "sniffer" -> new Size(1.9F, 1.75F);
            case "armadillo" -> new Size(0.7F, 0.65F);
            case "turtle" -> new Size(1.2F, 0.4F);
            case "spider", "cave_spider" -> new Size(
                    type.equals("cave_spider") ? 0.7F : 1.4F,
                    type.equals("cave_spider") ? 0.5F : 0.9F);
            case "frog" -> new Size(0.5F, 0.5F);
            case "strider" -> new Size(0.9F, 1.7F);
            case "minecart", "chest_minecart", "furnace_minecart",
                    "tnt_minecart", "hopper_minecart",
                    "command_block_minecart", "spawner_minecart" ->
                    new Size(0.98F, 0.7F);
            default -> fallback(kind);
        };
    }

    private static Size fallback(MiniMapEntity.Kind kind) {
        return switch (kind) {
            case ARMOR_STAND -> new Size(0.5F, 1.975F);
            case MINECART -> new Size(0.98F, 0.7F);
            case BOAT -> new Size(1.375F, 0.5625F);
            case QUADRUPED -> new Size(0.9F, 1.3F);
            case FLYING, AQUATIC -> new Size(1.0F, 0.8F);
            case PROJECTILE -> new Size(0.3F, 0.3F);
            case DISPLAY -> new Size(1F, 1F);
            default -> new Size(0.6F, 1.8F);
        };
    }
}
