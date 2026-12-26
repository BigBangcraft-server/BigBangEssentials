package com.pedrodalben.bigbangessentials.economy.gems.wings;

import com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi;
import com.pedrodalben.bigbangessentials.fabric.regions.Regions;
import com.pedrodalben.bigbangessentials.teleportation.CombatTracker;
import java.util.*;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import static com.pedrodalben.bigbangessentials.economy.gems.wings.WingBenefits.*;

/** Server-thread trial. No storefront or entitlement writes. */
public final class WingTrial {
    private static final String KEY = "bigbangessentials.wings.trialPlayer";
    private static final Map<ServerPlayer,WingTrial> live = new IdentityHashMap<>();
    private final ServerPlayer player;
    private final WingServerEffects effects;
    private final WingBenefits policy;
    private Cursor cursor;
    private static final long PROOF_TICKS = 4;
    private static final long PROOF_NANOS = TimeUnit.MILLISECONDS.toNanos(200);
    private long safeAfter, refreshAt, validUntil, proofStart, request;
    private boolean pending;
    private Set<String> rights = Set.of();
    private String previous = "";
    private final WingActions actions = new WingActions();
    private static boolean cobble;
    private long readyTick = -2;
    private long revision;
    long revision() { return revision; }
    static WingTrial current(ServerPlayer p) {
        return p.server.isSameThread() ? live.get(p) : null;
    }
    boolean readyLastTick(String id) { return previous.equals(id) && tick() - readyTick <= 1; }
    static boolean eligible(ServerPlayer p, String id) {
        var t = current(p);
        if (t == null || !id.equals(t.previous)) return false;
        return t.session() != null;
    }

    static Optional<Decision> take(ServerPlayer p, Effect effect) {
        var t = current(p);
        if (t == null) return Optional.empty();
        var s = t.session();
        if (s == null) return Optional.empty();
        var d = t.effects.evaluate(p,t.policy,s,effect,t.cursor,t.tick()/20,t.cursor.sequence()+1);
        d.ifPresent(result -> t.cursor = result.next());
        return d;
    }

    static double scalar(ServerPlayer p, Effect effect, double value) {
        if (!Double.isFinite(value) || value <= 0) return value;
        return take(p,effect).map(d -> d.adjusted(value)).orElse(value);
    }

    static boolean roll(ServerPlayer p, Effect effect) {
        return take(p,effect).map(d -> d.grantOne(p.getRandom().nextDouble())).orElse(false);
    }

    private WingTrial(ServerPlayer player, WingServerEffects effects, WingBenefits policy) {
        this.player = player;
        this.effects = effects;
        this.policy = policy;
        // Full maximum cooldown on every new session, including after a restart.
        safeAfter = tick() + 1200;
        cursor = new Cursor(player.getUUID(), 0, 0);
    }

    // Leaderboards reads this same exclusion set at startup. Missing evidence disables the trial.
    static boolean excluded(java.nio.file.Path file, String id) {
        try (var in = java.nio.file.Files.newBufferedReader(file)) {
            var excluded = com.google.gson.JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("excluded");
            for (var entry : excluded) if (id.equals(entry.getAsString())) return true;
        } catch (java.io.IOException | RuntimeException unavailable) {
            return false;
        }
        return false;
    }

