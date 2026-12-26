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
    private long safeAfter, refreshAt, validUntil;
    private Set<String> rights = Set.of();
    private String previous = "";

    private WingTrial(ServerPlayer player, WingServerEffects effects, WingBenefits policy) {
        this.player = player;
        this.effects = effects;
        this.policy = policy;
        // Full maximum cooldown on every new session, including after a restart.
        safeAfter = tick() + 1200;
        cursor = new Cursor(player.getUUID(), 0, 0);
    }

    public static void register() {
        String id = System.getProperty(KEY, "");
        if (id.isEmpty() || GemsApi.salesEnabled() || !FabricLoader.getInstance().isModLoaded("bigminecraftaddons")) return;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (server.isPvpAllowed() || GemsApi.salesEnabled()) return;
            try (var stream = WingTrial.class.getResourceAsStream("/wing-lab.properties")) {
                var properties = new Properties();
                properties.load(stream);
                properties.setProperty("simulation", "true");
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
        if (live.remove(player) != null) WingServerEffects.clear(player);
    }

    private long tick() { return player.server.getTickCount(); }

    private void interrupt() {
        safeAfter = Math.max(safeAfter, tick() + 600);
        WingServerEffects.clear(player);
    }

    private void refresh() {
        refreshAt = tick() + 200;
        long expiry = refreshAt;
        GemsApi.wingsAsync(player.getUUID()).orTimeout(3, TimeUnit.SECONDS)
                .whenComplete((result, failure) -> player.server.execute(() -> {
                    if (live.get(player) != this || expiry != refreshAt || tick() >= expiry) return;
                    rights = failure == null && result != null ? Set.copyOf(result) : Set.of();
                    validUntil = expiry;
                    if (!rights.contains(previous)) WingServerEffects.clear(player);
                }));
    }

    private Session session() {
        try {
            if (player.server.isPvpAllowed() || player.server.getPlayerCount() != 1 || GemsApi.salesEnabled()
                    || CombatTracker.isInCombat(player) || !player.getActiveEffects().isEmpty()
                    || player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) > 8
                    || !Regions.openForWingLab(player)) return null;
            String wing = effects.selected(player);
            if (wing.isEmpty() || !wing.equals(previous) || tick() < safeAfter
                    || tick() >= validUntil || !rights.contains(wing)) return null;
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

    void update() {
        try {
            String wing = effects.selected(player);
            if (!wing.equals(previous)) {
                previous = wing;
                rights = Set.of();
                validUntil = 0;
                refreshAt = 0;
                interrupt();
            }
            if (wing.isEmpty() || CombatTracker.isInCombat(player)) { interrupt(); return; }
            if (tick() >= refreshAt) refresh();
            Session session = session();
            if (session == null) { WingServerEffects.clear(player); return; }
            cursor = effects.attributes(player, policy, session, cursor, tick()/20, cursor.sequence()+1);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            interrupt();
        }
    }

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
