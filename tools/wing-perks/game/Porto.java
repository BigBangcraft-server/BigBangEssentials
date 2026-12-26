import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Client-side observation and ordinary controls only. Never sends an effect packet. */
public class Porto implements ClientModInitializer {
  int ticks, swim;
  boolean joined;

  public void onInitializeClient() {
    ClientTickEvents.END_CLIENT_TICK.register(mc -> {
      if (mc.field_1724 == null) return;
      var p = mc.field_1724;
      try {
        var f =
            Class.forName("com.pedrodalben.bigminecraftaddons.client.wings.WingClient")
                .getDeclaredField("DISPLAY");
        f.setAccessible(true);
        Object displayed = ((Map<?, ?>) f.get(null)).get(p.method_5667());
        if (!joined) {
          joined = true;
          System.out.println("PORTO connected " + p.method_5667());
        }
        if (++ticks % 20 == 0 || swim > 0) {
          System.out.println(
              "PORTO tick="
                  + ticks
                  + " selection="
                  + displayed
                  + " walk="
                  + p.method_45325(net.minecraft.class_5134.field_23719)
                  + " water="
                  + p.method_45325(net.minecraft.class_5134.field_51578)
                  + " swimming="
                  + p.method_5681()
                  + " z="
                  + p.method_23321());
        }
        var file = Path.of("control");
        if (Files.exists(file)) {
          var cmd = Files.readString(file).strip();
          Files.delete(file);
          System.out.println("PORTO control=" + cmd);
          if (mc.field_1755 != null) mc.method_1507(null);
          if (cmd.equals("swim")) swim = 160;
          else if (cmd.startsWith("asas ")) p.field_3944.method_45730(cmd);
        }
        if (swim > 0) {
          mc.field_1690.field_1894.method_23481(swim > 1);
          mc.field_1690.field_1867.method_23481(swim > 1);
          if (--swim == 0) System.out.println("PORTO lane end");
        }
      } catch (Exception ex) {
        throw new IllegalStateException(ex);
      }
    });
  }
}
