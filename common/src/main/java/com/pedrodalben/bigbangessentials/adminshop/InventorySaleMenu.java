package com.pedrodalben.bigbangessentials.adminshop;

import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.menu.MenuSystem;
import com.pedrodalben.bigbangessentials.menu.action.*;
import com.pedrodalben.bigbangessentials.menu.api.MenuService;
import com.pedrodalben.bigbangessentials.menu.pagination.*;
import com.pedrodalben.bigbangessentials.menu.session.MenuContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;

final class InventorySaleMenu implements MenuDataProvider, MenuActionHandler {
    private static final String LIST = "adminshop_review";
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
        values.put("empty", original.lines().isEmpty());
        values.put("selected", groups > 0);
        values.put("snapshot", player.getInventory().items.stream().map(ItemStack::copy).toList());
        values.put("heading", "Itens disponíveis para venda");
        values.put("amount", quote.count());
        values.put("total", money(quote.total()));
        values.put("summary", first == null ? groups + " tipos de item" : first.name());
        values.put("icon", first == null ? "minecraft:chest" : first.item());
        var context = new MenuContext(player.getUUID(), "pt_BR", Map.copyOf(values), Map.of(),
                "adminshop", "sellall", UUID.randomUUID());
        String menu = confirm ? CONFIRM : LIST;
        int size = menus().getMenu(LIST).map(m -> Math.max(1, m.pagination().contentSlots().size())).orElse(1);
        int index = confirm ? 1 : Math.min(page, Math.max(1, Math.ceilDiv(original.lines().size(), size)));
        menus().openMenuFromBack(player, menu, "main", index, context, new ArrayDeque<>())
                .thenAcceptAsync(result -> {
                    if (result == null || !result.success()) tell(player, "§cNão foi possível abrir a venda. Tente /shop.");
                }, player.server);
    }

    public CompletionStage<MenuDataResult> provide(ServerPlayer player, MenuContext context, PaginationRequest request) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (!(context.values().get("quote") instanceof InventorySale selected))
            return CompletableFuture.completedFuture(new MenuDataResult(rows, 0));
        var quote = (InventorySale)context.values().getOrDefault("original", selected);
        int from = (request.page() - 1) * request.itemsPerPage();
        for (int i = from; i < Math.min(quote.lines().size(), from + request.itemsPerPage()); i++) {
            var line = quote.lines().get(i);
            rows.add(Map.of("mark", selected.lines().contains(line) ? "[x]" : "[ ]", "product", line.product(), "icon", line.item(), "label", line.name(),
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
        if (!(c.context().values().get("original") instanceof InventorySale original)
                || !(c.context().values().get("snapshot") instanceof List<?> snapshot)) return;
        if (!player.containerMenu.getCarried().isEmpty()) {
            tell(player, "§eGuarde os itens no inventário e abra a venda novamente.");
            return;
        }
        var slots = player.getInventory().items;
        if (!original.equals(InventorySale.quote(player)) || snapshot.size() != slots.size()
                || java.util.stream.IntStream.range(0, slots.size()).anyMatch(i ->
                    !(snapshot.get(i) instanceof ItemStack stack) || !ItemStack.matches(stack, slots.get(i)))) {
            changed(player, page);
            return;
        }
        if (LIST.equals(c.menu().id())) {
            switch (action == null ? "" : action) {
                case "toggle" -> show(player, original.toggle(quote, c.param("product", String.class)), false, page, original);
                case "all" -> show(player, original, false, page, original);
                case "none" -> show(player, new InventorySale(List.of()), false, page, original);
                case "review" -> {
                    if (!quote.lines().isEmpty()) show(player, quote, true, page, original);
                }
            }
        } else if (CONFIRM.equals(c.menu().id()) && "cancel".equals(action)) {
            show(player, quote, false, page, original);
        } else if (CONFIRM.equals(c.menu().id()) && "confirm".equals(action) && !quote.lines().isEmpty()) {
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
                if (player.containerMenu == idle) reset(player, page);
            }, player.server);
        }
    }

    private static void changed(ServerPlayer player, int page) {
        tell(player, "§eA loja ou o inventário mudou. Seleção limpa. Revise os valores.");
        reset(player, page);
    }

    private static void reset(ServerPlayer player, int page) {
        show(player, new InventorySale(List.of()), false, page, InventorySale.quote(player));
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
