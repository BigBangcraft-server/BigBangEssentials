package com.pedrodalben.bigbangessentials.fabric.sidebar;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/** One instance per HUD subscription. Only the server tick touches state or sends packets. */
final class SidebarMoney {
    static final String UNKNOWN = "—";
    private final Function<UUID, CompletableFuture<BigDecimal>> reader;
    private CompletableFuture<BigDecimal> pending;
    private String previous;
    private int next;
    private int failures;

    SidebarMoney() {
        this(owner -> {
            var manager = com.pedrodalben.bigbangessentials.economy.managers.EconomyManager.getInstance();
            return manager != null && manager.isEnabled() ? manager.getBalanceAsync(owner)
                    : CompletableFuture.completedFuture(null);
        });
    }

    SidebarMoney(Function<UUID, CompletableFuture<BigDecimal>> reader) { this.reader = reader; }

    void tick(UUID owner, int tick, Consumer<String> publish) {
        if (pending == null) {
            if (tick - next < 0) return;
            next = tick + 40;
            try {
                pending = reader.apply(owner);
            } catch (RuntimeException unavailable) {
                pending = CompletableFuture.completedFuture(null);
            }
        }
        if (!pending.isDone() && tick - next < 60) return;
        String value;
        try {
            value = format(pending.getNow(null));
        } catch (RuntimeException unavailable) {
            value = UNKNOWN;
        }
        pending = null;
        // One transient read failure must not blink the last successful balance.
        if (UNKNOWN.equals(value)) {
            next = tick + 100;
            if (++failures == 1 && previous != null) return;
        } else {
            failures = 0;
        }
        if (!value.equals(previous)) {
            previous = value;
            publish.accept(value);
        }
    }

    static String format(BigDecimal amount) {
        if (amount == null || amount.abs().compareTo(BigDecimal.TEN.pow(20)) >= 0) return UNKNOWN;
        var fmt = NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR"));
        fmt.setMinimumFractionDigits(2);
        fmt.setMaximumFractionDigits(2);
        fmt.setRoundingMode(RoundingMode.HALF_UP);
        return "$ " + fmt.format(amount);
    }
}
