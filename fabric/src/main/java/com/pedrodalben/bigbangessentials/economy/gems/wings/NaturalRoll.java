package com.pedrodalben.bigbangessentials.economy.gems.wings;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.spawning.SpawnCause;
import com.cobblemon.mod.common.api.spawning.detail.*;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.cobblemon.mod.common.api.spawning.selection.FlatSpawnablePositionWeightedSelector.SelectingSpawnInformation;
import com.cobblemon.mod.common.api.spawning.spawner.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;

import static com.pedrodalben.bigbangessentials.economy.gems.wings.WingBenefits.Effect.*;

/** One synchronous runForArea from PlayerSpawner.tick. No association by nearest player. */
public final class NaturalRoll {
    private static final ThreadLocal<NaturalRoll> ACTIVE = new ThreadLocal<>();
    private final SpawnCause cause;
    private final ServerPlayer player;
    private final WingTrial trial;
    private final long revision;
    private SpawnablePosition chosen;
    private PokemonSpawnAction jade;

    private NaturalRoll(SpawnCause cause, ServerPlayer player, WingTrial trial) {
        this.cause = cause;
        this.player = player;
        this.trial = trial;
        this.revision = trial.revision();
    }

    public static <T> T area(Spawner spawner, SpawningZoneInput zone, Supplier<T> run) {
        var previous = ACTIVE.get();
        ACTIVE.remove();
        try {
            var cause = zone.getCause();
            if (previous == null && spawner.getClass() == PlayerSpawner.class
                    && cause.getClass() == SpawnCause.class && cause.getSpawner() == spawner
                    && cause.getEntity() instanceof ServerPlayer p && p.level() == zone.getWorld()
                    && p.getUUID().equals(((PlayerSpawner)spawner).getUuid())
                    && p.getUUID().equals(cause.getEntityUUID()) && !cause.isExpired()) {
                var trial = WingTrial.natural(p);
                if (trial != null) ACTIVE.set(new NaturalRoll(cause,p,trial));
            }
            return run.get();
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    private double distance(SpawnablePosition pos) {
        if (trial.revision() != revision || pos.getCause() != cause || pos.getWorld() != player.level()
                || cause.getEntity() != player
                || !clean(pos.getInfluences()) || !clean(cause.getSpawner().getInfluences())) return Double.NaN;
        var block = pos.getPosition();
        if (trial.bands() && !com.pedrodalben.bigbangessentials.fabric.regions.Regions
                .openWingTarget(player,block.above())) return Double.NaN;
        return player.distanceToSqr(block.getX()+0.5, block.getY()+1.0, block.getZ()+0.5);
    }

    private boolean clean(List<?> influences) {
        for (Object influence : influences)
            if (influence != cause && !WingIncense.idle(influence,player.getUUID()) && !influence.getClass().getName().equals(
                    "com.cobblemon.mod.common.api.spawning.influence.PlayerLevelRangeInfluence")) return false;
        return true;
    }

    public static SelectingSpawnInformation weights(SelectingSpawnInformation info,
            Map<SpawnDetail,SelectingSpawnInformation> details) {
        var roll = ACTIVE.get();
        if (roll == null || !roll.trial.jadeReady() || roll.jade != null || roll.chosen != null) return info;
        if (details.entrySet().stream().noneMatch(e -> e.getValue() == info
                && e.getKey().getClass() == PokemonSpawnDetail.class)) return info;
        var original = info.getSpawnablePositionWeights();
        var adjusted = LocalWeights.adjust(original, roll::distance,
                (d,p) -> roll.trial.local(LOCAL_SPAWN, roll.cause.getEntityUUID(), d, p), roll.trial.jadeRange());
        if (original == adjusted) return info;
        var copy = new SelectingSpawnInformation();
        copy.getSpawnablePositionWeights().putAll(adjusted);
        return copy;
    }

    public static void chosen(SpawnablePosition position) {
        var roll = ACTIVE.get();
        if (roll == null) return;
        double d = roll.distance(position);
        int range = roll.trial.jadeRange();
        if (roll.trial.bands() ? d>=256 && d<=range*range : d<=100) roll.chosen = position;
    }

    public static void bind(SpawnAction<?> action) {
        var roll = ACTIVE.get();
        if (roll == null || roll.chosen == null) return;
        if (action instanceof PokemonSpawnAction pokemon && pokemon.getSpawnablePosition() == roll.chosen)
            roll.jade = pokemon;
        roll.chosen = null;
    }

    private static final ThreadLocal<Creation> CURRENT = new ThreadLocal<>();
    private static final class Creation {
        PokemonProperties properties;
        SpawnablePosition position;
        boolean adjusted;
    }

    public static PokemonEntity create(PokemonSpawnAction action, Supplier<PokemonEntity> run) {
        var roll = ACTIVE.get();
        if (roll == null) return run.get();
        var old = CURRENT.get();
        var creation = new Creation();
        creation.position = action.getSpawnablePosition();
        CURRENT.set(creation);
        try {
            var entity = run.get();
            if (roll.jade == action || (creation.adjusted && entity.getPokemon().getShiny()))
                NaturalIsolation.mark(entity, roll.player.getUUID(), roll.jade == action ? "wing_02" : "wing_04");
            return entity;
        } finally {
            if (old == null) CURRENT.remove();
            else CURRENT.set(old);
        }
    }

    public static void copied(PokemonProperties props) {
        var creation = CURRENT.get();
        if (creation != null) creation.properties = props;
    }

    public static float shiny(PokemonProperties props, ServerPlayer player, float denominator) {
        var roll = ACTIVE.get();
        var c = CURRENT.get();
        if (roll == null || c == null || roll.player != player || c.properties != props
                || props.getShiny() != null || c.adjusted) return denominator;
        var value = LocalWeights.shiny(denominator,
                (d,p) -> roll.trial.local(LOCAL_SHINY, roll.cause.getEntityUUID(), d, p),
                roll.distance(c.position));
        c.adjusted = value != denominator;
        return value;
    }
}
