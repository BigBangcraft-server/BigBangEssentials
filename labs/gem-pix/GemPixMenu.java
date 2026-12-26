package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import com.pedrodalben.bigbangessentials.economy.gems.service.DatabaseGemsService;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import java.util.*;
import java.util.concurrent.*;

/** Prepared for the cash storefront. Only installed in an isolated test server. */
public final class GemPixMenu extends ChestMenu {
    record Context(Pix pix, Executor worker) {}
    private static volatile Context context;
    static void installSandbox(Context next) { context=next; }

    static Pix.Ledger wallet(DatabaseGemsService isolated) {
        return request -> {
            var result=isolated.credit(request);
            if (!result.success()) {
                // Retrying a persisted refusal under the same key cannot change its outcome.
                switch (result.failure()) {
                    case MAX_BALANCE_EXCEEDED, OVERFLOW, IDEMPOTENCY_CONFLICT -> throw new Pix.CreditRefused();
                    default -> throw new IllegalStateException("crédito pendente");
                }
            }
            return result.transactionId();
        };
    }

    private final ServerPlayer owner;
    private final Map<Integer,Runnable> actions=new HashMap<>();
    private boolean busy;
    private Pix.Pack selected;
    private int receiptIndex=-1;

    private GemPixMenu(int id, ServerPlayer owner) {
        super(MenuType.GENERIC_9x3,id,owner.getInventory(),new SimpleContainer(27),3);
        this.owner=owner;
    }

    public static boolean available() { return context!=null; }

    public static void open(ServerPlayer player) { open(player,null,0,0); }

    public static void open(ServerPlayer player,String sku,int gems,int cents) {
        Context ctx=context;
        if (ctx==null || !allowed(player)) return;
        player.openMenu(new SimpleMenuProvider((id,inv,p)->{
            var menu=new GemPixMenu(id,player);
            menu.button(13,Items.CLOCK,"Consultando pedidos…",null);
            return menu;
        },Component.literal("Gemas • Simulação Pix")));
        if (player.containerMenu instanceof GemPixMenu menu && menu.owner==player) {
            if (sku!=null) menu.selected=ctx.pix.packs.stream().filter(pack->pack.sku().equals(sku)
                && pack.gems()==gems && pack.cents()==cents).findFirst().orElse(null);
            UUID buyer=player.getUUID();
            menu.load(ctx,()->{
                var last=ctx.pix.latest(buyer);
                if (last==null) return null;
                var state=ctx.pix.refresh(buyer,last.id(),false);
                return sku!=null && Set.of("DONE","CLOSED").contains(state.ticket().state()) ? null : state;
            });
        }
    }

    private static boolean allowed(ServerPlayer p) {
        return PermissionAPI.hasPermission(p.getUUID(),"bigbangessentials.gems.balance");
    }

