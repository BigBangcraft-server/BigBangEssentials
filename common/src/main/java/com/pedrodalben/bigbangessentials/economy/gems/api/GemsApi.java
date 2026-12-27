package com.pedrodalben.bigbangessentials.economy.gems.api;

import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Stable server-to-server read contract. No dependence on the current catalog. */
public final class GemsApi {
    private GemsApi() {}

    public static int version() { return 1; }

    /** Explicit server opt-in. A closed storefront must never hide ownership. */
    public static boolean salesEnabled() {
        return Boolean.getBoolean("bigbangessentials.gems.shop") || externalSalesEnabled();
    }

    /** Legacy commercial opt-in, independent of enabling in-game spending. */
    public static boolean externalSalesEnabled() {
        return Boolean.getBoolean("bigbangessentials.gems.sales");
    }

    public static boolean safariPaid(UUID player, String kind, UUID receipt, long price) {
        return GemsManager.getInstance().safariPaid(player,kind,receipt,price);
    }

    public static boolean ownsWing(UUID player, String wingId) {
        return isWing(wingId) && entitlements(player).contains(wingId);
    }

    public static Set<String> wings(UUID player) {
        return entitlements(player).stream().filter(GemsApi::isWing).collect(Collectors.toUnmodifiableSet());
    }

    public static Set<String> entitlements(UUID player) {
        return GemsManager.getInstance().entitlements(player);
    }

    public static java.util.concurrent.CompletableFuture<Set<String>> wingsAsync(UUID player) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> wings(player));
    }

    /** Presentation only. No extra SKU, sale, right, selection or receipt. */
    public static boolean allowsWingOverlay(int schema, String id) {
        return schema == 1 && "wing_01".equals(id) && isWing(id)
                && Boolean.getBoolean("bigbangessentials.content.wingPilot");
    }

    public static boolean isWing(String id) {
        return id != null && id.matches("wing_(0[1-9]|1[0-5])");
    }
}
