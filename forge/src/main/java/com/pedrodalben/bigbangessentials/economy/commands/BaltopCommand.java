package com.pedrodalben.bigbangessentials.economy.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.pedrodalben.bigbangessentials.economy.managers.EconomyManager;
import com.pedrodalben.bigbangessentials.util.MessageUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * /baltop [page] — Balance leaderboard, ported from EssentialsX BalanceTopImpl.
 *
 * Improvements over old implementation:
 *  - Async cache (recalculated in background, never blocks the server thread)
 *  - Cache age displayed so admins know how fresh the data is
 *  - Pagination support: /baltop [page]
 *  - Total economy wealth shown at footer
 *  - Exempt players (bigbangessentials.economy.baltop.exempt) excluded from ranking
 *  - Player names resolved from profile cache, not raw UUIDs
 *  - Configurable page size (default 10, matches Essentials)
 */
public class BaltopCommand {

    private static final int PAGE_SIZE = 10;

    // ── Cache (BalanceTopImpl port) ──────────────────────────────────────────
    private static volatile List<BaltopEntry> cachedTop = Collections.emptyList();
    private static volatile BigDecimal cachedTotal = BigDecimal.ZERO;
    private static volatile long cacheAge = 0L;
    private static final AtomicBoolean cacheBuilding = new AtomicBoolean(false);

    /** Immutable leaderboard entry. */
    private record BaltopEntry(UUID uuid, String name, BigDecimal balance) {}

    // ── Registration ─────────────────────────────────────────────────────────
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("baltop")
            .requires(src -> {
                var player = src.getPlayer();
                return player == null
                    || com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI
                        .hasPermission(player.getUUID(), "bigbangessentials.economy.baltop");
            })
            .executes(ctx -> execute(ctx.getSource(), 1))
            .then(Commands.argument("page", IntegerArgumentType.integer(1))
                .executes(ctx -> execute(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "page")))
            )
        );
        dispatcher.register(Commands.literal("balancetop")
            .requires(src -> {
                var player = src.getPlayer();
                return player == null
                    || com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI
                        .hasPermission(player.getUUID(), "bigbangessentials.economy.baltop");
            })
            .executes(ctx -> execute(ctx.getSource(), 1))
            .then(Commands.argument("page", IntegerArgumentType.integer(1))
                .executes(ctx -> execute(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "page")))
            )
        );
    }

    // ── Command handler ───────────────────────────────────────────────────────
    private static int execute(CommandSourceStack source, int page) {
        if (!EconomyManager.getInstance().isEnabled()) {
            source.sendFailure(MessageUtil.error("commands.bigbangessentials.eco.disabled"));
            return 0;
        }

        // If cache is stale (>60 s) or empty, rebuild asynchronously
        if (System.currentTimeMillis() - cacheAge > 60_000L || cachedTop.isEmpty()) {
            refreshCacheAsync(source.getServer());
        }

        List<BaltopEntry> top = cachedTop;

        if (top.isEmpty()) {
            source.sendSuccess(() -> MessageUtil.info("commands.bigbangessentials.baltop.empty"), false);
            return 1;
        }

        int totalPages = (int) Math.ceil((double) top.size() / PAGE_SIZE);
        int clampedPage = Math.max(1, Math.min(page, totalPages));
        int start = (clampedPage - 1) * PAGE_SIZE;
        int end   = Math.min(start + PAGE_SIZE, top.size());

        String currency = EconomyManager.getInstance().getCurrencySymbol();
        long ageSeconds = (System.currentTimeMillis() - cacheAge) / 1000L;

        source.sendSuccess(() -> MessageUtil.success(
            "commands.bigbangessentials.baltop.header", clampedPage, totalPages, ageSeconds), false);

        for (int i = start; i < end; i++) {
            BaltopEntry entry = top.get(i);
            final int rank = i + 1;
            source.sendSuccess(() -> MessageUtil.info(
                "commands.bigbangessentials.baltop.entry", rank, entry.name(), entry.balance(), currency), false);
        }

        final BigDecimal total = cachedTotal;
        source.sendSuccess(() -> MessageUtil.info(
            "commands.bigbangessentials.baltop.total", total, currency), false);

        if (cacheBuilding.get()) {
            source.sendSuccess(() -> MessageUtil.info("commands.bigbangessentials.baltop.refreshing"), false);
        }

        return 1;
    }

    // ── Async cache rebuild (BalanceTopImpl.calculateBalanceTopMapAsync port) ─
    private static CompletableFuture<Void> refreshTask = CompletableFuture.completedFuture(null);

    public static synchronized CompletableFuture<Void> refreshCacheAsync(MinecraftServer server) {
        if (!cacheBuilding.compareAndSet(false, true)) {
            return refreshTask;
        }
        return refreshTask = CompletableFuture.runAsync(() -> {
            try {
                Map<UUID, BigDecimal> all = EconomyManager.getInstance().getAllBalances();
                List<BaltopEntry> entries = new ArrayList<>(all.size());
                BigDecimal total = BigDecimal.ZERO;

                for (Map.Entry<UUID, BigDecimal> e : all.entrySet()) {
                    // Skip exempt players
                    if (com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI
                            .hasPermission(e.getKey(), "bigbangessentials.economy.baltop.exempt")) {
                        continue;
                    }
                    // Resolve display name
                    String displayName = e.getKey().toString(); // fallback
                    try {
                        var profile = server.getProfileCache().get(e.getKey());
                        if (profile.isPresent() && profile.get().getName() != null) {
                            displayName = profile.get().getName();
                        }
                    } catch (Exception ignored) {}

                    entries.add(new BaltopEntry(e.getKey(), displayName, e.getValue()));
                    total = total.add(e.getValue());
                }

                // Sort descending (Essentials: entries.sort by balance desc)
                entries.sort((a, b) -> b.balance().compareTo(a.balance()));

                cachedTop   = Collections.unmodifiableList(entries);
                cachedTotal = total;
                cacheAge    = System.currentTimeMillis();
            } finally {
                cacheBuilding.set(false);
            }
        });
    }

    public static CompletableFuture<List<String>> hologramRanking(MinecraftServer server) {
        return refreshCacheAsync(server).thenApply(ignored -> cachedTop.stream().limit(20)
            .map(entry -> entry.name() + " · " + entry.balance().toPlainString()).toList());
    }

    public static void invalidateCache() {
        com.pedrodalben.bigbangessentials.holograms.service.LiveContent.invalidate("money");
        cacheAge = 0L;
    }
}
