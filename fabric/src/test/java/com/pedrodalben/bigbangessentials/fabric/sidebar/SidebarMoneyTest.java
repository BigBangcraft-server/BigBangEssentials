package com.pedrodalben.bigbangessentials.fabric.sidebar;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SidebarMoneyTest {
    private static final UUID OWNER = new UUID(1, 2);

    @Test void localeZeroCentsDebtAndLargeValues() {
        assertEquals("$ 0,00", SidebarMoney.format(BigDecimal.ZERO));
        assertEquals("$ 12.450,00", SidebarMoney.format(new BigDecimal("12450")));
        assertEquals("$ -1,09", SidebarMoney.format(new BigDecimal("-1.09")));
        assertEquals("$ 92.233.720.368.547.758,07", SidebarMoney.format(BigDecimal.valueOf(Long.MAX_VALUE, 2)));
        assertEquals("—", SidebarMoney.format(null));
    }

    @Test void sendsOnlyChanges() {
        var values = new ArrayList<String>();
        var reads = new AtomicInteger();
        var wallet = new SidebarMoney(id -> {
            assertEquals(OWNER, id);
            return CompletableFuture.completedFuture(reads.incrementAndGet() < 3 ? BigDecimal.ZERO : BigDecimal.TEN);
        });
        for (int i = 0; i < 120; i++) wallet.tick(OWNER, i, values::add);
        assertEquals(3, reads.get());
        assertEquals(List.of("$ 0,00", "$ 10,00"), values);
    }

    @Test void oldSubscriptionCannotPublishAfterReconnect() {
        var old = new CompletableFuture<BigDecimal>();
        var values = new ArrayList<String>();
        var first = new SidebarMoney(id -> old);
        first.tick(OWNER,0,values::add);
        var second = new SidebarMoney(id -> CompletableFuture.completedFuture(BigDecimal.ONE));
        second.tick(OWNER,1,values::add);
        old.complete(BigDecimal.TEN);
        assertEquals(List.of("$ 1,00"),values);
    }

    @Test void noFlickerOnOneFailureAndNoFalseZeroOnOutage() {
        var values = new ArrayList<String>();
        var reads = new AtomicInteger();
        var wallet = new SidebarMoney(id -> switch (reads.incrementAndGet()) {
            case 2,3 -> CompletableFuture.failedFuture(new IllegalStateException());
            default -> CompletableFuture.completedFuture(BigDecimal.ONE);
        });
        wallet.tick(OWNER,0,values::add);
        wallet.tick(OWNER,40,values::add);
        assertEquals(List.of("$ 1,00"),values);
        wallet.tick(OWNER,140,values::add);
        wallet.tick(OWNER,240,values::add);
        assertEquals(List.of("$ 1,00", "—", "$ 1,00"),values);
    }

    @Test void noParallelQueriesWhilePendingAndTimeoutRecovers() {
        var calls = new AtomicInteger();
        var wallet = new SidebarMoney(id -> calls.incrementAndGet()==1
                ? new CompletableFuture<>() : CompletableFuture.completedFuture(BigDecimal.TEN));
        var values = new ArrayList<String>();
        for(int tick=0;tick<=200;tick++) wallet.tick(OWNER,tick,values::add);
        assertEquals(2,calls.get());
        assertEquals(List.of("—","$ 10,00"),values);
    }
}
