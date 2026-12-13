package com.pedrodalben.bigbangessentials.fabric.bank;

import com.pedrodalben.bigbangessentials.crates.menu.AbstractCrateMenu;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.Consumer;

final class BankMenus extends AbstractCrateMenu {
    private BankMenus(int id, Inventory inventory, ServerPlayer player) {
        super(MenuType.GENERIC_9x3, id, inventory, player, 3);
    }

    private static void show(ServerPlayer player, String title, Consumer<BankMenus> configure) {
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> {
            var menu = new BankMenus(id, inventory, player);
            configure.accept(menu);
            return menu;
        }, Component.literal(title)));
    }

    @Override
    public boolean stillValid(Player viewer) {
        return viewer == player && FabricBank.allowed(player, FabricBank.USE);
    }

    @Override
    public void clicked(int slot, int button, ClickType click, Player viewer) {
        if (viewer != player || player.containerMenu != this || !stillValid(viewer)) return;
        var action = clickHandlers.get(slot);
        if (click == ClickType.PICKUP && button == 0 && action != null) action.accept(player);
        if (player.containerMenu == this) sendAllDataToRemote();
    }

    static void home(FabricBank bank, ServerPlayer player, BankPolicy policy, BankLedger.Account info,
                     String balance, boolean canTrade) {
        show(player, "Banco · CobbleDollars → coins", menu -> {
            menu.icon(10, Items.GOLD_INGOT, "§6Cotação", "1 CobbleDollar → " + policy.rate().toPlainString() + " coins",
                    "Saldo em CobbleDollars: " + balance,
                    "Limite restante hoje: " + Math.max(0, policy.daily() - info.used()) + " CD (São Paulo)");
            menu.button(16, Items.WRITABLE_BOOK, "§bHistórico de trocas", p -> bank.history(p, 0));
            if (info.pending() != null) {
                var pending = info.pending();
                menu.button(13, Items.PAPER, "§e" + pending.state().label, p -> receipt(bank, p, pending),
                        "Recibo: " + pending.id());
            } else if (canTrade) {
                menu.button(13, Items.EMERALD, "§aEscolher valor", p -> amount(bank, p, policy, policy.minimum()),
                        "De " + policy.minimum() + " a " + policy.maximum() + " CobbleDollars");
            } else {
                menu.icon(13, Items.BARRIER, "§cCâmbio indisponível");
            }
        });
    }

    private static void amount(FabricBank bank, ServerPlayer player, BankPolicy policy, long amount) {
        show(player, "Banco · Escolher valor", menu -> {
            menu.icon(4, Items.GOLD_NUGGET, "§6" + amount + " CobbleDollars");
            adjust(menu, 9, bank, policy, amount, -10);
            adjust(menu, 11, bank, policy, amount, -1);
            adjust(menu, 15, bank, policy, amount, 1);
            adjust(menu, 17, bank, policy, amount, 10);
            menu.button(13, Items.EMERALD, "§aVer cotação do valor", p -> bank.quote(p, amount));
            menu.button(18, Items.ARROW, "Voltar ao banco", bank::open);
            menu.button(22, Items.NAME_TAG, "Digitar valor", p -> {
                p.closeContainer();
                p.sendSystemMessage(Component.literal("Clique para digitar /banco trocar <valor>")
                        .withStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/banco trocar "))));
            }, "Use /banco trocar <valor>");
        });
    }

    private static void adjust(BankMenus menu, int slot, FabricBank bank, BankPolicy policy, long amount, int step) {
        long available = step > 0 ? policy.maximum() - amount : amount - policy.minimum();
        if (available == 0) return;
        long delta = step > 0 ? Math.min(available, step) : -Math.min(available, -step);
        String label = (delta > 0 ? "+" : "") + delta + " CD";
        menu.button(slot, step > 0 ? Items.LIME_DYE : Items.RED_DYE, label, p -> amount(bank, p, policy, amount + delta));
    }

    static void quote(FabricBank bank, ServerPlayer player, BankPolicy.Quote quote) {
        show(player, "Banco · Confirmar câmbio", menu -> {
            menu.icon(13, Items.PAPER, "§6Cotação", "Débito: " + quote.amount() + " CobbleDollars",
                    "Crédito: " + quote.coins().toPlainString() + " coins",
                    "Cotação: " + quote.rate().toPlainString() + " coins por CD",
                    "Válida por até " + BankPolicy.QUOTE_LIFETIME_SECONDS + " segundos");
            menu.button(11, Items.BARRIER, "§cCancelar", bank::open);
            menu.button(15, Items.LIME_DYE, "§aConfirmar troca", p -> {
                menu.clickHandlers.remove(15);
                menu.button(11, Items.ARROW, "Voltar ao banco", bank::open);
                menu.icon(15, Items.CLOCK, "Aguardando confirmação");
                bank.confirm(p, quote, menu);
            });
        });
    }

    static void receipt(FabricBank bank, ServerPlayer player, BankLedger.Entry entry) {
        show(player, "Banco · Recibo", menu -> {
            menu.icon(13, Items.PAPER, "§6" + entry.state().label,
                    "CobbleDollars: " + entry.amount(), "Coins: " + entry.coins().toPlainString(),
                    "Dia de confirmação: " + entry.day(), "Recibo: " + entry.id(),
                    entry.state() == BankLedger.State.COMPLETED ? "Lançamento de coins: " + entry.receipt() : "",
                    entry.detail());
            menu.button(16, Items.NAME_TAG, "§bCopiar número do recibo", p -> p.sendSystemMessage(
                    Component.literal(entry.id().toString()).withStyle(Style.EMPTY.withClickEvent(
                            new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, entry.id().toString())))));
            menu.button(18, Items.ARROW, "Voltar ao banco", bank::open);
            menu.button(22, Items.WRITABLE_BOOK, "Histórico", p -> bank.history(p, 0));
        });
    }

    static void history(FabricBank bank, ServerPlayer player, List<BankLedger.Entry> entries, int page) {
        show(player, "Banco · Histórico · " + (page + 1), menu -> {
            for (int i = 0; i < Math.min(18, entries.size()); i++) {
                var entry = entries.get(i);
                menu.button(i, Items.PAPER, entry.state().label, p -> receipt(bank, p, entry),
                        entry.day() + " · " + entry.amount() + " CD → " + entry.coins().toPlainString() + " coins",
                        "Recibo: " + entry.id());
            }
            if (entries.isEmpty()) menu.icon(4, Items.BOOK, "Sem trocas nesta página");
            if (page > 0) menu.button(18, Items.ARROW, "Página anterior", p -> bank.history(p, page - 1));
            menu.button(22, Items.OAK_DOOR, "Voltar ao banco", bank::open);
            if (entries.size() > 18) menu.button(26, Items.ARROW, "Próxima página", p -> bank.history(p, page + 1));
        });
    }

    private void icon(int slot, Item item, String name, String... lore) {
        setItem(slot, createItem(item.getDefaultInstance(), name, lore));
    }

    private void button(int slot, Item item, String name, Consumer<ServerPlayer> action, String... lore) {
        setItem(slot, createItem(item.getDefaultInstance(), name, lore), action);
    }
}
