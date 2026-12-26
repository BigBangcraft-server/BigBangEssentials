import com.pedrodalben.bigbangessentials.economy.gems.api.*;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import com.pedrodalben.bigbangessentials.economy.gems.shop.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;

public class Lab implements ModInitializer {
  public void onInitialize() {
    boolean edges = Files.exists(Path.of("edge-probe"));
    if (edges) Edges.monitor();
    ServerLifecycleEvents.SERVER_STARTED.register(s -> {
      if (!Files.exists(Path.of("private-lab"))
          || GemsApi.salesEnabled()
          || s.method_3760().method_14571().size() != 0) throw new AssertionError();
      UUID id = UUID.nameUUIDFromBytes("OfflinePlayer:AsaSol".getBytes());
      var m = GemsManager.getInstance();
      var c = GemCatalog.defaults();
      System.setProperty("bigbangessentials.gems.shop", "true");
      try {
        if (!GemShop.event(m, id, 650, "fictional").success()) throw new AssertionError("seed");
        for (var q : c.products())
          if (GemsApi.isWing(q.id()) && !Set.of("wing_02", "wing_04").contains(q.id())) {
            if (q.price() != 50 || !GemShop.purchase(m, id, c, q).success())
              throw new AssertionError(q.id());
          }
      } finally {
        System.clearProperty("bigbangessentials.gems.shop");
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
        if (edges) Edges.run(p, cmd);
        else Cases.run(p, cmd);
      } catch (Throwable e) {
        e.printStackTrace();
      }
    });
  }
}
