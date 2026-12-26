import br.com.bigbangcraft.instances.api.*;
import com.bigbangcraft.leaderboards.Leaderboards;
import com.cobblemon.mod.common.*;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.*;
import com.cobblemon.mod.common.api.events.pokeball.PokemonCatchRateEvent;
import com.cobblemon.mod.common.api.pokeball.PokeBalls;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.pokemon.experience.BattleExperienceSource;
import com.cobblemon.mod.common.api.spawning.SpawnCause;
import com.cobblemon.mod.common.api.spawning.detail.SpawnPool;
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawner;
import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.battles.actor.*;
import com.cobblemon.mod.common.battles.ai.RandomBattleAI;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokeball.EmptyPokeBallEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.pedrodalben.bigbangessentials.economy.gems.wings.*;
import com.pedrodalben.bigbangeventos.BigBangEventos;
import com.pedrodalben.bigbangeventos.definition.*;
import com.pedrodalben.bigminecraftaddons.wings.WingServer;
import java.lang.reflect.*;
import java.util.*;
import ludichat.cobbreeding.*;
import net.minecraft.*;

/** 1.21.1 intermediary names target the shipped JARs. Inputs below belong to an offline lab player. */
public class Cases {
  static void tick(Object t) throws Exception {
    var m = WingTrial.class.getDeclaredMethod("update");
    m.setAccessible(true);
    m.invoke(t);
  }

  static Field field(Class<?> c, String key) throws Exception {
    var f = c.getDeclaredField(key);
    f.setAccessible(true);
    return f;
  }

  static void log(String s) {
    System.out.println("CASE " + s);
  }

  static void seed(class_3222 p) {
    var rng = p.method_59922();
    for (int i = 0; i < 50000; i++) {
      rng.method_43052(i);
      double x = rng.method_43058();
      if (x < .05) {
        log("seed=" + i + " roll=" + x);
        rng.method_43052(i);
        return;
      }
    }
    throw new AssertionError();
  }

