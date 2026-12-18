package com.pedrodalben.bigbangessentials.pokemarket.service;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class ListingCreationGateTest {
    @Test void serializesSameSellerButNotOtherSellers() {
        var seller = UUID.randomUUID();
        var first = new CompletableFuture<String>();
        var count = new AtomicInteger();
        var a = ListingCreationGate.submit(seller, Runnable::run, () -> first);
        var b = ListingCreationGate.submit(seller, Runnable::run, () -> { count.incrementAndGet(); return CompletableFuture.completedFuture("second"); });
        var c = ListingCreationGate.submit(UUID.randomUUID(), Runnable::run, () -> CompletableFuture.completedFuture("other"));
        assertEquals(0, count.get());
        assertEquals("other", c.join());
        first.complete("first");
        assertEquals("first", a.join());
        assertEquals("second", b.join());
        assertEquals(1, count.get());
    }

    @Test void failureDoesNotBlockNextAttempt() {
        var seller = UUID.randomUUID();
        var first = new CompletableFuture<String>();
        var a = ListingCreationGate.submit(seller, Runnable::run, () -> first);
        var b = ListingCreationGate.submit(seller, Runnable::run, () -> CompletableFuture.completedFuture("ok"));
        first.completeExceptionally(new IllegalStateException("failure"));
        assertTrue(a.isCompletedExceptionally());
        assertEquals("ok", b.join());
    }
}
