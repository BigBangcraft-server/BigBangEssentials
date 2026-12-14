package com.pedrodalben.bigbangessentials.holograms.service;

import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.economy.commands.BaltopCommand;
import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.holograms.persistence.HologramFiles;
import com.pedrodalben.bigbangessentials.jobs.JobsManager;
import com.pedrodalben.bigbangessentials.npcs.api.NpcDefinition;
import com.pedrodalben.bigbangessentials.npcs.service.NpcManager;
import com.pedrodalben.bigbangessentials.util.Platform;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public final class LiveContent implements HologramPlaceholderResolver {
    private static final Set<String> dirty = ConcurrentHashMap.newKeySet();
    private static final Map<String,List<String>> published = new ConcurrentHashMap<>();
    private static final Map<String,Long> events = new ConcurrentHashMap<>();
    private final BigBangHologramsManager manager;
    private final Map<String,HologramRegistry.ManagedHologram> tracked = new HashMap<>();
    private final Map<String,Feed> feeds = new HashMap<>();
    private final HologramFiles files;
    private static final class Feed {
        long deadline;
        long earliestReload;
        List<String> rows = List.of();
        CompletableFuture<List<String>> pending;
    }

    public LiveContent(BigBangHologramsManager manager) {
        this.manager = manager;
        files = new HologramFiles(manager);
    }

    public static void invalidate(String key) { dirty.add(key); }

    /** External modules supply already ordered rows without touching the server thread. */
    public static void publish(String key, List<String> rows) {
        if (!key.matches("[a-z0-9_-]+|(?:score|jobs):[a-zA-Z0-9_.-]+")) throw new IllegalArgumentException("Ranking inválido");
        if (rows == null) published.remove(key);
        else published.put(key,List.copyOf(rows.stream().limit(20).toList()));
        invalidate(key);
    }

    public static void event(String key, java.time.Instant deadline) {
        if (deadline == null) events.remove(key);
        else events.put(key, deadline.getEpochSecond());
    }

    @Override public boolean supports(String key) { return key.equals("countdown") || key.startsWith("event:"); }
    @Override public boolean isPlayerScoped() { return false; }
    @Override public String resolve(String key,HologramDefinition def,ServerPlayer viewer) {
        Long end = key.startsWith("event:") ? events.get(key.substring(6)) : null;
        if (key.equals("countdown")) {
            try { end = Long.parseLong(def.metadata().get("countdown")); }
            catch (NumberFormatException ignored) { return "{countdown}"; }
        }
        if (end == null) return "Sem previsão";
        return remaining(end - java.time.Instant.now().getEpochSecond());
    }

    public static String remaining(long seconds) {
        return seconds <= 0 ? "Encerrado" : String.format(Locale.ROOT,"%02d:%02d:%02d",
            seconds/3600,seconds/60%60,seconds%60);
    }

    public static HologramLocation npcLocation(NpcDefinition npc) {
        var pos = npc.location();
        return new HologramLocation(ResourceKey.create(Registries.DIMENSION,pos.dimension()),
            pos.x(),pos.y()+npc.hologram().offsetY(),pos.z());
    }

    void register(HologramRegistry.ManagedHologram h) {
        var def = h.definition();
        if (def.metadata().keySet().stream().anyMatch(k -> k.startsWith("source."))) tracked.put(def.id(),h);
        else remove(def.id());
    }

    void remove(String id) { tracked.remove(id); }
    void clear() {
        feeds.clear();
        tracked.clear();
        dirty.clear();
        published.clear();
        events.clear();
    }

    void tick(long now, int maxLines, int maxChars, Consumer<HologramRegistry.ManagedHologram> refresh) {
        if (now % 20 != 0) return;
        if (tracked.isEmpty()) {
            feeds.clear();
            dirty.clear();
            return;
        }
        MinecraftServer server = Platform.getCurrentServer();
        if (server == null) return;
        Set<String> used = new HashSet<>();
        for (var h : List.copyOf(tracked.values())) {
            var def = h.definition();
            var meta = def.metadata();
            String npcId = meta.get("source.npc");
            if (npcId != null) {
                var npc = NpcManager.getInstance().find(npcId).orElse(null);
                var location = npc == null ? def.location() : npcLocation(npc);
                boolean absent = npc == null || !npc.enabled();
                if (absent != h.npcUnavailable || !location.equals(def.location())) {
                    manager.follow(h,location,absent);
                    continue;
                }
            }
            if (h.viewers.isEmpty() || def.flags().contains(HologramFlag.DISABLE_UPDATING)) continue;
            List<HologramLine> lines = new ArrayList<>();
            for (String source : List.of("source.file","source.ranking")) {
                String name = meta.get(source);
                if (name == null) continue;
                boolean text = source.equals("source.file");
                String key = text ? "file:"+name : name;
                boolean first = used.add(key);
                var feed = feeds.computeIfAbsent(key,k -> new Feed());
                if (first) updateFeed(server, key, feed, now, text);
                int rank = 0;
                for (String row : feed.rows) {
                    if (lines.size() >= maxLines - def.pages().get(0).lines().size()) break;
                    String value = text ? row : "#" + (++rank) + " " + row;
                    lines.add(HologramLine.text(value.substring(0,Math.min(maxChars,value.length()))));
                }
            }
            var values = lines.stream().map(HologramLine::text).toList();
            if (!values.equals(h.extraLines().stream().map(HologramLine::text).toList())) {
                h.extraLines = List.copyOf(lines);
                refresh.accept(h);
            }
        }
        feeds.keySet().retainAll(used);
        dirty.retainAll(used);
    }

    private void updateFeed(MinecraftServer server, String key, Feed feed, long now, boolean text) {
        if (dirty.remove(key)) feed.deadline = feed.earliestReload;
        if (feed.pending == null && now >= feed.deadline) {
            boolean heavy = key.equals("money") || key.equals("sales") || key.startsWith("jobs:");
            feed.earliestReload = now + (heavy ? 100 : 20);
            feed.deadline = now + (text ? 100 : heavy ? 1200 : 200);
            try {
                feed.pending = load(server,key).orTimeout(15,TimeUnit.SECONDS);
            } catch (RuntimeException e) {
                feed.rows = List.of("Fonte indisponível");
            }
        }
        if (feed.pending != null && feed.pending.isDone()) {
            try { feed.rows = feed.pending.join(); }
            catch (CompletionException | CancellationException e) { feed.rows = List.of("Fonte indisponível"); }
            feed.pending = null;
        }
    }

    private CompletableFuture<List<String>> load(MinecraftServer server,String key) {
        if (key.startsWith("file:")) return CompletableFuture.supplyAsync(() -> {
            try {
                Path file = files.path("text",key.substring(5),".txt");
                try (var input = Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)) {
                    byte[] content = input.readNBytes(65537);
                    if (content.length>65536) throw new java.io.IOException("Arquivo grande");
                    return new String(content,java.nio.charset.StandardCharsets.UTF_8).lines().limit(64).toList();
                }
            } catch (java.io.IOException e) { throw new CompletionException(e); }
        });
        var rowsPublished = published.get(key);
        if (rowsPublished != null) return CompletableFuture.completedFuture(rowsPublished);
        if (key.equals("money")) return BaltopCommand.hologramRanking(server);
        if (key.startsWith("jobs:")) return JobsManager.getInstance().getRepository().loadRanking(key.substring(5))
            .thenApplyAsync(rows -> rows.stream().map(row -> name(server,row.getUuid())+" · Nv. "+row.getLevel()).toList());
        if (key.equals("sales")) return DatabaseManager.getInstance().getExecutor().queryList("hologram.sales",
            "SELECT seller_uuid,SUM(seller_net_amount) AS total FROM bbe_pokemarket_purchase_operations " +
            "WHERE status='COMPLETED' GROUP BY seller_uuid ORDER BY total DESC,seller_uuid LIMIT 20",null,
            r -> Map.entry(UUID.fromString(r.getString(1)),r.getBigDecimal(2)))
            .thenApplyAsync(rows -> rows.stream().map(row -> name(server,row.getKey())+" · "+row.getValue().toPlainString()).toList());
        String objective = key.startsWith("score:") ? key.substring(6) : "bbe_"+key;
        return CompletableFuture.completedFuture(Scores.top(server,objective));
    }

    private static String name(MinecraftServer server, UUID id) {
        var cache = server.getProfileCache();
        return cache == null ? id.toString() : cache.get(id).map(p -> p.getName()).orElse(id.toString());
    }
}
