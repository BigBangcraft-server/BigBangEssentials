package com.pedrodalben.bigbangessentials.economy.gems.shop;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import com.pedrodalben.bigbangessentials.economy.gems.wings.WingBenefits;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemOperationFailure;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi;
import com.pedrodalben.bigbangessentials.economy.gems.domain.GemBalanceView;
import com.pedrodalben.bigbangessentials.economy.gems.domain.GemTransaction;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import java.util.function.Function;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static net.minecraft.ChatFormatting.*;

public final class GemShopMenu extends ChestMenu {
    private static final String BALANCE = "bigbangessentials.gems.balance";
    private static final String HISTORY = "bigbangessentials.gems.history";
    private static final Set<UUID> BUSY = ConcurrentHashMap.newKeySet();
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM HH:mm")
        .withZone(ZoneId.of("America/Sao_Paulo"));

    private static volatile Predicate<ServerPlayer> wingSupport = player -> false;

    private static volatile Predicate<ServerPlayer> fittingSupport = player -> false;

    private static volatile Predicate<ServerPlayer> wardrobeSupport = player -> false;

    public static void installWardrobeSupport(Predicate<ServerPlayer> support) {
        wardrobeSupport = Objects.requireNonNull(support);
    }

    private static boolean canShopWardrobe(ServerPlayer player) {
        return WardrobeOffers.enabled() && fittingSupport.test(player) && wardrobeSupport.test(player);
    }

    public static void installFittingSupport(Predicate<ServerPlayer> support) {
        fittingSupport = Objects.requireNonNull(support);
    }

    public static void installWingSupport(Predicate<ServerPlayer> support) {
        wingSupport = Objects.requireNonNull(support);
    }

    // Query the current connection on the server thread. Never cache the result by UUID.
    private static boolean requireWings(ServerPlayer player) {
        if (wingSupport.test(player)) return true;
        player.closeContainer();
        player.sendSystemMessage(text("Atualize o Big Minecraft Addons e reconecte para comprar asas.", YELLOW));
        return false;
    }

    private final ServerPlayer owner;
    private final Map<Integer, Runnable> clicks = new HashMap<>();

    private static Function<Panel,MenuProvider> presentation=panel -> panel;
    public static void installPresentation(Function<Panel,MenuProvider> adapter) {
        presentation=Objects.requireNonNull(adapter);
    }

    public record Panel(ServerPlayer owner, Component title, String page, Consumer<GemShopMenu> render)
            implements MenuProvider {
        @Override public Component getDisplayName() { return title; }
        @Override public GemShopMenu createMenu(int id, Inventory inventory, Player player) {
            return create(id,MenuType.GENERIC_9x6);
        }
        public GemShopMenu create(int id, MenuType<?> type) {
            var menu=new GemShopMenu(id,owner,type);
            render.accept(menu);
            return menu;
        }
    }

    public long actions() {
        long mask=0;
        for (int slot : clicks.keySet()) mask |= 1L<<slot;
        return mask;
    }

    // Optional, read-only presentation. The handler still owns every permitted action.
    private final CompoundTag gallery = new CompoundTag();
    public CompoundTag gallery() { return gallery.copy(); }

    private void galleryPage(String view, GemBalanceView balance) {
        gallery.putInt("version", 2);
        gallery.putString("view", view);
        gallery.putLong("available", balance.availableBalance());
        gallery.putLong("total", balance.totalBalance());
        gallery.putLong("held", balance.heldBalance());
    }

    private void wearableInfo(int slot, GemCatalog.Product product, boolean mine, boolean available) {
        var entry = new CompoundTag();
        entry.putString("id", product.id());
        entry.putLong("cost", product.price());
        entry.putBoolean("owned", mine);
        entry.putBoolean("available", available);
        entry.putString("detail", wearableDetail(product, mine || available));
        gallery.put("slot" + slot, entry);
    }

    private static String wearableDetail(GemCatalog.Product product, boolean accessible) {
        if (!accessible && product.category().equals("mochila")) return "Visual de mochila • Armazenamento indisponível";
        if ("head".equals(product.category())) {
            String skill = HeadSkillXp.SKILLS.get(product.id());
            int rate = HeadSkillXp.configuredRate(product.id());
            String kind = "salvage".equals(skill) || "smelting".equals(skill) ? "prática local" : "XP elegível";
            String benefit = accessible && rate > 0 ? " • +" + rate + "% de " + kind + " ao equipar" : "";
            return product.description() + " • " + skill + benefit;
        }
        return product.description();
    }