  public static void run(class_3222 p, String cmd) throws Exception {
    var s = p.method_5682();
    var id = p.method_5667();
    var w = p.method_37908();
    var hand = class_1268.field_5808;
    var t = ((Map<?, ?>) field(WingTrial.class, "live").get(null)).get(p);
    var key = WingServer.benefitCandidateV1(p);
    var check = WingTrial.class.getDeclaredMethod("eligible", class_3222.class, String.class);
    check.setAccessible(true);
    log(
        cmd
            + " tick="
            + s.method_3780()
            + " key="
            + key
            + " ground="
            + p.method_24828()
            + " pos="
            + p.method_24515()
            + " live="
            + (t != null)
            + " ready="
            + check.invoke(null, p, key)
            + " cursor="
            + (t == null ? "" : field(WingTrial.class, "cursor").get(t))
            + " walk="
            + p.method_45325(class_5134.field_23719)
            + " mine="
            + p.method_45325(class_5134.field_49076)
            + " water="
            + p.method_45325(class_5134.field_51578));
    var food = p.method_7344();
    switch (cmd) {
      case "event" -> {
        var api = BigBangEventos.api();
        var def = new EventDefinition("wingtest", "generic", "local");
        def.enabled(true);
        def.playerLimits(1, 5);
        for (var place : List.of(LocationName.ENTRANCE, LocationName.LOBBY, LocationName.EXIT))
          def.location(place, new EventLocation("local", "minecraft:overworld", .5, -60, .5, 0, 0));
        api.saveEvent(def);
        api.openRegistration("wingtest");
        try {
          api.joinEvent(id, "wingtest");
          log(
              "event joined="
                  + api.getSessionByPlayer(id).isPresent()
                  + " eligible="
                  + check.invoke(null, p, key));
        } finally {
          api.leaveEvent(id);
          api.cancelEvent("wingtest", "done");
        }
      }
      case "7" -> {
        var at = p.method_24515();
        var old = w.method_8320(at);
        var update = class_1297.class.getDeclaredMethod("method_5876");
        update.setAccessible(true);
        try {
          w.method_8652(at, class_2246.field_10382.method_9564(), 2);
          update.invoke(p);
          p.method_5728(true);
          p.method_5796(true);
          tick(t);
          log(
              "swim inWater="
                  + p.method_5799()
                  + " speed="
                  + p.method_45325(class_5134.field_23719)
                  + " efficiency="
                  + p.method_45325(class_5134.field_51578));
        } finally {
          p.method_5796(false);
          p.method_5728(false);
          w.method_8652(at, old, 2);
          update.invoke(p);
          tick(t);
          log("dry=" + p.method_45325(class_5134.field_51578));
        }
      }
      case "9" -> {
        var egg =
            EggUtilities.getEggFromPokemonProperties(
                PokemonProperties.Companion.parse("pidgey"), 1000);
        var timer = PokemonEgg.Companion.getTIMER();
        egg.method_57379(timer, 1000);
        egg.method_57379(PokemonEgg.Companion.getSECOND(), 20);
        var old = p.method_6047();
        double x = p.method_23317(), y = p.method_23318(), z = p.method_23321();
        try {
          p.method_6122(hand, egg);
          tick(t);
          egg.method_7909().method_7888(egg, w, p, 0, true); // Cobbreeding inventoryTick
          int raw = egg.method_57825(timer, -1);
          p.method_5814(x + .12, y, z);
          tick(t);
          log("egg raw=" + raw + " final=" + egg.method_57825(timer, -1));
        } finally {
          p.method_5814(x, y, z);
          p.method_6122(hand, old);
        }
      }
      case "15", "xp" -> {
        var party = Cobblemon.INSTANCE.getStorage().getParty(p);
        if (party.get(0) == null) party.add(PokemonSpecies.getByName("eevee").create(35));
        var mine = party.get(0);
        log("xp=" + mine.getExperience() + " owner=" + (mine.getOwnerPlayer() == p));
        if (cmd.equals("xp")) break;
        var wild = PokemonSpecies.getByName("pidgey").create(10);
        var self = new BattlePokemon(mine, mine, List.of(), List.of());
        var rival = new BattlePokemon(wild, wild, List.of(), List.of());
        var user = new PlayerBattleActor(id, List.of(self));
        var foe = new PokemonBattleActor(wild.getUuid(), rival, 30, new RandomBattleAI());
        var battle =
            new PokemonBattle(new BattleFormat(), new BattleSide(user), new BattleSide(foe));
        log("pvw=" + battle.isPvW() + " players=" + battle.getPlayers().size());
        CobblemonEvents.BATTLE_STARTED_PRE.post(
            new BattleStartedEvent.Pre(battle, class_2561.method_43470("lab")));
        mine.addExperienceWithPlayer(p, new BattleExperienceSource(battle, List.of(rival)), 100);
        log("xp base=" + mine.getExperience());
        CobblemonEvents.BATTLE_VICTORY.post(
            new BattleVictoryEvent(battle, List.of(user), List.of(foe), false));
      }
      case "guard" -> {
        var owner = BigBangInstances.service(s).forMod("wingtest");
        var session =
            owner.openSession(
                new SessionSettings(
                    class_1937.field_25179,
                    new class_238(-64, -64, -64, 64, 300, 160),
                    SessionSettings.PublicEntities.HIDDEN));
        try {
          owner.join(session, p);
          log("instance=" + check.invoke(null, p, key));
        } finally {
          owner.closeSession(session);
        }
        if (p.method_5780("bbg_league_active"))
          try {
            log("league=" + check.invoke(null, p, key));
          } finally {
            p.method_5738("bbg_league_active");
          }
        log("restored=" + check.invoke(null, p, key));
        if (java.nio.file.Files.exists(java.nio.file.Path.of("two-accounts"))) break;
        Leaderboards.submit(
                "fishing",
                "catches",
                UUID.randomUUID().toString(),
                id,
                System.currentTimeMillis(),
                1,
                "")
            .thenAccept(x -> log("ranking=" + x));
      }
      case "1" -> {
        food.method_35218(0);
        p.method_5728(true);
        p.method_54720(1, 0, 0); // ServerPlayer.checkMovementStatistics
        p.method_5728(false);
        log("hunger=" + food.method_35219());
      }
      case "3" -> {
        var hook = new class_1536(p, w, 0, 0);
        p.field_7513 = hook;
        hook.method_59922().method_43052(748);
        var m = class_1536.class.getDeclaredMethod("method_6949", class_2338.class);
        m.setAccessible(true);
        m.invoke(hook, p.method_24515());
        log("fish=" + field(class_1536.class, "field_7174").get(hook));
        p.field_7513 = null;
      }
      case "5" -> {
        p.method_6033(10);
        food.method_7580(20);
        food.method_7581(10);
        food.method_35218(0);
        for (int i = 0; i < 10; i++) food.method_7588(p);
        log("regen=" + (p.method_6032() - 10));
        p.method_6033(20);
      }
      case "6" -> p.method_6122(hand, new class_1799(class_1802.field_8377));
      case "8" -> {
        var a = new class_1799(class_1802.field_8639, 2);
        p.method_6122(hand, a);
        p.method_23669();
        seed(p);
        try {
          var result = a.method_7913(w, p, hand);
          log("rocket=" + a.method_7947() + " result=" + result);
        } finally {
          p.method_23670();
        }
      }
      case "10" -> {
        var pos =
            new class_2338(
                (int) Math.floor(p.method_23317()) + 1,
                (int) p.method_23318(),
                (int) Math.floor(p.method_23321()));
        w.method_8501(
            new class_2338(pos.method_10263(), pos.method_10264() - 1, pos.method_10260()),
            class_2246.field_10362.method_9564());
        w.method_8501(pos, ((class_2302) class_2246.field_10293).method_9828(7));
        int before = p.method_31548().method_18861(class_1802.field_8861);
        seed(p);
        boolean broken = p.field_13974.method_14266(pos);
        log(
            "wheat="
                + (p.method_31548().method_18861(class_1802.field_8861) - before)
                + " broken="
                + broken);
      }
      case "11" -> {
        p.method_6033(20);
        p.method_5747(13, 1, p.method_48923().method_48827()); // causeFallDamage
        log("fall=" + (20 - p.method_6032()));
        p.method_6033(20);
      }
      case "12", "13" -> {
        var a = PokeBalls.getPokeBall().stack(2);
        p.method_6122(hand, a);
        var result = a.method_7913(w, p, hand);
        var used =
            (Map<?, ?>)
                field(Class.forName(WingTrial.class.getPackageName() + ".WingCobble"), "consumed")
                    .get(null);
        log("throw=" + result + " count=" + a.method_7947() + " consumed=" + used.size());
        var ball =
            w.method_8390(
                    EmptyPokeBallEntity.class,
                    new class_238(-64, -64, -64, 64, 300, 160),
                    b -> b.method_24921() == p)
                .getLast();
        var target =
            new PokemonEntity(
                w, PokemonSpecies.getByName("pidgey").create(8), CobblemonEntities.POKEMON);
        target.method_5814(p.method_23317(), p.method_23318(), p.method_23321());
        target.setSpawnCause(new SpawnCause(new PlayerSpawner(p, new SpawnPool("lab")), p));
        var event = new PokemonCatchRateEvent(p, ball, target, 100);
        CobblemonEvents.POKEMON_CATCH_RATE.post(event);
        ball.setCaptureState(EmptyPokeBallEntity.CaptureState.BROKEN_FREE);
        seed(p);
        ball.getCaptureFuture().complete(false);
        log("catch=" + event.getCatchRate() + " count=" + a.method_7947());
        ball.method_31472();
      }
    }
  }
}
