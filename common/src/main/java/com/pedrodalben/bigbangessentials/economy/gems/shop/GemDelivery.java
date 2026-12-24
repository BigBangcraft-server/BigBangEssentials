package com.pedrodalben.bigbangessentials.economy.gems.shop;

import com.pedrodalben.bigbangessentials.economy.gems.api.*;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Trusted server worker boundary. No client payloads, endpoint, live transport or
 * default SKU mapping. The caller must hold an authenticated, unexpired claim.
 */
public final class GemDelivery {
    public record Line(UUID lineId, UUID recipient, String sku, String server, int quantity) {}
    public record Receipt(UUID lineId, UUID transactionId) {}

    public interface SandboxStore {
        /** Re-read an approved, reconciled payment and its immutable line from the trusted store. */
        Line verifiedLine(UUID lineId);
        /** Idempotent acknowledgement. A failed ACK leaves the paid line pending. */
        void acknowledge(Receipt receipt);
        /** Hold for compensation/review. Never mint a replacement or debit a negative balance. */
        void hold(UUID lineId, String reason);
    }

    private final GemsManager manager;
    private final SandboxStore store;
    private final Map<String, Long> amounts;

    public GemDelivery(GemsManager manager, SandboxStore store, Map<String, Long> sandboxAmounts) {
        this.manager = Objects.requireNonNull(manager);
        this.store = Objects.requireNonNull(store);
        amounts = Map.copyOf(sandboxAmounts);
        amounts.forEach((sku, value) -> {
            if (!sku.matches("sandbox_[a-z0-9_]{1,48}") || value <= 0)
                throw new IllegalArgumentException("SKU de teste inválido");
        });
    }

    /** Call again with the same line after timeout, missing ACK or restart. */
    public void deliver(UUID lineId) {
        Objects.requireNonNull(lineId);
        Line line = store.verifiedLine(lineId);
        if (line == null || !lineId.equals(line.lineId()) || line.recipient() == null
                || !"bigmoncraft-sandbox".equals(line.server()) || line.quantity() != 1
                || line.sku() == null || !amounts.containsKey(line.sku())) {
            store.hold(lineId, "unverified_line");
            return;
        }
        if (!manager.shopAvailable()) throw new IllegalStateException("Carteira indisponível");
        var result = manager.credit(new GemCreditRequest(line.recipient(), amounts.get(line.sku()),
            "webstore", line.sku(), null, "bbe:web:sandbox:v1:" + lineId, lineId.toString(), Map.of()));
        if (result.success()) {
            store.acknowledge(new Receipt(lineId, result.transactionId()));
            return;
        }
        switch (result.failure()) {
            case PERSISTENCE_FAILURE, DISABLED, SHUTTING_DOWN -> throw new IllegalStateException("Retry " + lineId);
            default -> store.hold(lineId, result.failure().name());
        }
    }
}