    private void wingInfo(int slot, GemCatalog.Product product, boolean mine) {
        var entry = new CompoundTag();
        entry.putString("id", product.id());
        entry.putLong("cost", product.price());
        entry.putBoolean("owned", mine);
        WingBenefits.publishedPreview(product.id()).ifPresent(preview -> {
            entry.putString("effect", preview.summary());
            WingBenefits.publishedBadge(product.id()).ifPresent(badge -> entry.putString("badge", badge));
            entry.putInt("cooldown", preview.cooldownSeconds());
        });
        gallery.put("slot" + slot, entry);
    }

    private void boostInfo(int slot, StoreOffers.Boost offer, StoreOffers.Config config) {
        var entry = new CompoundTag();
        entry.putString("id", offer.kind());
        entry.putString("area", offer.row().get(1));
        entry.putLong("cost", offer.price());
        entry.putString("reason", offer.blocker());
        entry.putLong("until", offer.minutes() > 0 ? Long.parseLong(offer.row().get(2)) : 0);
        entry.putString("scope", offer.row().get(4));
        entry.putString("rate", offer.row().get(5));
        entry.putString("limits", offer.row().get(6));
        entry.putString("duration", offer.row().get(7));
        if (offer.combo()) {
            entry.putString("shiny", offer.row().get(8));
            if (config.regional() > 0 && config.shiny() > 0) {
                entry.putInt("regionalCost", config.regional());
                entry.putInt("shinyCost", config.shiny());
            }
        }
        gallery.put("slot" + slot, entry);
    }

    private long highlights;
    public long highlights() { return highlights; }

    private GemShopMenu(int id, ServerPlayer player,MenuType<?> type) {
        super(type, id, player.getInventory(), new SimpleContainer(54), 6);
        owner = player;
    }

    public static int open(ServerPlayer player, boolean wings) {
        return request(player, wings ? "asas" : null, null, 0);
    }