    private void clear() { actions.clear(); getContainer().clearContent(); }
    private void button(int slot,Item item,String name,Runnable action) {
        var stack=new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME,Component.literal(name));
        getContainer().setItem(slot,stack);
        if (action!=null) actions.put(slot,action);
    }

    private void catalog(Context ctx) {
        clear();
        if (selected!=null) {
            var pack=selected;
            selected=null;
            confirm(ctx,pack);
            return;
        }
        int slot=11;
        for (var pack:ctx.pix.packs) button(slot++,Items.EMERALD,pack.label(),()->confirm(ctx,pack));
        historyButton(ctx);
    }

    private boolean canReadHistory() {
        return PermissionAPI.hasPermission(owner.getUUID(),"bigbangessentials.gems.history");
    }

    private void historyButton(Context ctx) {
        if (canReadHistory()) button(22,Items.WRITABLE_BOOK,"Meus pedidos Pix",()->history(ctx,0));
    }

    private void history(Context ctx,int index) {
        if (!canReadHistory()) return;
        UUID buyer=owner.getUUID();
        receiptIndex=index;
        load(ctx,()->{
            var ticket=ctx.pix.history(buyer,index);
            return ticket==null ? null : new Pix.Screen(ticket,null);
        });
    }

    private void confirm(Context ctx,Pix.Pack pack) {
            clear();
            var intent=UUID.randomUUID();
            UUID buyer=owner.getUUID();
            button(11,Items.ARROW,"Voltar",()->catalog(ctx));
            button(21,Items.LIME_DYE,"Confirmar Pix • "+pack.label(),
                ()->load(ctx,()->ctx.pix.confirm(buyer,intent,pack)));
            button(4,Items.PAPER,"Simulação • Sem cobrança real",null);
    }

    private void load(Context ctx,Callable<Pix.Screen> work) {
        if (busy || ctx!=context) return;
        busy=true;
        var server=owner.server;
        CompletableFuture.supplyAsync(()->{
            try { return work.call(); }
            catch (Exception e) { throw new CompletionException(e); }
        },ctx.worker).whenComplete((screen,error)->server.execute(()->{
            busy=false;
            if (ctx!=context || server.getPlayerList().getPlayer(owner.getUUID())!=owner
                    || owner.containerMenu!=this || !allowed(owner)) return;
            clear();
            if (receiptIndex>=0 && !canReadHistory()) {
                owner.closeContainer();
                return;
            }
            if (error!=null) button(13,Items.CLOCK,"Verificar pedido novamente",()->open(owner));
            else if (screen==null && receiptIndex>=0) {
                button(13,Items.BOOK,"Fim dos pedidos",null);
                button(11,Items.ARROW,"Voltar",()->open(owner));
            } else if (screen==null) catalog(ctx);
            else render(ctx,screen);
            sendAllDataToRemote();
        }));
    }

    private void render(Context ctx,Pix.Screen screen) {
        var t=screen.ticket();
        if (!owner.getUUID().equals(t.owner())) return;
        String status=switch(t.state()) {
            case "DONE" -> "Creditado";
            case "CLOSED" -> "Encerrado";
            case "REVERSAL","REVIEW" -> "Em análise";
            case "EXPIRED" -> "Expirado • em conferência";
            case "PENDING" -> "Aguardando Pix";
            default -> "Processando";
        };
        button(4,Items.PAPER,status+" • "+t.pack().label(),null);
        var date=java.time.Instant.ofEpochSecond(t.created()).atZone(java.time.ZoneId.of("America/Sao_Paulo"))
            .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
        var lines=List.<Component>of(
            Component.literal("Pedido #"+t.id().substring(0,12)+" • "+date),
            Component.literal("Pagamento • "+("DONE".equals(t.state()) ? "Confirmado" : status)),
            Component.literal(t.tx()==null ? "Sem recibo de crédito" : "Crédito #"+t.tx().substring(0,12)),
            Component.literal("Gastos em Loja › Histórico de gemas"));
        getContainer().getItem(4).set(DataComponents.LORE,new net.minecraft.world.item.component.ItemLore(lines));
        if (receiptIndex>=0) {
            button(13,Items.EMERALD,"Pedido atual",()->open(owner));
            if (receiptIndex>0) button(11,Items.ARROW,"Mais recente",()->history(ctx,receiptIndex-1));
            if (receiptIndex<10000) button(15,Items.ARROW,"Anterior",()->history(ctx,receiptIndex+1));
            return;
        }
        historyButton(ctx);
        if (Set.of("DONE","CLOSED").contains(t.state())) {
            button(13,Items.EMERALD,"Comprar gemas",()->catalog(ctx));
            return;
        }
        button(11,Items.CLOCK,"Atualizar",()->open(owner));
        if (screen.qr()!=null) {
            button(13,Items.FILLED_MAP,"Mostrar Pix privado",()->{
                if (ctx!=context || System.currentTimeMillis()/1000>=t.deadline()) { open(owner); return; }
                try {
                    byte[] colors=Qr.colors(screen.qr());
                    owner.closeContainer();
                    if (PrivatePixMap.open(owner,t.id(),colors,t.deadline()*1000L)) {
                        owner.sendSystemMessage(Component.literal("Pix de teste • Agache para fechar. Consulte o pedido na loja."));
                        return;
                    }
                } catch (RuntimeException | LinkageError unavailable) { /* Keep order recoverable. */ }
                owner.sendSystemMessage(Component.literal("Mapa indisponível. Consulte o pedido na loja."));
            });
            button(15,Items.BARRIER,"Cancelar Pix",()->load(ctx,()->ctx.pix.refresh(t.owner(),t.id(),true)));
        }
    }

    @Override public ItemStack quickMoveStack(Player p,int slot) { return ItemStack.EMPTY; }
    @Override public void clicked(int slot,int button,ClickType type,Player p) {
        if (owner!=p || owner.containerMenu!=this || !allowed(owner)) return;
        if (!busy && button==0 && type==ClickType.PICKUP && getCarried().isEmpty()
                && actions.containsKey(slot)) actions.get(slot).run();
        if (owner.containerMenu==this) sendAllDataToRemote();
    }
}