    public static void register() {
        String id = System.getProperty(KEY, "");
        if (id.isEmpty() || GemsApi.salesEnabled() || !FabricLoader.getInstance().isModLoaded("bigminecraftaddons")) return;
        var loader = FabricLoader.getInstance();
        if (loader.isModLoaded("bigbangleaderboards")
                && !excluded(loader.getConfigDir().resolve("bigbangleaderboards.json"),id)) return;
        WingActions.register();
        if (FabricLoader.getInstance().getModContainer("cobblemon")
                .filter(mod -> mod.getMetadata().getVersion().getFriendlyString().startsWith("1.8.4+")).isPresent()) {
            WingCobble.register();
            cobble = true;
        }
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (server.isPvpAllowed() || GemsApi.salesEnabled()) return;
            try (var stream = WingTrial.class.getResourceAsStream("/wing-lab.properties")) {
                var properties = new Properties();
                properties.load(stream);
                properties.setProperty("simulation", "true");
                properties.setProperty("naturalBands",System.getProperty("bigbangessentials.wings.naturalBands",""));
                var policy = new WingBenefits(properties);
                var effects = new WingServerEffects();
                trials = p -> {
                    if (p.getUUID().toString().equals(id)) join(p, effects, policy);
                };
            } catch (Exception | LinkageError failure) {
                org.slf4j.LoggerFactory.getLogger("WingTrial").warn("Asas em teste indisponíveis", failure);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> trials.accept(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> remove(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> {
            remove(old);
            trials.accept(player);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            trials = p -> {};
            List.copyOf(live.keySet()).forEach(WingTrial::remove);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> {
            var hurt = live.get(victim); if (hurt != null) hurt.interrupt();
            var attacker = live.get(source.getEntity()); if (attacker != null) attacker.interrupt();
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
            if (victim instanceof ServerPlayer player) remove(player);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> live.values().forEach(WingTrial::update));
    }

    private static java.util.function.Consumer<ServerPlayer> trials = p -> {};
    static WingTrial join(ServerPlayer player, WingServerEffects effects, WingBenefits policy) {
        remove(player);
        var trial = new WingTrial(player, effects, policy);
        live.put(player, trial);
        return trial;
    }

    static void remove(ServerPlayer player) {
        if (live.remove(player) != null) {
            clear(player);
            if (cobble) WingCobble.remove(player);
        }
    }

    private static void clear(ServerPlayer p) {
        WingServerEffects.clear(p);
        WingActions.clear(p);
    }

    private long tick() { return player.server.getTickCount(); }

    private void interrupt() {
        actions.reset();
        safeAfter = Math.max(safeAfter, tick() + 600);
        clear(player);
    }

    // Age from dispatch, never from the callback. Only one trial UUID can poll.
    private boolean fresh(long deadline, long start) {
        return tick() < deadline && System.nanoTime() - start < PROOF_NANOS;
    }

    private void forgetProof() {
        if (rights.contains(previous)) {
            revision++;
            readyTick = -2;
            actions.reset();
            clear(player);
            if (cobble) WingCobble.remove(player);
        }
        rights = Set.of();
        validUntil = 0;
    }

    private void refresh() {
        if (pending) return;
        long token = ++request;
        long sent = tick(), start = System.nanoTime();
        long deadline = sent + PROOF_TICKS;
        pending = true;
        try {
            GemsApi.wingsAsync(player.getUUID()).orTimeout(200, TimeUnit.MILLISECONDS)
                    .whenComplete((result, failure) -> player.server.execute(() -> {
                        if (live.get(player) != this || request != token) return;
                        pending = false;
                        if (failure != null || result == null || !fresh(deadline,start)
                                || !result.contains(previous)) {
                            forgetProof();
                            refreshAt = tick() + 20;
                            return;
                        }
                        rights = Set.copyOf(result);
                        validUntil = deadline;
                        proofStart = start;
                        refreshAt = sent + 2;
                    }));
        } catch (RuntimeException failure) {
            pending = false;
            forgetProof();
            refreshAt = tick() + 20;
        }
    }

    private Session session() { return session(false); }

    private Session session(boolean isolatedEncounter) {
        try {
            if (player.server.isPvpAllowed() || (!isolatedEncounter && player.server.getPlayerCount() != 1) || GemsApi.salesEnabled()
                    || CombatTracker.isInCombat(player) || !player.getActiveEffects().isEmpty()
                    || player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) > 8
                    || !Regions.openForWingLab(player)) return null;
            String wing = effects.selected(player);
            if (wing.isEmpty() || !wing.equals(previous) || tick() < safeAfter
                    || !fresh(validUntil,proofStart) || !rights.contains(wing)) return null;
            // benefitCandidateV1 rechecks live identity, survival, channel, BattleRegistry,
            // ActivityGates and FlightZones. Remaining conditions are enforced above.
            return new Session(player.getUUID(),tick(),wing,rights,Set.of(Check.ACTIVE,Check.SURVIVAL,
                    Check.COMPATIBLE,Check.SAFE_REGION,Check.OUTSIDE_PVP,Check.OUTSIDE_ARENA,
                    Check.OUTSIDE_GYM,Check.OUTSIDE_RAID,Check.OUTSIDE_TOURNAMENT,Check.OUTSIDE_DUNGEON,
                    Check.OUTSIDE_SAFARI,Check.OUTSIDE_INSTANCE,Check.OUTSIDE_BATTLE,Check.NO_OTHER_BUFF,
                    Check.OUT_OF_COMBAT),30);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    static WingTrial natural(ServerPlayer player) {
        if (!player.server.isSameThread()) return null;
        WingTrial t = live.get(player);
        return t != null && ("wing_02".equals(t.previous) || "wing_04".equals(t.previous)) ? t : null;
    }

    static boolean validEncounter(ServerPlayer player, net.minecraft.world.entity.Entity entity) {
        var trial = natural(player);
        return trial != null && NaturalIsolation.matches(entity, player, trial.previous)
                && trial.session(true) != null;
    }

    boolean bands() { return policy.naturalBands; }
    boolean jadeReady() { return previous.equals("wing_02") && tick()/20 >= cursor.nextSecond(); }

    double local(Effect effect, UUID source, double distance, double base) {
        if (natural(player) != this || !NaturalIsolation.alone(player)) return base;
        Session s = session(true);
        if (s == null) return base;
        long sequence = cursor.sequence() + 1;
        // PlayerSpawner.tick scope, matching cause, native post-cap selector and 3x3 claim check.
        Attempt attempt = new Attempt(source, s.revision(), sequence, true, true, true, true,
                true, true, 1, distance, base);
        var decision = policy.simulate(s, effect, cursor, tick()/20, sequence, attempt);
        if (decision.isEmpty()) return base;
        cursor = decision.get().next();
        double adjusted = decision.get().probability().orElseThrow();
        if (bands()) org.slf4j.LoggerFactory.getLogger("WingTrial").info(
                "natural {} d2={} base={} adjusted={} sequence={}",effect,distance,base,adjusted,sequence);
        return adjusted;
    }

    void update() {
        try {
            String wing = effects.selected(player);
            if (cobble && !wing.isEmpty() && !wing.equals("wing_15")) WingCobble.cancelVictory(player);
            // Vitrine.2 vetoes wet players until vanilla enters its swimming pose.
            // Preserve only the elapsed warm-up for a short water entry. No grant
            // while vetoed. A changed wing, teleport or sustained veto still resets.
            if (wing.isEmpty() && previous.equals("wing_07") && readyTick >= 0
                    && tick() - readyTick <= 40 && player.isInWater() && !player.isSwimming()
                    && !CombatTracker.isInCombat(player)) {
                ++request;
                pending = false;
                rights = Set.of();
                validUntil = refreshAt = 0;
                clear(player);
                actions.reset();
                return;
            }
            if (!wing.equals(previous)) {
                revision++;
                request++;
                pending = false;
                previous = wing;
                rights = Set.of();
                validUntil = 0;
                refreshAt = 0;
                interrupt();
            }
            if (wing.isEmpty() || CombatTracker.isInCombat(player)) { interrupt(); return; }
            if (!rights.isEmpty() && !fresh(validUntil,proofStart)) forgetProof();
            if (tick() >= refreshAt) refresh();
            Session session = session();
            if (session == null) { clear(player); actions.reset(); return; }
            readyTick = tick();
            actions.tick(player,wing);
            if (cobble) WingCobble.ready(player,wing);
            cursor = effects.attributes(player, policy, session, cursor, tick()/20, cursor.sequence()+1);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            interrupt();
        }
    }

    public static boolean trackBall(ServerPlayer p, net.minecraft.world.item.Item item) {
        return cobble && current(p) != null && WingCobble.start(p,item);
    }
    public static void finishBall(ServerPlayer p, boolean consumed) { WingCobble.finish(p,consumed); }

    public static float heal(ServerPlayer player, float base) {
        if (!player.server.isSameThread()) return base;
        WingTrial t = live.get(player);
        if (t == null) return base;
        var amount = t.effects.naturalHeal(player,t.policy,t.session(),t.cursor,t.tick()/20,t.cursor.sequence()+1,base);
        t.cursor = amount.next();
        return amount.value();
    }

    public static float sprint(ServerPlayer player, float base) {
        if (!player.server.isSameThread() || !player.isSprinting() || !player.onGround() || !(base > 0)
                || !Float.isFinite(base)) return base;
        WingTrial t = live.get(player);
        if (t == null) return base;
        Session s = t.session();
        if (s == null) return base;
        var result = t.effects.evaluate(player,t.policy,s,Effect.HUNGER_SAVING,t.cursor,t.tick()/20,t.cursor.sequence()+1);
        if (result.isEmpty()) return base;
        t.cursor = result.get().next();
        return (float)result.get().adjusted(base);
    }
}
