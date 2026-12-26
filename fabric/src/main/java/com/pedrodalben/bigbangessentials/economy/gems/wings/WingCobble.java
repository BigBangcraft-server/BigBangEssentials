package com.pedrodalben.bigbangessentials.economy.gems.wings;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.*;
import com.cobblemon.mod.common.api.events.pokeball.PokemonCatchRateEvent;
import com.cobblemon.mod.common.api.events.pokemon.ExperienceGainedEvent;
import com.cobblemon.mod.common.api.pokeball.PokeBalls;
import com.cobblemon.mod.common.api.pokemon.experience.*;
import com.cobblemon.mod.common.api.spawning.SpawnCause;
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawner;
import com.cobblemon.mod.common.entity.pokeball.EmptyPokeBallEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import static com.pedrodalben.bigbangessentials.economy.gems.wings.WingBenefits.Effect.*;

/** Linked only on the supported Cobblemon runtime. No changes to species or shared rates. */
final class WingCobble {
    private record Throw(WingTrial session, long revision, ServerPlayer owner) {
        boolean valid() { return WingTrial.current(owner) == session && session.revision() == revision; }
    }
    private static final Map<EmptyPokeBallEntity,Throw> consumed = new WeakHashMap<>();
    private static final Map<ServerPlayer,Victory> battles = new IdentityHashMap<>();
    private static ServerPlayer throwing;
    private static EmptyPokeBallEntity spawned;

    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (throwing != null && entity instanceof EmptyPokeBallEntity ball && ball.getOwner() == throwing
                    && ball.getPokeBall() == PokeBalls.getPokeBall()) spawned = ball;
        });
        CobblemonEvents.POKEMON_CATCH_RATE.subscribe((Consumer<PokemonCatchRateEvent>)WingCobble::capture);
        CobblemonEvents.BATTLE_STARTED_PRE.subscribe((Consumer<BattleStartedEvent.Pre>)WingCobble::begin);
        CobblemonEvents.EXPERIENCE_GAINED_EVENT_POST.subscribe((Consumer<ExperienceGainedEvent.Post>)WingCobble::xp);
        CobblemonEvents.BATTLE_VICTORY.subscribe((Consumer<BattleVictoryEvent>)WingCobble::victory);
    }

    static boolean start(ServerPlayer p, Item item) {
        if (throwing != null || item != PokeBalls.getPokeBall().item() || p.hasInfiniteMaterials()
                || !(WingTrial.eligible(p,"wing_12") || WingTrial.eligible(p,"wing_13"))) return false;
        throwing = p;
        spawned = null;
        return true;
    }

    static void finish(ServerPlayer p, boolean used) {
        var ball = spawned;
        throwing = null;
        spawned = null;
        var t = WingTrial.current(p);
        if (used && ball != null && t != null && !ball.isRemoved()) consumed.put(ball,new Throw(t,t.revision(),p));
    }

    private static void capture(PokemonCatchRateEvent event) {
        if (!(event.getThrower() instanceof ServerPlayer p) || !p.server.isSameThread()) return;
        var ball = event.getPokeBallEntity();
        var proof = consumed.remove(ball);
        if (proof == null || proof.owner != p || !proof.valid() || ball.getOwner() != p) return;
        var target = event.getPokemonEntity();
        var cause = target.getSpawnCause();
        if (target.level() != p.level() || p.distanceToSqr(target) > 256 || target.getBattleId() != null
                || !target.getPokemon().isWild() || cause == null || cause.getClass() != SpawnCause.class
                || !(cause.getSpawner() instanceof PlayerSpawner spawner) || !p.getUUID().equals(spawner.getUuid())) return;
        if (WingTrial.eligible(p,"wing_13")) {
            float base = event.getCatchRate();
            if (base > 0 && base < 255) event.setCatchRate((float)Math.min(255,WingTrial.scalar(p,CATCH_RATE,base)));
        } else if (WingTrial.eligible(p,"wing_12")) {
            ball.getCaptureFuture().thenAccept(success -> p.server.execute(() -> {
                if (!success && proof.valid() && ball.getCaptureState() == EmptyPokeBallEntity.CaptureState.BROKEN_FREE
                        && WingTrial.roll(p,BALL_SAVING)) p.getInventory().add(PokeBalls.getPokeBall().stack(1));
            }));
        }
    }

    private static final class Victory {
        final UUID id;
        final int started;
        final Map<Pokemon,Integer> amounts = new IdentityHashMap<>();
        int won = -1;
        Victory(UUID id, int started) { this.id = id; this.started = started; }
    }

    private static void begin(BattleStartedEvent.Pre event) {
        var battle = event.getBattle();
        if (!battle.isPvW() || battle.getPlayers().size() != 1) return;
        var p = battle.getPlayers().getFirst();
        var trial = WingTrial.current(p);
        if (trial != null && trial.readyLastTick("wing_15"))
            battles.put(p,new Victory(battle.getBattleId(),p.server.getTickCount()));
    }

    private static void xp(ExperienceGainedEvent.Post event) {
        if (!(event.getSource() instanceof BattleExperienceSource source) || event.getExperience() <= 0
                || !source.getBattle().isPvW() || source.getFacedPokemon().isEmpty()) return;
        Pokemon pokemon = event.getPokemon();
        var p = pokemon.getOwnerPlayer();
        if (p == null || !p.server.isSameThread()) return;
        var record = battles.get(p);
        if (record == null || !record.id.equals(source.getBattle().getBattleId())) return;
        boolean participated = source.getBattle().getPlayers().size() == 1
                && source.getBattle().getPlayers().getFirst() == p;
        if (participated) record.amounts.putIfAbsent(pokemon,event.getExperience());
    }

    private static void victory(BattleVictoryEvent event) {
        var battle = event.getBattle();
        if (!battle.isPvW() || event.getWasWildCapture() || battle.getPlayers().size() != 1) return;
        var p = battle.getPlayers().getFirst();
        if (!p.server.isSameThread()) return;
        var record = battles.get(p);
        if (record == null || !record.id.equals(battle.getBattleId())) return;
        for (var actor : event.getWinners()) for (var id : actor.getPlayerUUIDs())
            if (p.getUUID().equals(id)) record.won = p.server.getTickCount();
    }

    static void ready(ServerPlayer p, String wing) {
        var record = battles.get(p);
        if (record == null) return;
        int tick = p.server.getTickCount();
        if (!wing.equals("wing_15") || tick - record.started > 36000 || (record.won >= 0 && tick - record.won > 1800)) {
            battles.remove(p);
            return;
        }
        if (record.won < 0 || tick <= record.won || record.amounts.isEmpty()) return;
        battles.remove(p);
        WingTrial.take(p,WILD_XP).ifPresent(d -> record.amounts.forEach((pokemon,amount) -> {
            int extra = (int)Math.floor(amount * (double)d.rule().value() / 100);
            if (extra > 0 && pokemon.getOwnerPlayer() == p)
                pokemon.addExperienceWithPlayer(p,new SidemodExperienceSource("bigbangessentials"),extra);
        }));
    }

    static void cancelVictory(ServerPlayer p) {
        battles.remove(p);
    }

    static void remove(ServerPlayer p) {
        battles.remove(p);
        consumed.values().removeIf(proof -> proof.owner == p);
    }
}
