package com.pedrodalben.bigbangessentials.economy.gems.shop;

import com.pedrodalben.bigbangessentials.economy.gems.api.*;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import java.util.*;

/** One durable debit per owner and product. Never prune or recycle these keys. */
public final class GemShop {
    private GemShop() {}

    public static String prefix(UUID player) {
        return "bbe:owned:v1:" + Objects.requireNonNull(player) + ":";
    }

    public static String safariKey(UUID player, String kind, UUID receipt) {
        return "bbe:safari:v1:" + player + ":" + kind + ":" + receipt;
    }

    static boolean debitBoost(GemsManager manager, UUID player, String kind, UUID receipt, long price) {
        if (price <= 0 || !manager.shopAvailable()) return false;
        var result = manager.debit(new GemDebitRequest(player,price,"gemshop","safari_"+kind,player,
            safariKey(player,kind,receipt),receipt.toString(),Map.of()));
        if (result.failure()==GemOperationFailure.PERSISTENCE_FAILURE)
            throw new IllegalStateException("Confirme o recibo após recuperar a carteira");
        return result.success();
    }

    public static boolean permanent(GemDebitRequest request) {
        return "gemshop".equals(request.source()) && validId(request.purpose())
            && (prefix(request.playerUuid()) + request.purpose()).equals(request.idempotencyKey());
    }

    public static boolean validId(String id) {
        return id != null && id.matches("[a-z][a-z0-9_]{0,47}");
    }

    public static GemOperationResult purchase(GemsManager manager, UUID player, GemCatalog catalog,
                                              GemCatalog.Product quote) {
        return purchase(manager, player, catalog, quote, quote.id());
    }

    /** Different confirmations have separate audit references but contend for a single permanent right. */
    public static GemOperationResult purchase(GemsManager manager, UUID player, GemCatalog catalog,
                                              GemCatalog.Product quote, String requestKey) {
        if (requestKey == null || !requestKey.matches("[a-z0-9_:-]{1,96}"))
            throw new IllegalArgumentException("Referência de compra inválida");
        if (!manager.shopAvailable()) return GemOperationResult.fail(GemOperationFailure.DISABLED, "disabled");
        if (Wardrobe.reserved(quote.category(),quote.id()) || !catalog.products().contains(quote)) throw new IllegalArgumentException("Oferta alterada");
        return debitPermanent(manager, player, quote, requestKey);
    }

    // Only the menu may enter here, after checking the current connection on the server thread.
    static GemOperationResult purchaseWearable(GemsManager manager, UUID player, GemCatalog.Product quote) {
        if (!manager.shopAvailable() || !WardrobeOffers.approved(quote))
            return GemOperationResult.fail(GemOperationFailure.DISABLED, "disabled");
        return debitPermanent(manager, player, quote, UUID.randomUUID().toString());
    }

    private static GemOperationResult debitPermanent(GemsManager manager, UUID player,
                                                     GemCatalog.Product quote, String requestKey) {
        String key = prefix(player) + quote.id();
        return manager.debit(new GemDebitRequest(player, quote.price(), "gemshop", quote.id(), player,
            key, requestKey, Map.of()));
    }

    /** Trusted award sources only. No client command or packet exposes this operation. */
    public static java.util.concurrent.CompletableFuture<GemOperationResult> awardEventAsync(
            UUID player, long amount, String awardId) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() ->
            event(
                GemsManager.getInstance(), player, amount, awardId));
    }

    /** Server integrations only. Reference identifies one award, independent of recipient or amount. */
    public static GemOperationResult event(GemsManager manager, UUID player, long amount, String award) {
        if (!manager.shopAvailable()) return GemOperationResult.fail(GemOperationFailure.DISABLED, "disabled");
        if (award == null || !award.matches("[a-z0-9][a-z0-9_.:-]{0,95}"))
            throw new IllegalArgumentException("Identificador de prêmio inválido");
        return manager.credit(new GemCreditRequest(Objects.requireNonNull(player), amount, "event", "award",
            null, "bbe:event:v1:" + award, award, Map.of()));
    }
}