    // One outstanding request per player. A committed purchase survives disconnects.
    private static int request(ServerPlayer player, String category, GemCatalog.Product quote, int historyPage) {
        if (!GemsApi.salesEnabled()) {
            player.sendSystemMessage(text("Loja de gemas fechada. Confira sua coleção em /asas.", YELLOW));
            return 0;
        }
        UUID uuid = player.getUUID();
        var server = player.server;
        var prior = player.containerMenu;
        var manager = GemsManager.getInstance();
        if (!PermissionAPI.hasPermission(uuid, BALANCE)
                || historyPage > 0 && !PermissionAPI.hasPermission(uuid, HISTORY)) {
            player.sendSystemMessage(text("Sem permissão para esta tela.", RED));
            return 0;
        }
        if (quote != null && GemsApi.isWing(quote.id()) && !requireWings(player)) return 0;
        boolean wardrobe = canShopWardrobe(player);
        boolean wearable = quote != null && Wardrobe.reserved(quote.category(), quote.id());
        if (wearable && !wardrobe) {
            player.sendSystemMessage(text("Coleção indisponível. Nenhuma gema usada.", YELLOW));
            return 0;
        }
        if (!BUSY.add(uuid)) return 0;
        CompletableFuture.supplyAsync(() -> {
            try {
                if (!manager.shopAvailable()) throw new IllegalStateException("Gemas desativadas");
                var base = GemCatalog.load(icon -> item(icon) != Items.AIR).storefront();
                var catalog = wardrobe ? WardrobeOffers.append(base) : base;
                String notice = null;
                if (quote != null) {
                    if (!catalog.products().contains(quote) || GemsApi.isWing(quote.id()) && quote.price()!=50) notice = "Oferta alterada. Confira os novos valores.";
                    else if (manager.entitlements(uuid).contains(quote.id())) notice = "Já está na sua coleção.";
                    else {
                        // Catalog and ledger reads may outlive the connection or the open confirmation.
                        if ((wearable || GemsApi.isWing(quote.id())) && !server.submit(() ->
                                server.getPlayerList().getPlayer(uuid) == player && player.containerMenu == prior
                                && PermissionAPI.hasPermission(uuid, BALANCE)
                                && (wearable ? canShopWardrobe(player) : requireWings(player)))
                                .orTimeout(5, TimeUnit.SECONDS).join()) return null;
                        var result = wearable ? GemShop.purchaseWearable(manager, uuid, quote)
                                : GemShop.purchase(manager, uuid, catalog, quote, UUID.randomUUID().toString());
                        notice = result.success() ? "Na sua coleção • " + quote.name()
                            : result.failure() == GemOperationFailure.IDEMPOTENCY_CONFLICT
                            && manager.entitlements(uuid).contains(quote.id()) ? "Já está na sua coleção."
                            : result.failure() == GemOperationFailure.INSUFFICIENT_AVAILABLE_BALANCE
                            ? "Saldo disponível insuficiente." : "Confira o histórico antes de tentar novamente.";
                    }
                }
                return new View(catalog, StoreOffers.load(), manager.getBalanceView(uuid), manager.entitlements(uuid),
                    historyPage > 0 ? manager.getHistory(uuid, historyPage, 21) : List.of(), notice);
            } catch (Exception ex) {
                throw new java.util.concurrent.CompletionException(ex);
            }
        }).whenComplete((view, error) -> {
            BUSY.remove(uuid);
            if (error != null) LoggerFactory.getLogger(GemShopMenu.class).error("Falha na loja de gemas", error);
            server.execute(() -> {
                if (server.getPlayerList().getPlayer(uuid) != player || player.containerMenu != prior
                        || !PermissionAPI.hasPermission(uuid, BALANCE)) return;
                if (error != null) {
                    player.closeContainer();
                    player.sendSystemMessage(text("Loja indisponível. Confira /gems history.", RED));
                    return;
                }
                if (view == null) return;
                if (view.notice != null) player.sendSystemMessage(text(view.notice, AQUA));
                if (historyPage > 0) {
                    if (PermissionAPI.hasPermission(uuid, HISTORY)) view.history(player, historyPage);
                } else if (category == null) view.home(player);
                else if ("safari".equals(category)) view.safari(player);
                else view.category(player, category, quote == null ? null : quote.id());
            });
        });
        return 1;
    }

