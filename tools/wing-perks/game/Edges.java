import com.bigbangcraft.leaderboards.Leaderboards;
import com.cobblemon.mod.common.*;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.api.events.pokeball.PokemonCatchRateEvent;
import com.cobblemon.mod.common.api.events.pokemon.ExperienceGainedEvent;
import com.cobblemon.mod.common.api.pokeball.PokeBalls;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.spawning.SpawnCause;
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawner;
import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.battles.ai.RandomBattleAI;
import com.cobblemon.mod.common.entity.pokeball.EmptyPokeBallEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi;
import com.pedrodalben.bigbangessentials.economy.gems.shop.GemShop;
import com.pedrodalben.bigbangessentials.economy.gems.wings.*;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.*;

/** Disposable dedicated-server inputs only. No mutation of trial state, result or event payload. */
final class Edges {
  static int revoked = -1;
  static int attempts;

  static void log(String s) {
    System.out.println("EDGE " + s);
  }

  static void monitor() {
    for (var priority : List.of(Priority.HIGHEST, Priority.LOWEST)) {
      CobblemonEvents.POKEMON_CATCH_RATE.subscribe(
          priority,
          (Consumer<PokemonCatchRateEvent>)
              e ->
                  log(
                      "catch "
                          + priority
                          + " rate="
                          + e.getCatchRate()
                          + " thrower="
                          + e.getThrower().method_5667()));
    }
    CobblemonEvents.EXPERIENCE_GAINED_EVENT_POST.subscribe(
        (Consumer<ExperienceGainedEvent.Post>)
            e ->
                log(
                    "earned="
                        + e.getExperience()
                        + " source="
                        + e.getSource().getClass().getSimpleName()
                        + " xp="
                        + e.getPokemon().getExperience()));
    CobblemonEvents.BATTLE_VICTORY.subscribe(
        (Consumer<BattleVictoryEvent>)
            e ->
                log(
                    "victory wild="
                        + e.getBattle().isPvW()
                        + " winners="
                        + e.getWinners().getFirst().getPlayerUUIDs()));
    ServerTickEvents.END_SERVER_TICK.register(s -> {
      if (s.method_3760().method_14571().isEmpty()) return;
      var p = s.method_3760().method_14571().getFirst();
      int tick = s.method_3780();
      if (revoked >= 0 && tick - revoked < 9)
        log("delta=" + (tick - revoked) + " walk=" + p.method_45325(class_5134.field_23719));
      if (tick % 10 != 0 || attempts >= 20) return;
      var battle = BattleRegistry.getBattleByParticipatingPlayer(p);
      if (battle == null) return;
      var actor = battle.getActor(p);
      var req = actor.getRequest();
      if (tick % 120 == 0)
        log(
            "battle tick="
                + tick
                + " turn="
                + battle.getTurn()
                + " choice="
                + actor.getMustChoose()
                + " req="
                + (req != null)
                + " responses="
                + actor.getResponses().size());
      if (!actor.getMustChoose()
          || req == null
          || req.getActive() == null
          || req.getActive().isEmpty()
          || !actor.getResponses().isEmpty()) return;
      attempts++;
      try {
        var action =
            new RandomBattleAI()
                .choose(
                    actor.getActivePokemon().getFirst(),
                    battle,
                    actor.getSide(),
                    req.getActive().getFirst(),
                    false);
        log("turn=" + battle.getTurn() + " action=" + action);
        actor.setActionResponses(List.of(action));
      } catch (Exception ex) {
        log("action failure=" + ex);
      }
    });
  }

  static PokemonEntity wild(class_3222 p) {
    return p
        .method_37908()
        .method_8390(
            PokemonEntity.class,
            new class_238(-100, -64, -100, 100, 120, 100),
            q ->
                q.getPokemon().isWild()
                    && q.getBattleId() == null
                    && q.getSpawnCause() != null
                    && q.getSpawnCause().getClass() == SpawnCause.class
                    && q.getSpawnCause().getSpawner() instanceof PlayerSpawner source
                    && source.getUuid().equals(p.method_5667()))
        .stream()
        .max(Comparator.comparingInt(q -> q.getPokemon().getLevel()))
        .orElseThrow();
  }

  static EmptyPokeBallEntity launch(class_3222 p) {
    var w = p.method_37908();
    var stack = PokeBalls.getPokeBall().stack(2);
    p.method_6122(class_1268.field_5808, stack);
    stack.method_7913(w, p, class_1268.field_5808);
    if (stack.method_7947() != 1) throw new AssertionError("ball consumption");
    return w.method_8390(
            EmptyPokeBallEntity.class,
            new class_238(-100, -64, -100, 100, 120, 100),
            b -> b.method_24921() == p)
        .getLast();
  }

