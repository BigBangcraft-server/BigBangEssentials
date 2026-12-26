package com.pedrodalben.bigbangessentials.economy.gems.shop;

import java.util.*;

/**
 * Server-side contract for the wardrobe handshake. The server supplies
 * validated products and receipts. The connection can only narrow that set.
 * No prices, packet handlers or enabled categories are registered here.
 */
public final class Wardrobe {
    private Wardrobe() {}

    private static volatile java.util.function.BooleanSupplier bagStorage = () -> false;

    /** Storage owner registers a nonblocking readiness check. Never use a receipt as proof of storage health. */
    public static void installBagStorage(java.util.function.BooleanSupplier available) {
        bagStorage = Objects.requireNonNull(available);
    }

    static boolean bagsAvailable() {
        if (!Boolean.getBoolean("bigbangessentials.gems.wardrobe.bags")) return false;
        try { return bagStorage.getAsBoolean(); }
        catch (RuntimeException | LinkageError unavailable) { return false; }
    }

    public enum Category {
        HEAD("head",HeadSkillXp.catalog(Set.of("head_rally","head_atlas","head_wisp","head_wyrm","head_pulse","head_reef",
                "head_gala","head_lotus","head_orbit","head_spore","head_comet","head_pilot"))),
        BAG("mochila",Set.of("mochila_treinador","mochila_expedicao","mochila_carvalho","mochila_dragao",
                "mochila_fantasma","mochila_submarina","mochila_pesquisa","mochila_mineracao",
                "mochila_jardim","mochila_raio","mochila_polar","mochila_orbita")),
        ARRIVAL("effects_arrival",Set.of("effects_portal","effects_mare","effects_cristal")),
        AURA("effects_aura",Set.of("effects_orvalho","effects_broto","effects_brasa")),
        CAPTURE("effects_capture",Set.of("effects_estrela","effects_coracao","effects_insignia")),
        TRAIL("effects_trail",Set.of("effects_raio","effects_neve","effects_petala"));

        public final String id;
        public final Set<String> products;
        Category(String id,Set<String> products) { this.id=id; this.products=products; }
    }

    /** One receipt per ID, one selection per effect slot. Do not send unverified IDs. */
    public static Map<String,String> effects(Set<String> approved, Set<String> supported,
                                              Set<String> receipts, Map<String,String> selections) {
        if (approved==null || supported==null || receipts==null || selections==null) return null;
        var result=new HashMap<String,String>();
        for (var slot:Category.values()) if (slot.id.startsWith("effects_"))
            snapshot(slot,approved,supported,receipts,selections.get(slot.id)).map(Snapshot::equipped)
                    .ifPresent(id -> result.put(slot.id,id));
        return Map.copyOf(result);
    }

    public enum State { LOCKED, OWNED, EQUIPPED }

    /** Build anew on the server from the current connection and GemsManager.entitlements.
     * A null receipt snapshot means unavailable. An empty one means no purchases.
     */
    public record Snapshot(Category category, Set<String> visible, Set<String> owned, String equipped) {
        public Snapshot {
            visible=Set.copyOf(visible);
            owned=Set.copyOf(owned);
            if (!category.products.containsAll(visible) || !visible.containsAll(owned))
                throw new IllegalArgumentException("Catálogo incompatível");
            if (equipped!=null && !owned.contains(equipped)) equipped=null;
        }

        public Optional<State> state(String id) {
            if (!visible.contains(id)) return Optional.empty();
            return Optional.of(id.equals(equipped) ? State.EQUIPPED : owned.contains(id) ? State.OWNED : State.LOCKED);
        }

        /** Exclusive slot. Do not use a client snapshot to authorize an equip request. */
        public Snapshot select(String id) {
            if (id!=null && !owned.contains(id)) throw new IllegalArgumentException("Sem recibo");
            return new Snapshot(category,visible,owned,id);
        }

        public boolean canQuote(String id, boolean salesEnabled, Long price) {
            return salesEnabled && price!=null && price>0 && state(id).orElse(null)==State.LOCKED;
        }
    }

    public static Optional<Snapshot> snapshot(Category category, Set<String> approved, Set<String> supported,
                                               Set<String> receipts,String selected) {
        if (supported==null || receipts==null || approved==null) return Optional.empty();
        var visible=new HashSet<>(category.products);
        visible.retainAll(approved);
        visible.retainAll(supported);
        if (visible.isEmpty()) return Optional.empty();
        var owned=new HashSet<>(visible);
        owned.retainAll(receipts);
        return Optional.of(new Snapshot(category,visible,owned,selected));
    }

    // Prevent a hand-edited generic catalog from bypassing the wardrobe handshake.
    static boolean reserved(String category,String id) {
        if ("effects".equals(category) || id.startsWith("effects_")) return true;
        for (var slot:Category.values())
            if (slot.id.equals(category) || id.startsWith(slot.id+"_")) return true;
        return false;
    }
}