    private record View(GemCatalog catalog, StoreOffers.Config config, GemBalanceView balance, Set<String> owned,
                        List<GemTransaction> transactions, String notice) {
        private void screen(ServerPlayer player, String page, String title, Consumer<GemShopMenu> render) {
            var panel=new Panel(player,Component.literal("✦ " + balance.availableBalance() + "  ›  " + title),page,menu -> {
                if (menu.getType()==MenuType.GENERIC_9x6) for (int i = 0; i < 9; i++) {
                    menu.put(i, i%4==0 ? Items.PURPLE_STAINED_GLASS_PANE : Items.CYAN_STAINED_GLASS_PANE, " ", DARK_AQUA, null);
                    menu.put(i + 45, Items.BLACK_STAINED_GLASS_PANE, " ", GRAY, null);
                }
                menu.put(4, Items.DIAMOND, balance.availableBalance() + " gemas disponíveis", AQUA, null,
                    "Total • " + balance.totalBalance(), "Reservado • " + balance.heldBalance());
                menu.glow(4);
                menu.put(45, Items.ARROW, "Início", YELLOW, () -> open(player, false));
                menu.put(53, Items.BARRIER, "Fechar", RED, player::closeContainer);
                render.accept(menu);
            });
            player.openMenu(presentation.apply(panel));
        }

        private boolean pixAvailable() {
            if (!config.checkout()) return false;
            if (EasyVipWallet.enabled()) {
                try { return Boolean.TRUE.equals(easyVip().getMethod("available").invoke(null)); }
                catch (ReflectiveOperationException | LinkageError unavailable) { return false; }
            }
            var method=pixMethod();
            if (method==null) return false;
            try { return Boolean.TRUE.equals(method.getDeclaringClass().getMethod("available").invoke(null)); }
            catch (ReflectiveOperationException | LinkageError unavailable) { return false; }
        }

        void home(ServerPlayer player) {
            screen(player,"home", "BigMon • Gemas", menu -> {
                menu.galleryPage("home", balance);
                boolean preview = pixAvailable();
                menu.gallery.putBoolean("pixPreview", preview && !EasyVipWallet.enabled());
                menu.gallery.putBoolean("easyVipCheckout",preview && EasyVipWallet.enabled());
                menu.gallery.putInt("count", (int) owned.stream().filter(GemsApi::isWing).count());
                menu.put(20, Items.ELYTRA, "Asas • 50 gemas", AQUA, () -> category(player,"asas"),
                        "15 estilos permanentes", "Só você • Escolha uma asa");
                menu.put(22, Items.AMETHYST_CLUSTER, "Safári • Boosters", LIGHT_PURPLE, () -> safari(player),
                        "Pokémon regionais, shiny e combos", "Use suas gemas • Efeitos individuais");
                menu.put(24, Items.GOLD_INGOT, "Comprar gemas", GOLD, () -> packages(player),
                        preview ? (EasyVipWallet.enabled()?"Comprar pelo EasyVIP":"Simular Pix e consultar pedido") : "Prévia • Pix indisponível",
                        "Pagamento separado do seu saldo");
                if (preview) menu.glow(24);
                menu.put(38, Items.CHEST, "Todas as categorias", AQUA, () -> categories(player));
                menu.put(40, Items.FEATHER, "Minhas asas", GREEN, menu::collection, "Abrir coleção • /asas");
                if (fittingSupport.test(player))
                    menu.put(41, Items.ARMOR_STAND, "Provador grátis", AQUA, menu::fitting,
                        "Cabeça, mochilas e efeitos", "Provar não gasta gemas");
                if (PermissionAPI.hasPermission(player.getUUID(), HISTORY))
                    menu.put(42, Items.WRITABLE_BOOK, "Histórico de gemas", YELLOW, () -> request(player,null,null,1));
            });
        }

        void packages(ServerPlayer player) {
            boolean available=pixAvailable();
            screen(player,"packages", "Comprar gemas",menu -> {
                if (config.packs().isEmpty()) menu.put(22, Items.BARRIER,"Pacotes indisponíveis",GRAY,null);
                int slot=20;
                for (var pack : config.packs()) {
                    menu.put(slot++,Items.DIAMOND,pack.gems()+" gemas • "+pack.price(), GOLD,available ? () -> menu.checkout(pack) : null,
                            "Pagamento em reais • Pix","Seu saldo de gemas não será usado",
                            available ? (EasyVipWallet.enabled()?"Revisar no EasyVIP":"Simulação • Sem cobrança real") : "Prévia • Compra desativada");
                }
                menu.put(40,Items.CLOCK,"Pacotes e status do pedido",AQUA,available ? () -> menu.checkout(null) : null,
                        available ? "Abrir painel Pix • Sem débito de gemas" : "Painel Pix desativado");
            });
        }

        void safari(ServerPlayer player) {
            var offers=StoreOffers.offers(player.getUUID(),config);
            screen(player,"safari", "Safári",menu -> {
                menu.galleryPage("safari", balance);
                if (offers.isEmpty()) menu.put(22,Items.BARRIER,"Safári indisponível",GRAY,null);
                int region=0, combo=0;
                for (var offer:offers) {
                    int index=offer.combo() ? 28+combo++ : offer.kind().equals("shiny") ? 25 : 10+region++;
                    boolean ready=offer.blocker().isEmpty();
                    menu.put(index,boostIcon(offer),offer.title(),offer.minutes()>0 ? GREEN :
                            ready ? offer.combo() ? GOLD : AQUA : GRAY,
                            ready ? () -> reviewBoost(player,offer) : null,offer.lines());
                    menu.boostModel(index,offer);
                    menu.boostInfo(index, offer, config);
                    if (offer.minutes()>0) {
                        var tag=new net.minecraft.nbt.CompoundTag();
                        tag.putLong("bma_deadline_ms",Long.parseLong(offer.row().get(2)));
                        menu.getContainer().getItem(index).set(DataComponents.CUSTOM_DATA,
                                net.minecraft.world.item.component.CustomData.of(tag));
                    }
                    if (offer.minutes()>0 || offer.combo() && ready) menu.glow(index);
                }
                if (menu.getType()==MenuType.GENERIC_9x6) menu.put(19,Items.COMPASS,"↑ Pokémon por região",AQUA,null,"Escolha uma região aberta");
                if (menu.getType()==MenuType.GENERIC_9x6) menu.put(21,Items.NETHER_STAR,"↓ Combos",GOLD,null,"Regional + shiny ao mesmo tempo");
                menu.put(43,Items.CLOCK,"Atualizar efeitos",AQUA,() -> request(player,"safari",null,0),
                        "Consulte o tempo restante");
            });
        }

        void reviewBoost(ServerPlayer player, StoreOffers.Boost offer) {
            screen(player,"confirm", "Ativar agora?",menu -> {
                menu.put(22,boostIcon(offer),offer.title(),AQUA,null,offer.lines());
                menu.boostModel(22,offer);
                menu.galleryPage("boost_confirm", balance);
                menu.boostInfo(22, offer, config);
                menu.put(30,Items.RED_CONCRETE,"Cancelar",RED,() -> safari(player));
                long left=balance.availableBalance()-offer.price();
                if (left<0) menu.put(32,Items.GRAY_CONCRETE,"Saldo insuficiente",RED,null,"Faltam "+(-left)+" gemas");
                else menu.put(32,Items.LIME_CONCRETE,"Trocar "+offer.price()+" gemas",GREEN,
                        () -> menu.redeem(offer),"Saldo após a troca • "+left,"Ativa agora • Sem ingresso",offer.title(),offer.row().get(7));
            });
        }

        void categories(ServerPlayer player) {
            screen(player,"categories", "Usar gemas", menu -> {
                if (catalog.categories().stream().map(GemCatalog.Category::id).toList()
                        .equals(List.of("asas", "head", "mochila", "effects"))) {
                    menu.galleryPage("categories", balance);
                }
                menu.put(40,Items.AMETHYST_CLUSTER,"Safári",LIGHT_PURPLE,() -> safari(player));
                int i = 0;
                for (var c : catalog.categories())
                    menu.put(catalog.categories().size() == 1 ? 22 : slot(i++), item(c.icon()), c.name(), GREEN, () -> category(player, c.id()), "mochila".equals(c.id()) && !Wardrobe.bagsAvailable()
                            ? "25 gemas cada • Apenas prévia" : c.description());
            });
        }

        void category(ServerPlayer player, String id) {
            category(player, id, null);
        }

        void category(ServerPlayer player, String id, String anchor) {
            category(player, id, anchor, false);
        }

        void category(ServerPlayer player, String id, String anchor, boolean previous) {
            var group = catalog.categories().stream().filter(c -> id.equals(c.id())).findFirst();
            if (group.isEmpty()) { categories(player); return; }
            var pages = catalog.pages(id);
            int page = GemCatalog.pageOf(pages, anchor);
            var groupProducts = pages.get(page);
            if (groupProducts.stream().allMatch(p -> GemsApi.isWing(p.id())) && !requireWings(player)) return;
            String suffix = pages.size() == 1 ? "" : " • " + (page + 1) + "/" + pages.size();
            screen(player,"products", group.get().name() + suffix, menu -> {
                if (pages.size() == 1 && groupProducts.size() == 15
                        && groupProducts.stream().allMatch(p -> GemsApi.isWing(p.id())
                            && (p.price() == 50 || owned.contains(p.id())))) {
                    menu.galleryPage("wings", balance);
                }
                if (Wardrobe.reserved(id, "")) {
                    menu.galleryPage("wardrobe", balance);
                    menu.gallery.putString("category", id);
                    menu.gallery.putInt("page", page);
                    menu.gallery.putInt("totalItems", pages.stream().mapToInt(List::size).sum());
                    menu.gallery.putBoolean("lastPage", previous);
                }
                if (pages.size() > 1) {
                    menu.put(40, Items.SPYGLASS, "Buscar por nome • A–Z", AQUA,
                        () -> index(player, group.get(), pages, page), "Veja os nomes de cada página");
                    if (page > 0) menu.put(48, Items.ARROW, "Anterior • " + page, YELLOW,
                        () -> category(player, id, pages.get(page - 1).getFirst().id(), true));
                    if (page + 1 < pages.size()) menu.put(50, Items.ARROW, "Próxima • " + (page + 2), YELLOW,
                        () -> category(player, id, pages.get(page + 1).getFirst().id()));
                }
                int i = 0;
                for (var p : groupProducts) {
                    boolean mine = owned.contains(p.id());
                    int index = groupProducts.size() == 15 ? 11 + 9 * (i / 5) + i % 5 : slot(i);
                    i++;
                    if (!mine && GemsApi.isWing(p.id()) && p.price()!=50) {
                        menu.put(index,Items.BARRIER,p.name(),RED,null,"Preço em revisão");
                        continue;
                    }
                    if (!mine && GemsApi.isWing(p.id()) && !wingSupport.test(player)) {
                        menu.put(index, Items.BARRIER, p.name(), RED, null, "Atualize o Big Minecraft Addons para comprar asas.");
                        continue;
                    }
                    boolean cosmetic = Wardrobe.reserved(id, p.id());
                    boolean available = !cosmetic || WardrobeOffers.approved(p);
                    Runnable action = mine || !available ? null : () -> confirm(player, p);
                    if (cosmetic) menu.wearableInfo(index, p, mine, available);
                    if (mine && cosmetic) action = menu::fitting;
                    String status = !mine && !available ? p.price() + " gemas • Compra indisponível" : !mine ? p.price() + " gemas • Ver detalhes"
                        : cosmetic ? "✓ Na coleção • Equipar no provador" : "✓ Na coleção • "+p.price()+" gemas";
                    menu.put(index, GemsApi.isWing(p.id()) ? Items.CLAY_BALL : item(p.icon()), p.name(), mine ? GREEN : AQUA,
                        action, status, WingBenefits.publishedPreview(p.id())
                            .map(effect -> effect.summary() + (effect.cooldownSeconds() > 0
                                ? " • intervalo " + effect.cooldownSeconds() + " s" : "") + " • " + p.description())
                            .orElse(wearableDetail(p, mine || available)));
                    menu.wingModel(index,p);
                    if (GemsApi.isWing(p.id())) menu.wingInfo(index, p, mine);
                    if (mine) menu.glow(index);
                }
                menu.put(45, Items.ARROW, "Categorias", YELLOW, () -> categories(player));
                if (Wardrobe.reserved(id, "") && fittingSupport.test(player))
                    menu.put(49, Items.ARMOR_STAND, "Provador grátis", AQUA, menu::fitting,
                        "Veja os modelos e equipe os seus", "Provar não gasta gemas");
                else menu.put(49, Items.ELYTRA, "Minhas asas", AQUA, menu::collection);
            });
        }

        private void index(ServerPlayer player, GemCatalog.Category group,
                           List<List<GemCatalog.Product>> pages, int origin) {
            screen(player, "products", group.name() + " • A–Z", menu -> {
                menu.put(45, Items.ARROW, "Voltar", YELLOW,
                    () -> category(player, group.id(), pages.get(origin).getFirst().id()));
                int i = 0;
                for (int n = 0; n < pages.size(); n++) {
                    var items = pages.get(n);
                    for (int start = 0; start < items.size(); start += 3) {
                        var names = items.subList(start, Math.min(start + 3, items.size()));
                        menu.put(slot(i++), Items.BOOK, "Abrir página " + (n + 1), AQUA,
                            () -> category(player, group.id(), names.getFirst().id()),
                            names.stream().map(GemCatalog.Product::name).toArray(String[]::new));
                    }
                }
            });
        }

        void confirm(ServerPlayer player, GemCatalog.Product p) {
            boolean wearable = Wardrobe.reserved(p.category(), p.id());
            if (wearable && (!canShopWardrobe(player) || !WardrobeOffers.approved(p))) {
                request(player, p.category(), null, 0);
                return;
            }
            if (GemsApi.isWing(p.id()) && !requireWings(player)) return;
            screen(player,"confirm", "Usar " + p.price() + " gemas?", menu -> {
                String requirement = GemsApi.isWing(p.id()) ? "Requer o Addons atualizado" : "Compra permanente";
                menu.put(22, GemsApi.isWing(p.id()) ? Items.CLAY_BALL : item(p.icon()), p.name(), AQUA, null, WingBenefits.storefront(p.id(), wearableDetail(p, true)), requirement,
                    "Custo • " + p.price() + " gemas");
                menu.wingModel(22,p);
                if (wearable) {
                    menu.galleryPage("wardrobe_confirm", balance);
                    menu.gallery.putString("category", p.category());
                    menu.wearableInfo(22, p, false, true);
                }
                if (GemsApi.isWing(p.id())) {
                    menu.galleryPage("wing_confirm", balance);
                    menu.wingInfo(22, p, false);
                }
                Runnable back = () -> category(player, p.category(), p.id());
                menu.put(45, Items.ARROW, "Voltar", YELLOW, back);
                menu.put(30, Items.RED_CONCRETE, "Cancelar", RED, back);
                long remaining = balance.availableBalance() - p.price();
                if (remaining >= 0)
                    menu.put(32, Items.LIME_CONCRETE, "Confirmar por " + p.price() + " gemas", GREEN,
                        () -> request(player, p.category(), p, 0), p.name(), requirement, "Saldo após a compra • " + remaining);
                else menu.put(32, Items.GRAY_CONCRETE, "Saldo insuficiente", RED, null, "Faltam " + -remaining + " gemas");
            });
        }

        void history(ServerPlayer player, int page) {
            screen(player,"history", "Histórico • " + page, menu -> {
                int i = 0;
                for (var tx : transactions) {
                    long delta = tx.balanceAfter() - tx.balanceBefore();
                    String label = "gemshop".equals(tx.source()) ? tx.purpose() : switch (String.valueOf(tx.source())) {
                        case "event" -> "Evento";
                        case "webstore" -> "Loja";
                        case "easyvip" -> "Compra pelo EasyVIP";
                        case "pix_sandbox" -> "Pix • Simulação";
                        default -> "Movimentação";
                    };
                    menu.put(slot(i++), Items.PAPER, label + " • " + (delta > 0 ? "+" : "") + delta,
                        delta > 0 ? GREEN : delta < 0 ? GOLD : GRAY, null, DATE.format(Instant.ofEpochMilli(tx.timestamp())),
                        "Saldo • " + tx.balanceAfter(), "Reservado • " + tx.heldAfter(),
                        "Recibo #" + tx.transactionId().toString().substring(0,12));
                }
                if (i == 0) menu.put(22, Items.BOOK, "Nenhuma movimentação", GRAY, null);
                if (page > 1) menu.put(48, Items.ARROW, "Anterior", YELLOW, () -> request(player, null, null, page-1));
                if (i == 21 && page < 1000) menu.put(50, Items.ARROW, "Próxima", YELLOW, () -> request(player, null, null, page+1));
            });
        }
    }

