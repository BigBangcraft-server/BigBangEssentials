package com.pedrodalben.bigbangessentials.pokemarket.service;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/** Serialize sale and trade creation for the same seller in this server process. */
final class ListingCreationGate {
    private static final Map<UUID, CompletableFuture<Void>> TAILS = new HashMap<>();

    private ListingCreationGate() {}

    static <T> CompletableFuture<T> submit(UUID seller, Executor executor, Supplier<CompletableFuture<T>> task) {
        CompletableFuture<Void> previous;
        CompletableFuture<Void> tail = new CompletableFuture<>();
        CompletableFuture<T> result = new CompletableFuture<>();
        synchronized (TAILS) {
            previous = TAILS.put(seller, tail);
        }
        if (previous == null) previous = CompletableFuture.completedFuture(null);
        previous.whenComplete((ignored, priorError) -> {
            try {
                executor.execute(() -> {
                    try {
                        task.get().whenComplete((value, error) -> {
                            if (error == null) result.complete(value); else result.completeExceptionally(error);
                            release(seller, tail);
                        });
                    } catch (Throwable error) {
                        result.completeExceptionally(error);
                        release(seller, tail);
                    }
                });
            } catch (Throwable error) {
                result.completeExceptionally(error);
                release(seller, tail);
            }
        });
        return result;
    }

    private static void release(UUID seller, CompletableFuture<Void> tail) {
        tail.complete(null);
        synchronized (TAILS) { TAILS.remove(seller, tail); }
    }
}
