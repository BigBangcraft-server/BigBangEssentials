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

    public static boolean permanent(GemDebitRequest request) {
        return "gemshop".equals(request.source()) && validId(request.purpose())
            && (prefix(request.playerUuid()) + request.purpose()).equals(request.idempotencyKey());
    }

    public static boolean validId(String id) {
        return id != null && id.matches("[a-z][a-z0-9_]{0,47}");
    }

    public static GemOperationResult purchase(GemsManager manager, UUID player, GemCatalog catalog,
                                              GemCatalog.Product quote) {
        if (!manager.shopAvailable()) return GemOperationResult.fail(GemOperationFailure.DISABLED, "disabled");
        if (!catalog.products().contains(quote)) throw new IllegalArgumentException("Oferta alterada");
        String key = prefix(player) + quote.id();
        return manager.debit(new GemDebitRequest(player, quote.price(), "gemshop", quote.id(), player,
            key, quote.id(), Map.of()));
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
