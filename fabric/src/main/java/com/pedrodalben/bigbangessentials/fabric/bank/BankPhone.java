package com.pedrodalben.bigbangessentials.fabric.bank;

import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import com.pedrodalben.bigbangessentials.economy.managers.EconomyManager;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Optional bridge. No addon classes are loaded when the addon is absent. */
final class BankPhone {
    private static final Logger LOGGER = LoggerFactory.getLogger("bigbangessentials");
    private static final Map<UUID, Snapshot> BALANCES = new ConcurrentHashMap<>();
    private static final Map<UUID, PendingReceipt> PENDING_RECEIPTS = new ConcurrentHashMap<>();
    private static volatile ExecutorService reads;
    private BankPhone() {}

    static void register() {
        if (!FabricLoader.getInstance().isModLoaded("bigminecraftaddons")) return;
        try {
            Method register = Class.forName("com.pedrodalben.bigminecraftaddons.phone.PhoneConfig")
                    .getMethod("registerValue", String.class, Function.class);
            Function<ServerPlayer, String> money = player -> snapshot(player).money;
            Function<ServerPlayer, String> gems = player -> snapshot(player).gems;
            register.invoke(null, "bigbangessentials:money", money);
            register.invoke(null, "bigbangessentials:gems", gems);
        } catch (ReflectiveOperationException | LinkageError error) {
            LOGGER.info("O celular instalado não oferece fontes de saldo.");
            return;
        }
        ServerLifecycleEvents.SERVER_STARTED.register(server -> reads = Executors.newFixedThreadPool(2,
                Thread.ofPlatform().daemon().name("bbe-phone-balance-", 0).factory()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            var previous = reads;
            reads = null;
            BALANCES.clear();
            PENDING_RECEIPTS.clear();
            if (previous != null) previous.shutdownNow();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            BALANCES.remove(handler.player.getUUID());
            PENDING_RECEIPTS.remove(handler.player.getUUID());
        });
    }

    private static Snapshot snapshot(ServerPlayer player) {
        UUID id = player.getUUID();
        Snapshot snapshot = BALANCES.computeIfAbsent(id, ignored -> new Snapshot());
        var executor = reads;
        long now = System.nanoTime();
        if (executor != null && now >= snapshot.nextRead && snapshot.pending.compareAndSet(false, true)) {
            snapshot.nextRead = now + TimeUnit.SECONDS.toNanos(5);
            try {
                executor.execute(() -> {
                    try {
                        var economy = EconomyManager.getInstance();
                        snapshot.money = economy.isEnabled() ? economy.getBalance(id).toPlainString() : "Indisponível";
                    } catch (RuntimeException error) {
                        snapshot.money = "Indisponível";
                        LOGGER.warn("Falha ao consultar coins para o celular.", error);
                    }
                    try {
                        var service = GemsManager.getInstance();
                        snapshot.gems = service.isGemsEnabled()
                                ? Long.toString(service.getBalanceView(id).availableBalance()) : "Indisponível";
                    } catch (RuntimeException error) {
                        snapshot.gems = "Indisponível";
                        LOGGER.warn("Falha ao consultar Gems para o celular.", error);
                    } finally {
                        snapshot.pending.set(false);
                    }
                });
            } catch (RejectedExecutionException error) {
                snapshot.pending.set(false);
            }
        }
        return snapshot;
    }

    private static final class Snapshot {
        volatile String money = "Carregando…";
        volatile String gems = "Carregando…";
        volatile long nextRead;
        final AtomicBoolean pending = new AtomicBoolean();
    }

    private record PendingReceipt(UUID transaction, String session) {}

    static String currentSession(ServerPlayer player) {
        try {
            return (String) Class.forName("com.pedrodalben.bigminecraftaddons.phone.PhoneMenus")
                    .getMethod("currentSessionId", ServerPlayer.class).invoke(null, player);
        } catch (ReflectiveOperationException | LinkageError error) {
            return null;
        }
    }

    static void watchReceipt(ServerPlayer player, UUID transaction) {
        String session = currentSession(player);
        if (session != null) PENDING_RECEIPTS.put(player.getUUID(), new PendingReceipt(transaction, session));
    }

