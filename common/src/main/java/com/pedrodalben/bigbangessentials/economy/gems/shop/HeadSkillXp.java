package com.pedrodalben.bigbangessentials.economy.gems.shop;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Optional server-only bridge. Never queries storage from a gameplay event. */
public final class HeadSkillXp {
    private HeadSkillXp() {}

    public static final long PRICE_GEMS = 15L;
    static final Map<String, String> SKILLS = Map.ofEntries(
        Map.entry("head_pilot", "acrobatics"),
        Map.entry("head_brew", "alchemy"),
        Map.entry("head_quiver", "archery"),
        Map.entry("head_tusk", "axes"),
        Map.entry("head_bolt", "crossbows"),
        Map.entry("head_dune", "excavation"),
        Map.entry("head_fly", "fishing"),
        Map.entry("head_spore", "herbalism"),
        Map.entry("head_forge", "maces"),
        Map.entry("head_lamp", "mining"),
        Map.entry("head_orbit", "repair"),
        Map.entry("head_gala", "salvage"),
        Map.entry("head_comet", "smelting"),
        Map.entry("head_lance", "spears"),
        Map.entry("head_wyrm", "swords"),
        Map.entry("head_pulse", "taming"),
        Map.entry("head_reef", "tridents"),
        Map.entry("head_wisp", "unarmed"),
        Map.entry("head_pine", "woodcutting"),
        Map.entry("head_atlas", "hunter"),
        Map.entry("head_lotus", "breeder"),
        Map.entry("head_rally", "trainer"),
        Map.entry("head_scale", "researcher"));
    private static final Set<String> DERIVED = Set.of("salvage", "smelting");
    private static final String CONFIG = "bigbangessentials.gems.headXp.";
    private static volatile Function<UUID, String> verified;

    /** Both receipt backends must agree with the signed-off wardrobe prices. */
    public static boolean acceptsReceipt(String product, long paid) {
        if (product == null || paid <= 0) return false;
        if (product.startsWith("head_")) return paid == PRICE_GEMS && SKILLS.containsKey(product);
        if (product.startsWith("mochila_")) return paid == 25 && Wardrobe.Category.BAG.products.contains(product);
        if (product.startsWith("effects_")) {
            if (paid != 20) return false;
            for (var slot : Wardrobe.Category.values())
                if (slot.id.startsWith("effects_") && slot.products.contains(product)) return true;
            return false;
        }
        return true;
    }

    // Keep legacy catalog size until both ends of private_v2 are installed.
    static Set<String> catalog(Set<String> legacy) {
        return Boolean.getBoolean(CONFIG + "preview23") ? SKILLS.keySet() : legacy;
    }

    /** Server thread only. The provider returns the single selection from a current receipt snapshot. */
    public static void bind(Function<UUID, String> selection) {
        verified = java.util.Objects.requireNonNull(selection);
    }

    static String currentSelection(UUID player) {
        var source = verified;
        return source == null ? null : source.apply(player);
    }

    public static int percent(UUID player, String skill) {
        return skill == null || DERIVED.contains(skill) ? 0 : verifiedRate(player, skill);
    }

    /** Local practice only. Never forward this value to the classic XP or parent split. */
    public static int practicePercent(UUID player, String skill) {
        if (skill == null || !DERIVED.contains(skill) || !Boolean.getBoolean("bigbangskills.headPractice.enabled")) return 0;
        return verifiedRate(player, skill);
    }

    private static int verifiedRate(UUID player, String skill) {
        try {
            if (player == null
                    || !Boolean.getBoolean(CONFIG + "preview23") || !Boolean.getBoolean(CONFIG + "enabled")) return 0;
            var selection = verified;
            if (selection == null) return 0;
            String head = selection.apply(player);
            if (head == null || !skill.equals(SKILLS.get(head))) return 0;
            return configuredRate(head);
        } catch (RuntimeException | LinkageError unavailable) {
            return 0;
        }
    }

    static int configuredRate(String head) {
        String skill = SKILLS.get(head);
        if (skill == null || verified == null || !Boolean.getBoolean(CONFIG + "preview23")
                || !Boolean.getBoolean(CONFIG + "enabled")
                || DERIVED.contains(skill) && !Boolean.getBoolean("bigbangskills.headPractice.enabled")) return 0;
        try {
            int value = Integer.parseInt(System.getProperty(CONFIG + head, "10"));
            return value >= 0 && value <= 10 ? value : 0;
        } catch (RuntimeException | LinkageError unavailable) {
            return 0;
        }
    }
}