  static void run(class_3222 p, String command) throws Exception {
    var id = p.method_5667();
    var s = p.method_5682();
    if (!UUID.nameUUIDFromBytes("OfflinePlayer:AsaSol".getBytes()).equals(id)
        || GemsApi.salesEnabled() != java.nio.file.Files.exists(java.nio.file.Path.of("two-accounts"))
        || !java.nio.file.Files.exists(java.nio.file.Path.of("private-lab")))
      throw new AssertionError();
    Cases.run(p, command);
    log("server swimming=" + p.method_5681() + " wet=" + p.method_5799());
    var trial = ((Map<?, ?>) Cases.field(WingTrial.class, "live").get(null)).get(p);
    if (trial != null)
      log(
          "safe="
              + Cases.field(WingTrial.class, "safeAfter").get(trial)
              + " valid="
              + Cases.field(WingTrial.class, "validUntil").get(trial)
              + " receipts="
              + Cases.field(WingTrial.class, "rights").get(trial));
    switch (command) {
      case "revoke" -> {
        var db = DatabaseManager.getInstance();
        if (!db.getType().toString().equalsIgnoreCase("sqlite"))
          throw new AssertionError("not a test SQLite");
        if (p.method_45325(class_5134.field_23719) < .104) throw new AssertionError("inactive");
        int changed =
            db.getExecutor()
                .executeUpdate(
                    "UPDATE bbe_gem_operations SET status='FAILED' WHERE player_uuid=? AND"
                        + " idempotency_key=? AND status='COMPLETED'",
                    q -> {
                      q.setString(1, id.toString());
                      q.setString(2, GemShop.prefix(id) + "wing_14");
                    })
                .join();
        if (changed != 1 || GemsApi.wings(id).contains("wing_14")) throw new AssertionError();
        revoked = s.method_3780();
        log("revoked sqlite tick=" + revoked + " walk=" + p.method_45325(class_5134.field_23719));
        if (GemsApi.salesEnabled()) return;
        Leaderboards.submit(
                "safari",
                "captures",
                UUID.randomUUID().toString(),
                id,
                System.currentTimeMillis(),
                1,
                "")
            .thenAccept(x -> log("rank=" + x));
      }
      case "battle", "throw", "hit" -> {
        var party = Cobblemon.INSTANCE.getStorage().getParty(p);
        if (party.get(0) == null) party.add(PokemonSpecies.getByName("charizard").create(86));
        var target = wild(p);
        target.method_5814(p.method_23317(), p.method_23318(), p.method_23321() + 3);
        log(
            "natural="
                + target.getPokemon().getSpecies().getName()
                + " level="
                + target.getPokemon().getLevel()
                + " owner="
                + id);
        if (command.equals("battle")) {
          log("battle=" + BattleBuilder.INSTANCE.pve(p, target, party.get(0).getUuid()));
        } else {
          var ball = launch(p);
          ball.getCaptureFuture()
              .thenAccept(ok -> log("actual outcome=" + ok + " state=" + ball.getCaptureState()));
          // Aim a real consumed projectile at a natural target. Cobblemon resolves the collision
          // and outcome.
          ball.method_5814(
              target.method_23317(), target.method_23318() + .18, target.method_23321() - .35);
          ball.method_18799(new class_243(0, 0, .44));
          if (command.equals("hit")) {
            var impact =
                EmptyPokeBallEntity.class.getDeclaredMethod("method_7454", class_3966.class);
            impact.setAccessible(true);
            impact.invoke(ball, new class_3966(target));
          }
          log("flight=" + ball.getCaptureState() + " target=" + target.method_24515());
        }
      }
      case "foreign" -> {
        var other =
            s.method_3760().method_14571().stream().filter(x -> x != p).findFirst().orElseThrow();
        var target =
            new PokemonEntity(
                p.method_37908(),
                PokemonSpecies.getByName("pidgey").create(8),
                CobblemonEntities.POKEMON);
        target.method_5814(p.method_23317(), p.method_23318(), p.method_23321() + 2);
        target.method_5780("bbe.wild.v1." + id + ".wing_02");
        var ball = launch(other);
        var can = class_1676.class.getDeclaredMethod("method_26958", class_1297.class);
        can.setAccessible(true);
        var impact = EmptyPokeBallEntity.class.getDeclaredMethod("method_7454", class_3966.class);
        impact.setAccessible(true);
        boolean allowed = (boolean) can.invoke(ball, target);
        impact.invoke(ball, new class_3966(target));
        log(
            "third="
                + other.method_5667()
                + " canHit="
                + allowed
                + " afterHit="
                + ball.getCaptureState()
                + " resolved="
                + ball.getCaptureFuture().isDone()
                + " battle="
                + target.canBattle(other));
        if (allowed
            || ball.getCaptureState() != EmptyPokeBallEntity.CaptureState.NOT
            || ball.getCaptureFuture().isDone()
            || target.canBattle(other)) throw new AssertionError();
        ball.method_31472();
        Leaderboards.submit(
                "safari",
                "captures",
                UUID.randomUUID().toString(),
                other.method_5667(),
                System.currentTimeMillis(),
                1,
                "")
            .thenAccept(x -> log("otherRank=" + x));
      }
    }
  }
}
