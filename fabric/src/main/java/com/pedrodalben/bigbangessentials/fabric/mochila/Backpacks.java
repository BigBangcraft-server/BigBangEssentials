package com.pedrodalben.bigbangessentials.fabric.mochila;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import java.io.IOException;
import java.nio.file.Files;
import com.pedrodalben.bigbangessentials.economy.gems.shop.Wardrobe;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.level.storage.LevelResource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Backpacks implements ModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("bbe.mochila");
    private final ActivityGuard guard = new ActivityGuard();
    private final Map<UUID, Object> pending = new HashMap<>();

    @Override public void onInitialize() {
        // Preserve existing data through death even during a rollback with the command disabled.
        ServerPlayerEvents.COPY_FROM.register(BagStorage::copy);
        if (!Boolean.getBoolean("bigbangessentials.mochila.storage")) return;
        Wardrobe.installBagStorage(guard::available);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            try {
                var dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
                var probe = Files.createTempFile(dir, "bbe-bag-probe-", ".tmp");
                try {
                    AtomicPlayerFile.replace(probe, tmp -> Files.writeString(tmp, "ready"));
                } finally {
                    Files.deleteIfExists(probe);
                }
                guard.initialize();
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                guard.disable();
                LOG.error("Backpack storage offline", unavailable);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            guard.disable();
            pending.clear();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            dispatcher.register(Commands.literal("mochila")
                .executes(ctx -> request(ctx.getSource().getPlayerOrException(), 0))
                .then(Commands.argument("numero", IntegerArgumentType.integer(1))
                    .executes(ctx -> request(ctx.getSource().getPlayerOrException(),
                            IntegerArgumentType.getInteger(ctx,"numero"))))));
        if (Boolean.getBoolean("bigbangessentials.mochila.recovery")) {
            CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
                dispatcher.register(Commands.literal("mochila")
                    .then(Commands.literal("recuperar")
                        .then(Commands.argument("numero", IntegerArgumentType.integer(1))
                            .executes(ctx -> recover(ctx.getSource().getPlayerOrException(),
                                    IntegerArgumentType.getInteger(ctx, "numero")))))));
        }
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> pending.remove(handler.player.getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var p : server.getPlayerList().getPlayers()) {
                if (p.containerMenu instanceof Menu menu && server.getTickCount() - menu.lastCheck >= 40
                        && !pending.containsKey(p.getUUID())) verify(p, menu::refresh);
            }
        });
    }

    private int request(ServerPlayer p, int number) {
        if (p.containerMenu != p.inventoryMenu || !guard.safe(p) || pending.containsKey(p.getUUID())) {
            p.sendSystemMessage(Component.literal("Não é possível abrir a mochila agora."));
            return 0;
        }
        verify(p, paid -> open(p, number, paid));
        return 1;
    }

    private int recover(ServerPlayer p, int number) {
        if (p.containerMenu != p.inventoryMenu || !guard.safe(p) || pending.containsKey(p.getUUID())) {
            deny(p);
            return 0;
        }
        verify(p, true, paid -> {
            int moved = BagRecovery.withdraw(p, number, paid, guard);
            if (moved == 0) {
                p.sendSystemMessage(Component.literal("Retirada indisponível. Confira a autorização e os espaços livres."));
                return;
            }
            p.inventoryMenu.sendAllDataToRemote();
            p.sendSystemMessage(Component.literal("Pilhas retiradas da mochila " + number + ": " + moved + "."));
        });
        return 1;
    }

    private interface Action { void run(List<String> paid) throws IOException; }

    private void verify(ServerPlayer p, Action action) {
        verify(p, false, action);
    }

    private void verify(ServerPlayer p, boolean recovery, Action action) {
        UUID owner = p.getUUID();
        Object token = new Object();
        if (pending.putIfAbsent(owner, token) != null) return;
        var menu = p.containerMenu;
        var level = p.serverLevel();
        long start = System.nanoTime();
        CompletableFuture.supplyAsync(() -> {
            var wallet = GemsManager.getInstance();
            var paid = wallet.paidBackpacks(owner);
            if (!recovery) return paid;
            // Also veto inconsistent positive receipts (e.g. wrong amount).
            var vetoes = new java.util.ArrayList<>(paid);
            vetoes.addAll(wallet.backpackRecoveryVetoes(owner));
            return List.copyOf(vetoes);
        })
            .orTimeout(2, TimeUnit.SECONDS).whenComplete((paid, problem) -> p.server.execute(() -> {
                if (!pending.remove(owner, token) || p.containerMenu != menu || p.hasDisconnected()
                        || p.server.getPlayerList().getPlayer(owner) != p) return;
                if (level != p.serverLevel() || !guard.safe(p) || System.nanoTime() - start > 2_000_000_000L
                        || problem != null || paid == null) {
                    if (problem != null) LOG.warn("Receipt read failed", problem);
                    deny(p);
                    return;
                }
                try {
                    action.run(paid);
                } catch (RuntimeException | IOException failure) {
                    if (failure instanceof IOException) guard.disable();
                    LOG.error("Backpack action rejected", failure);
                    deny(p);
                }
            }));
    }

    private static void deny(ServerPlayer p) {
        if (p.containerMenu instanceof Menu) p.closeContainer();
        p.sendSystemMessage(Component.literal("Mochila indisponível. Confira seu acesso e tente novamente."));
    }

    private void open(ServerPlayer p, int requested, List<String> paid) throws IOException {
        BagIndex index = BagStorage.index(p, paid);
        var numbers = index.visible(paid);
        if (numbers.isEmpty()) {
            p.sendSystemMessage(Component.literal("Você ainda não tem mochilas compradas."));
            return;
        }
        int number = requested == 0 && numbers.size() == 1 ? numbers.getFirst() : requested;
        if (number != 0 && !numbers.contains(number)) {
            deny(p);
            return;
        }
        String id = number == 0 ? null : index.ids().get(number - 1);
        var contents = id == null ? new SimpleContainer(54) : BagStorage.read(p, id);
        if (id == null) {
            for (int n : numbers) {
                var icon = new ItemStack(Items.CHEST);
                icon.set(DataComponents.CUSTOM_NAME, Component.literal("Mochila " + n));
                contents.setItem(n - 1, icon);
            }
        }
        String title = id == null ? "Minhas mochilas" : "Mochila " + number;
        p.openMenu(new SimpleMenuProvider((sync, inv, viewer) ->
                new Menu(sync, p, contents, id, numbers), Component.literal(title)));
        if (id != null) p.sendSystemMessage(Component.literal("Clique para mover a pilha ou use o botão direito para mover 1."));
    }

    private final class Menu extends ChestMenu {
        private final ServerPlayer owner;
        private final SimpleContainer contents;
        private final String id;
        private final List<Integer> numbers;
        private int lastCheck;
        private int lastMove;

        Menu(int sync, ServerPlayer owner, SimpleContainer contents, String id, List<Integer> numbers) {
            super(MenuType.GENERIC_9x6, sync, owner.getInventory(), contents, 6);
            this.owner = owner;
            this.contents = contents;
            this.id = id;
            this.numbers = numbers;
            lastCheck = owner.server.getTickCount();
            lastMove = lastCheck - 2;
        }

        @Override public boolean stillValid(Player viewer) {
            return viewer == owner && owner.containerMenu == this && guard.safe(owner);
        }

        @Override public ItemStack quickMoveStack(Player p, int slot) { return ItemStack.EMPTY; }

        void refresh(List<String> paid) throws IOException {
            lastCheck = owner.server.getTickCount();
            if (id == null) {
                if (!BagStorage.index(owner, paid).visible(paid).equals(numbers)) owner.closeContainer();
            } else if (!paid.contains(id)) deny(owner);
        }

        @Override public void clicked(int slot, int button, ClickType type, Player viewer) {
            if (viewer != owner || owner.containerMenu != this) return;
            if (!stillValid(viewer)) { deny(owner); return; }
            // Never accept a client stack or leave an item on the cursor, including during disconnect.
            sendAllDataToRemote();
            if (slot < 0 || slot >= slots.size() || button < 0 || button > 1
                    || (type != ClickType.PICKUP && type != ClickType.QUICK_MOVE)
                    || pending.containsKey(owner.getUUID())) return;
            if (id == null) {
                if (type == ClickType.PICKUP && button == 0 && numbers.contains(slot + 1))
                    verify(owner, paid -> open(owner, slot + 1, paid));
                return;
            }
            int now = owner.server.getTickCount();
            if (now - lastMove < 2) return;
            ItemStack source = getSlot(slot).getItem().copy();
            if (source.isEmpty() || source.getCount() > source.getMaxStackSize()) return;
            lastMove = now;
            verify(owner, paid -> {
                refresh(paid);
                if (owner.containerMenu != this || !ItemStack.matches(source, getSlot(slot).getItem())) return;
                move(slot, source, button == 1 && type == ClickType.PICKUP ? 1 : source.getCount());
                sendAllDataToRemote();
            });
        }

        private void move(int from, ItemStack source, int amount) throws IOException {
            var saved = BagStorage.read(owner, id);
            for (int i = 0; i < 54; i++)
                if (!ItemStack.matches(saved.getItem(i), contents.getItem(i)))
                    throw new IllegalStateException("Stale backpack view");
            int start = from < 54 ? 54 : 0;
            int[] counts = new int[from < 54 ? 36 : 54];
            for (int i = 0; i < counts.length; i++) {
                var item = getSlot(start + i).getItem();
                counts[i] = item.isEmpty() ? 0 : ItemStack.isSameItemSameComponents(source,item) ? item.getCount() : -1;
            }
            var puts = Transfer.plan(amount, Math.min(64, source.getMaxStackSize()), counts);
            if (puts.isEmpty()) {
                owner.sendSystemMessage(Component.literal("Espaço insuficiente para a transferência."));
                return;
            }
            var before = new HashMap<Integer,ItemStack>();
            before.put(from, source);
            try {
                getSlot(from).set(source.copyWithCount(source.getCount() - amount));
                for (var put : puts) {
                    int slot = start + put.slot();
                    before.put(slot, getSlot(slot).getItem().copy());
                    getSlot(slot).set(source.copyWithCount(put.count()));
                }
                BagStorage.write(owner, id, contents);
            } catch (RuntimeException | IOException error) {
                before.forEach((slot, item) -> getSlot(slot).set(item));
                throw error;
            }
        }
    }
}