    static void showReceiptIfCurrent(FabricBank bank, ServerPlayer player, BankLedger.Entry entry) {
        var pending = PENDING_RECEIPTS.get(player.getUUID());
        if (pending == null || !pending.transaction.equals(entry.id())) return;
        PENDING_RECEIPTS.remove(player.getUUID(), pending);
        try {
            boolean current = Boolean.TRUE.equals(Class.forName("com.pedrodalben.bigminecraftaddons.phone.PhoneMenus")
                    .getMethod("isCurrentSession", ServerPlayer.class, String.class)
                    .invoke(null, player, pending.session));
            if (current && FabricBank.allowed(player, FabricBank.USE)) BankMenus.receipt(bank, player, entry);
        } catch (ReflectiveOperationException | LinkageError error) {
            LOGGER.debug("Não foi possível apresentar o recibo no celular.", error);
        }
    }

    static boolean open(FabricBank bank, ServerPlayer player, String title,
                        Map<String, String> values, Map<String, Runnable> actions) {
        if (!FabricLoader.getInstance().isModLoaded("bigminecraftaddons")) return false;
        Method open;
        try {
            open = Class.forName("com.pedrodalben.bigminecraftaddons.phone.PhoneMenus")
                    .getMethod("openSimple", ServerPlayer.class, String.class, Map.class, Map.class, BooleanSupplier.class);
        } catch (ReflectiveOperationException | LinkageError error) {
            return false;
        }
        BooleanSupplier available = () -> player.getServer() != null
                && FabricBank.current(player.getServer()) == bank
                && FabricBank.allowed(player, FabricBank.USE);
        try {
            return Boolean.TRUE.equals(open.invoke(null, player, title, values, actions, available));
        } catch (IllegalAccessException | InvocationTargetException | LinkageError error) {
            // The page may already have been sent. Do not open a second menu in that case.
            LOGGER.error("Banco: não foi possível abrir a página do celular.", error);
            player.sendSystemMessage(Component.literal("Não foi possível abrir o banco no celular."));
            return true;
        }
    }

    static boolean openAmountForm(FabricBank bank, ServerPlayer player, long minimum, long maximum, java.math.BigInteger balance) {
        if (!FabricLoader.getInstance().isModLoaded("bigminecraftaddons")) return false;
        final Method open;
        try {
            open = Class.forName("com.pedrodalben.bigminecraftaddons.phone.PhoneMenus")
                    .getMethod("openFormSimple", ServerPlayer.class, String.class, Map.class, Map.class,
                            Map.class, BooleanSupplier.class);
        } catch (ReflectiveOperationException | LinkageError error) {
            return false;
        }
        var values = new java.util.LinkedHashMap<String, String>();
        values.put("Seu saldo", balance + " CD");
        values.put("Você pode trocar agora", minimum + " a " + maximum + " CD");
        var fields = Map.of("amount", "Valor (CD)");
        var callbacks = new java.util.LinkedHashMap<String, Consumer<Map<String, String>>>();
        callbacks.put("Ver cotação", submitted -> {
            String amount = submitted.getOrDefault("amount", "").strip();
            if (!amount.matches("[0-9]{1,19}")) {
                player.sendSystemMessage(Component.literal("Informe um valor inteiro de CobbleDollars."));
                return;
            }
            try {
                bank.quote(player, Long.parseLong(amount));
            } catch (NumberFormatException error) {
                player.sendSystemMessage(Component.literal("O valor informado é grande demais."));
            }
        });
        callbacks.put("Voltar", ignored -> bank.open(player));
        BooleanSupplier available = () -> player.getServer() != null
                && FabricBank.current(player.getServer()) == bank
                && FabricBank.allowed(player, FabricBank.USE);
        try {
            return Boolean.TRUE.equals(open.invoke(null, player, "Banco · Digitar valor", values, fields, callbacks, available));
        } catch (IllegalAccessException | InvocationTargetException | LinkageError error) {
            LOGGER.error("Banco: não foi possível abrir o formulário do celular.", error);
            player.sendSystemMessage(Component.literal("Não foi possível abrir o formulário do banco."));
            return true;
        }
    }

    static void close(ServerPlayer player) {
        try {
            Class.forName("com.pedrodalben.bigminecraftaddons.phone.PhoneMenus")
                    .getMethod("dismiss", ServerPlayer.class).invoke(null, player);
        } catch (ReflectiveOperationException | LinkageError error) {
            LOGGER.warn("Não foi possível fechar o celular do banco.", error);
        }
    }
}
