package com.pedrodalben.bigbangessentials.fabric.bank;

import com.pedrodalben.bigbangessentials.api.EconomyAPI;
import com.pedrodalben.bigbangessentials.api.economy.DatabaseEconomyService;
import com.pedrodalben.bigbangessentials.api.economy.EconomyOperationFingerprint;
import com.pedrodalben.bigbangessentials.api.economy.EconomyOperationReceipt;
import com.pedrodalben.bigbangessentials.api.economy.EconomyOperationStatus;
import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.database.api.DatabaseAPI;
import com.pedrodalben.bigbangessentials.economy.managers.EconomyManager;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

final class BankCredit {
    private BankCredit() {}

    static boolean available() {
        if (!DatabaseAPI.isAvailable() || !"DATABASE".equals(ConfigManager.getEconomyBackend())) return false;
        var economy = EconomyManager.getInstance();
        return economy.isDatabaseBacked() && economy.isEnabled();
    }

    static CompletableFuture<EconomyOperationReceipt> find(BankLedger.Entry entry) {
        return new DatabaseEconomyService().findOperation(entry.key()).thenApply(receipt -> receipt.orElse(null));
    }

    static CompletableFuture<EconomyOperationReceipt> credit(BankLedger.Entry entry) {
        return find(entry).thenCompose(existing -> {
            if (existing != null || entry.coins().scale() != ConfigManager.getEconomyCurrencyScale()) {
                return CompletableFuture.completedFuture(existing);
            }
            return EconomyAPI.depositAsync(entry.player(), entry.coins(), entry.key(),
                    "Câmbio CobbleDollars", metadata(entry));
        });
    }

    static boolean matches(BankLedger.Entry entry, EconomyOperationReceipt receipt) {
        return receipt != null && entry.player().equals(receipt.playerId()) && entry.key().equals(receipt.idempotencyKey())
                && receipt.amount() != null && entry.coins().compareTo(receipt.amount()) == 0
                && EconomyOperationFingerprint.of(entry.player(), "CREDIT", entry.coins(), "money",
                        "bank", entry.id().toString(), metadata(entry)).equals(receipt.fingerprint());
    }

    static boolean completed(BankLedger.Entry entry, EconomyOperationReceipt receipt) {
        return matches(entry, receipt) && receipt.status() == EconomyOperationStatus.COMPLETED
                && receipt.balanceBefore() != null && receipt.balanceAfter() != null
                && receipt.balanceAfter().subtract(receipt.balanceBefore()).compareTo(entry.coins()) == 0;
    }

    private static Map<String, String> metadata(BankLedger.Entry entry) {
        return Map.of("source", "bank", "reference", entry.id().toString(),
                "cobbledollars", Long.toString(entry.amount()));
    }
}
