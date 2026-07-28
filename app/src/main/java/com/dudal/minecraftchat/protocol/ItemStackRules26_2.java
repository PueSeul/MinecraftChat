package com.dudal.minecraftchat.protocol;

import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;

import java.util.Locale;
import java.util.Objects;

/** Small inventory rules needed to safely predict ordinary container clicks. */
final class ItemStackRules26_2 {
    private ItemStackRules26_2() {}

    static boolean sameItem(ItemStack first, ItemStack second) {
        return first != null && second != null
                && first.getId() == second.getId()
                && Objects.equals(first.getDataComponentsPatch(),
                        second.getDataComponentsPatch());
    }

    static int maxStackSize(ItemStack item) {
        if (item == null) return 0;
        DataComponents patch = item.getDataComponentsPatch();
        if (patch != null) {
            Integer overridden = patch.get(DataComponentTypes.MAX_STACK_SIZE);
            if (overridden != null) {
                return Math.max(1, Math.min(99, overridden));
            }
        }
        String identifier = ItemIdentifiers26_2.identifier(item.getId())
                .toLowerCase(Locale.ROOT);
        int separator = identifier.indexOf(':');
        String path = separator >= 0
                ? identifier.substring(separator + 1) : identifier;
        if (isUnstackable(path)) return 1;
        if (isSixteenStack(path)) return 16;
        return 64;
    }

    static int creativePickAmount(String identifier) {
        if (identifier == null) return 64;
        String normalized = identifier.toLowerCase(Locale.ROOT);
        int separator = normalized.indexOf(':');
        String path = separator >= 0
                ? normalized.substring(separator + 1) : normalized;
        if (isUnstackable(path)) return 1;
        return isSixteenStack(path) ? 16 : 64;
    }

    private static boolean isSixteenStack(String path) {
        return path.equals("ender_pearl")
                || path.equals("snowball")
                || path.equals("egg")
                || path.equals("bucket")
                || path.equals("armor_stand")
                || path.endsWith("_banner")
                || path.endsWith("_sign")
                || path.endsWith("_hanging_sign");
    }

    private static boolean isUnstackable(String path) {
        return path.endsWith("_sword")
                || path.endsWith("_pickaxe")
                || path.endsWith("_axe")
                || path.endsWith("_shovel")
                || path.endsWith("_hoe")
                || path.endsWith("_helmet")
                || path.endsWith("_chestplate")
                || path.endsWith("_leggings")
                || path.endsWith("_boots")
                || path.endsWith("_boat")
                || path.endsWith("_raft")
                || path.endsWith("_minecart")
                || path.endsWith("_bed")
                || path.endsWith("_shulker_box")
                || path.endsWith("_bucket")
                || path.equals("bow")
                || path.equals("crossbow")
                || path.equals("shield")
                || path.equals("elytra")
                || path.equals("trident")
                || path.equals("mace")
                || path.equals("fishing_rod")
                || path.equals("flint_and_steel")
                || path.equals("shears")
                || path.equals("brush")
                || path.equals("carrot_on_a_stick")
                || path.equals("warped_fungus_on_a_stick")
                || path.equals("potion")
                || path.equals("splash_potion")
                || path.equals("lingering_potion")
                || path.equals("written_book")
                || path.equals("writable_book")
                || path.equals("enchanted_book")
                || path.equals("filled_map");
    }
}