    private static int slot(int i) { return 10 + 9 * (i / 7) + i % 7; }
    private static Item item(String icon) { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(icon)); }
    private static Component text(String s, ChatFormatting color) {
        return Component.literal(s).withStyle(color).withStyle(style -> style.withItalic(false));
    }

    private static java.lang.reflect.Method pixMethod() {
        try {
            return Class.forName("com.pedrodalben.bigbangessentials.economy.gems.pix.GemPixMenu",false,
                    GemShopMenu.class.getClassLoader()).getMethod("open",ServerPlayer.class);
        } catch (ReflectiveOperationException | LinkageError absent) {
            return null;
        }
    }

    private static Class<?> easyVip() throws ClassNotFoundException {
        return Class.forName("br.com.pedrodalben.easyvip.webstore.GemOrders");
    }

    private void checkout(StoreOffers.Pack quote) {
        if (EasyVipWallet.enabled()) {
            try {
                if (GemsApi.salesEnabled() && PermissionAPI.hasPermission(owner.getUUID(),BALANCE)
                        && Boolean.TRUE.equals(easyVip().getMethod("open",ServerPlayer.class,int.class,int.class)
                        .invoke(null,owner,quote==null?0:quote.gems(),quote==null?0:quote.cents()))) return;
            } catch (ReflectiveOperationException | LinkageError ignored) {}
            owner.sendSystemMessage(text("Compra pelo EasyVIP indisponível.",YELLOW));
            return;
        }
        try {
            var open=pixMethod();
            if (open!=null && Boolean.getBoolean("bigbangessentials.gems.pixSandbox") && GemsApi.salesEnabled()) {
                if (quote==null) open.invoke(null,owner);
                else open.getDeclaringClass().getMethod("open",ServerPlayer.class,String.class,int.class,int.class)
                        .invoke(null,owner,quote.id(),quote.gems(),quote.cents());
                if (owner.containerMenu!=this) return;
            }
        } catch (ReflectiveOperationException | LinkageError error) {
            LoggerFactory.getLogger(GemShopMenu.class).warn("Painel Pix indisponível",error);
        }
        owner.sendSystemMessage(text("Painel Pix indisponível.",YELLOW));
    }

    private void redeem(StoreOffers.Boost offer) {
        UUID id=owner.getUUID();
        if (!BUSY.add(id)) return;
        var server=owner.server;
        CompletableFuture.supplyAsync(StoreOffers::load).thenComposeAsync(config -> {
            if (server.getPlayerList().getPlayer(id)!=owner || owner.containerMenu!=this
                    || !PermissionAPI.hasPermission(id,BALANCE) || !GemsApi.salesEnabled())
                return CompletableFuture.completedFuture(false);
            return StoreOffers.purchase(id,offer,config);
        },server).whenCompleteAsync((paid,error) -> {
            BUSY.remove(id);
            if (error!=null) LoggerFactory.getLogger(GemShopMenu.class).error("Verificar pedido de booster {}",id,error);
            if (server.getPlayerList().getPlayer(id)!=owner) return;
            owner.sendSystemMessage(text(error!=null ? "Confira seus efeitos e o histórico antes de tentar novamente."
                    : paid ? "Ativado • "+offer.title() : "Troca recusada. Confira saldo, região e efeitos.",
                    Boolean.TRUE.equals(paid) ? AQUA : YELLOW));
            if (owner.containerMenu==this) request(owner,"safari",null,0);
        },server);
    }

    private static final List<String> REGIONS=List.of("floresta","deserto","oceano","vale","ruinas","draconico");

    private static Item boostIcon(StoreOffers.Boost offer) {
        return offer.kind().equals("shiny") ? Items.NETHER_STAR : Items.CLAY_BALL;
    }

    private void boostModel(int slot, StoreOffers.Boost offer) {
        int n=REGIONS.indexOf(offer.kind().replace("combo_",""));
        if (n>=0) model(slot,731201+n);
    }

    private void model(int slot,int number) {
        getContainer().getItem(slot).set(DataComponents.CUSTOM_MODEL_DATA,
                new net.minecraft.world.item.component.CustomModelData(number));
    }

    private void glow(int slot) {
        highlights |= 1L<<slot;
        getContainer().getItem(slot).set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
    }

    private void wingModel(int slot,GemCatalog.Product product) {
        if (GemsApi.isWing(product.id())) model(slot,731300+Integer.parseInt(product.id().substring(5)));
    }

    private void fitting() {
        if (!fittingSupport.test(owner)) return;
        owner.closeContainer();
        owner.server.getCommands().performPrefixedCommand(owner.createCommandSourceStack(), "bmcprovador");
    }

    private void collection() {
        owner.closeContainer();
        var commands = owner.server.getCommands();
        if (commands.getDispatcher().getRoot().getChild("asas") == null) {
            owner.sendSystemMessage(text("A coleção de asas está indisponível neste servidor.", YELLOW));
            return;
        }
        commands.performPrefixedCommand(owner.createCommandSourceStack(), "asas");
    }

    private void put(int slot, Item icon, String name, ChatFormatting color, Runnable click, String... lines) {
        ItemStack stack = new ItemStack(icon);
        stack.set(DataComponents.CUSTOM_NAME, text(name, color));
        stack.set(DataComponents.LORE, new ItemLore(Arrays.stream(lines).map(l -> text(l, l.contains("gemas") ? AQUA : l.startsWith("Ativo") ? GREEN : GRAY)).toList()));
        if (name.isBlank()) stack.set(DataComponents.HIDE_TOOLTIP, net.minecraft.util.Unit.INSTANCE);
        getContainer().setItem(slot, stack);
        if (click != null) clicks.put(slot, click);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (owner != player || owner.containerMenu != this || BUSY.contains(owner.getUUID())) return;
        if (type == ClickType.PICKUP && button == 0 && getCarried().isEmpty()
                && clicks.containsKey(slot) && PermissionAPI.hasPermission(owner.getUUID(), BALANCE))
            clicks.get(slot).run();
        if (owner.containerMenu == this) sendAllDataToRemote();
    }
}
