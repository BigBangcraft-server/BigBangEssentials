package lab;

import com.pedrodalben.bigbangessentials.adminshop.AdminShopTransactionService;
import com.pedrodalben.bigbangessentials.economy.managers.EconomyManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Disposable test fixture only. Commands arrive from the private lab directory. */
public final class GymShopProbe implements ModInitializer {
    private static final Path ACTION = Path.of("gym-action");

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!Files.exists(ACTION)) return;
            try {
                var action = Files.readString(ACTION).trim();
                Files.delete(ACTION);
                var player = server.method_3760().method_14571().stream()
                        .filter(p -> p.method_7334().getName().equals("GemasLab")).findFirst().orElseThrow();
                var id = player.method_5667();
                var money = EconomyManager.getInstance();
                String prefix = "GYM_SHOP " + action + " ";
                switch (action) {
                    case "lock", "unlock" -> {
                        var field = Class.forName("com.bigbangcraft.gyms.Hooks").getDeclaredField("hub");
                        field.setAccessible(true);
                        var hub = field.get(null);
                        var member = hub.getClass().getDeclaredField("shoppingLocks");
                        member.setAccessible(true);
                        @SuppressWarnings("unchecked")
                        var locks = (Set<UUID>) member.get(hub);
                        boolean changed = action.equals("lock") ? locks.add(id) : locks.remove(id);
                        System.out.println(prefix + changed);
                    }
                    case "fund" -> money.creditAsync(id, BigDecimal.TEN, "smoke:fixture:1", "Smoke test",
                            Map.of("source", "smoke", "reference", "1")).whenComplete((r, e) ->
                            System.out.println(prefix + (e == null ? r.status() : e)));
                    case "balance" -> money.getBalanceAsync(id).whenComplete((amount, e) ->
                            System.out.println(prefix + (e == null ? amount.toPlainString() : e)));
                    case "BUY", "SELL" -> AdminShopTransactionService.getInstance()
                            .executeAsync(player, "blocks_12", AdminShopTransactionService.Operation.valueOf(action), 1)
                            .whenComplete((r, e) -> System.out.println(prefix
                                    + (e == null ? r.success() + " " + r.message() : e)));
                    default -> throw new IllegalArgumentException(action);
                }
            } catch (Exception e) {
                throw new IllegalStateException("Smoke fixture failed", e);
            }
        });
    }
}
