import com.pedrodalben.bigbangessentials.economy.gems.wings.WingActions;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.pedrodalben.bigminecraftaddons.wings.WingServer;
import com.pedrodalben.bigbangessentials.economy.gems.api.*;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import com.pedrodalben.bigbangessentials.economy.gems.shop.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;

public class Lab implements ModInitializer {
  public void onInitialize() {
    boolean multi = Files.exists(Path.of("two-accounts"));
    boolean edges = Files.exists(Path.of("edge-probe"));
    if (edges) Edges.monitor();
    ServerLifecycleEvents.SERVER_STARTED.register(s -> {
      if (!Files.exists(Path.of("private-lab"))
          || GemsApi.salesEnabled() != multi || GemsApi.externalSalesEnabled()
          || s.method_3760().method_14571().size() != 0) throw new AssertionError();
      UUID id = UUID.nameUUIDFromBytes("OfflinePlayer:AsaSol".getBytes());
      var m = GemsManager.getInstance();
      var c = GemCatalog.defaults();
      System.setProperty("bigbangessentials.gems.shop", "true");
      try {
        if (!GemShop.event(m, id, multi ? 750 : 650, "fictional").success()) throw new AssertionError("seed");
        for (var q : c.products())
          if (GemsApi.isWing(q.id()) && (multi || !Set.of("wing_02", "wing_04").contains(q.id()))) {
            if (q.price() != 50 || !GemShop.purchase(m, id, c, q).success())
              throw new AssertionError(q.id());
          }
      } finally {
        if (!multi) System.clearProperty("bigbangessentials.gems.shop");
      }
      if (multi) {
        var lua = UUID.nameUUIDFromBytes("OfflinePlayer:AsaLua".getBytes());
        if (!GemShop.event(m,lua,50,"fictional-lua").success()) throw new AssertionError();
        var q = c.products().stream().filter(x->x.id().equals("wing_14")).findFirst().orElseThrow();
        long before=m.getBalanceView(lua).availableBalance();
        if (!GemShop.purchase(m,lua,c,q).success() || before!=50 || m.getBalanceView(lua).availableBalance()!=0
            || m.getBalanceView(id).availableBalance()!=0 || !GemsApi.wings(lua).equals(Set.of("wing_14"))
            || GemsApi.wings(id).size()!=15 || !s.method_3852()) throw new AssertionError("receipts or PvP");
        System.out.println("MULTI purchases=15+1 balances=0,0 pvp=true external="+GemsApi.externalSalesEnabled());
      }
      System.out.println("PROBE rights=" + GemsApi.wings(id) + " sales=" + GemsApi.salesEnabled());
    });
    ServerTickEvents.END_SERVER_TICK.register(s -> {
      var file = Path.of("trigger");
      if (!Files.exists(file)) return;
      try {
        String cmd = Files.readString(file).strip();
        Files.delete(file);
        var p = s.method_3760().method_14571().getFirst();
        if (multi) {
          var b=s.method_3760().method_14571().getLast();
          if (b==p || !GemsApi.salesEnabled()) throw new AssertionError("both players required");
          System.out.println("MULTI "+cmd+" other="+b.method_45325(net.minecraft.class_5134.field_23719)+" key="+WingServer.benefitCandidateV1(b));
          if(cmd.equals("sample") || cmd.equals("separate")){
            int cleared=0;
            for (var wild : p.method_37908().method_8390(PokemonEntity.class,
                new net.minecraft.class_238(-100,-64,-100,100,160,100), q->q.getPokemon().isWild() && q.getBattleId()==null)){
              wild.method_31472();
              cleared++;
            }
            System.out.println("MULTI nearby="+cleared);
          }
          else if(cmd.equals("revoke")) Edges.run(p,cmd);
          else if(cmd.equals("pvp")) p.method_7324(b);
          else if(cmd.equals("ranked")){
            var cons=Class.forName("com.bigbangcraft.fishing.PortHook").getDeclaredConstructor(net.minecraft.class_3222.class,UUID.class);
            cons.setAccessible(true);
            var hook=(net.minecraft.class_1536)cons.newInstance(p,UUID.randomUUID());
            p.field_7513=hook;
            int delay=WingActions.fishing(hook,100);
            p.field_7513=null;
            System.out.println("MULTI rankedDelay="+delay);
          }else Cases.run(p,cmd);
        }
        else if (edges) Edges.run(p, cmd);
        else Cases.run(p, cmd);
      } catch (Throwable e) {
        e.printStackTrace();
      }
    });
  }
}
