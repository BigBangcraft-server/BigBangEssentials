package com.pedrodalben.bigbangessentials.adminshop;

import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.menu.MenuSystem;
import com.pedrodalben.bigbangessentials.menu.action.*;
import com.pedrodalben.bigbangessentials.menu.api.MenuService;
import com.pedrodalben.bigbangessentials.menu.pagination.*;
import com.pedrodalben.bigbangessentials.menu.session.MenuContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;

final class InventorySaleMenu implements MenuDataProvider, MenuActionHandler {
    private static final String LIST = "adminshop_inventory";
    private static final String CONFIRM = "adminshop_confirm";
    private static final Set<UUID> RUNNING = ConcurrentHashMap.newKeySet();

    public String id() { return "adminshop.inventory"; }
    public String type() { return "adminshop_inventory"; }
    private static MenuService menus() { return MenuSystem.getInstance().getMenuService(); }
    private static String money(BigDecimal value) { return ConfigManager.getCurrencySymbol() + value.toPlainString().replace('.', ','); }
    private static void tell(ServerPlayer p, String message) { p.sendSystemMessage(Component.literal(message)); }

    static int open(ServerPlayer p, int page) {
        if (!InventorySale.allowed(p) || AdminShopManager.getInstance().getStateStatus() != AdminShopManager.StateStatus.READY) {
            tell(p, "§cA loja está indisponível ou você não tem acesso.");
            return 0;
        }
        if (RUNNING.contains(p.getUUID())) {
            tell(p, "§eAguarde a conclusão da venda atual.");
            return 0;
        }
        var quote = InventorySale.quote(p);
        show(p, quote, false, page, quote);
        return 1;
    }

    private static void show(ServerPlayer player, InventorySale quote, boolean confirm, int page, InventorySale original) {
        int groups = quote.lines().size();
        var first = groups == 1 ? quote.lines().getFirst() : null;
        var values = new HashMap<String, Object>();
        values.put("quote", quote);
        values.put("original", original);
        values.put("page", page);
        values.put("empty", groups == 0);
        values.put("heading", groups == 0 ? "Nenhum item vendável" : "Vender · " + quote.count() + " itens · " + money(quote.total()));
        values.put("amount", quote.count());
        values.put("total", money(quote.total()));
        values.put("summary", first == null ? groups + " tipos de item" : first.name());
        values.put("icon", first == null ? "minecraft:chest" : first.item());
        var context = new MenuContext(player.getUUID(), "pt_BR", Map.copyOf(values), Map.of(),
                "adminshop", "sellall", UUID.randomUUID());
        String menu = confirm ? CONFIRM : LIST;
        int size = menus().getMenu(LIST).map(m -> Math.max(1, m.pagination().contentSlots().size())).orElse(1);
        int index = confirm ? 1 : Math.min(page, Math.max(1, Math.ceilDiv(groups, size)));
        menus().openMenuFromBack(player, menu, "main", index, context, new ArrayDeque<>())
                .thenAcceptAsync(result -> {
                    if (result == null || !result.success()) tell(player, "§cNão foi possível abrir a venda. Tente /shop.");
                }, player.server);
    }

    public CompletionStage<MenuDataResult> provide(ServerPlayer player, MenuContext context, PaginationRequest request) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (!(context.values().get("quote") instanceof InventorySale quote))
            return CompletableFuture.completedFuture(new MenuDataResult(rows, 0));
        int from = (request.page() - 1) * request.itemsPerPage();
        for (int i = from; i < Math.min(quote.lines().size(), from + request.itemsPerPage()); i++) {
            var line = quote.lines().get(i);
            rows.add(Map.of("product", line.product(), "icon", line.item(), "label", line.name(),
                    "quantity", line.count(), "unit", money(line.unit()), "subtotal", money(line.total())));
        }
        return CompletableFuture.completedFuture(new MenuDataResult(rows, quote.lines().size()));
    }

    public CompletionStage<ActionExecutionResult> execute(ActionContext c) {
        ServerPlayer p = c.player();
        if (!c.session().isClosed() && c.session().getContainerMenu() == p.containerMenu && InventorySale.online(p)
                && menus().getCurrentSession(p.getUUID()).orElse(null) == c.session()) {
            handle(c, p);
        }
        return CompletableFuture.completedFuture(ActionExecutionResult.success());
    }

    private void handle(ActionContext c, ServerPlayer player) {
        String action = c.param("mode", String.class);
        if ("open".equals(action)) { open(player, 1); return; }
        if ("back".equals(action)) { AdminShopCommand.openStore(player.createCommandSourceStack(), "money"); return; }
        if (!(c.context().values().get("quote") instanceof InventorySale quote)) return;
        int page = LIST.equals(c.menu().id()) ? c.session().getCurrentPageIndex() : (Integer)c.context().values().get("page");
        if ("cancel".equals(action)) { open(player, page); return; }
        if (quote.lines().isEmpty() || !player.containerMenu.getCarried().isEmpty()) {
            tell(player, "§eGuarde os itens no inventário e abra a venda novamente.");
            return;
        }
        InventorySale current = InventorySale.quote(player);
        if (LIST.equals(c.menu().id())) {
            if (!quote.equals(current)) { changed(player, page); return; }
            if ("one".equals(action)) {
                String id = c.param("product", String.class);
                quote = new InventorySale(quote.lines().stream().filter(line -> line.product().equals(id)).toList());
                if (quote.lines().size() != 1) return;
            } else if (!"all".equals(action)) return;
            show(player, quote, true, page, current);
        } else if (CONFIRM.equals(c.menu().id()) && "confirm".equals(action)) {
            if (!current.equals(c.context().values().get("original"))) { changed(player, page); return; }
            player.closeContainer();
            if (!RUNNING.add(player.getUUID())) return;
            var idle = player.containerMenu;
            var result = new Progress();
            CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
            for (var line : quote.lines()) {
                chain = chain.thenComposeAsync(ignored -> result.sell(player, line), player.server);
            }
            chain.whenCompleteAsync((done, error) -> {
                RUNNING.remove(player.getUUID());
                if (!InventorySale.online(player)) return;
                if (result.count > 0) {
                    String status = error == null && result.failure == null ? "§aVenda concluída!" : "§eVenda parcial.";
                    tell(player, status + " §f" + result.count + " itens §7· §a+" + money(result.total));
                }
                if (error != null) tell(player, "§cVenda interrompida. Confira o saldo antes de tentar novamente.");
                else if (result.failure != null) tell(player, result.failure);
                if (player.containerMenu == idle) open(player, page);
            }, player.server);
        }
    }

    private static void changed(ServerPlayer player, int page) {
        tell(player, "§eA loja ou o inventário mudou. Revise os novos valores.");
        open(player, page);
    }

    private static final class Progress {
        int count;
        BigDecimal total = BigDecimal.ZERO;
        String failure;

        CompletableFuture<Void> sell(ServerPlayer player, InventorySale.Line line) {
            if (failure != null || !InventorySale.online(player)) return CompletableFuture.completedFuture(null);
            int quantity = Math.min(line.count(), line.batch());
            return AdminShopTransactionService.getInstance().sellQuoted(player, line).thenComposeAsync(result -> {
                if (!result.success()) failure = result.message();
                else {
                    count += quantity;
                    total = total.add(line.amount(quantity));
                    if (result.reviewRequired()) failure = result.message();
                    if (line.count() > quantity) return sell(player, line.after(quantity));
                }
                return CompletableFuture.completedFuture(null);
            }, player.server);
        }
    }
}
