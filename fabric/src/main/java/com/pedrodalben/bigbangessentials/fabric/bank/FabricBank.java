package com.pedrodalben.bigbangessentials.fabric.bank;

import com.pedrodalben.bigbangessentials.api.economy.EconomyOperationReceipt;
import com.pedrodalben.bigbangessentials.api.economy.EconomyOperationStatus;
import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import com.pedrodalben.bigbangessentials.api.permissions.PermissionRegistry;
import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.inventory.PlayerListSaveInvoker;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static com.pedrodalben.bigbangessentials.fabric.bank.BankLedger.State.*;

public final class FabricBank {
    static final String USE = "bigbangessentials.bank.use";
    static final String EXCHANGE = "bigbangessentials.bank.exchange";
    static final String RECONCILE = "bigbangessentials.bank.reconcile";
    private static final Logger LOGGER = LoggerFactory.getLogger(FabricBank.class);
    private static FabricBank active;

    private final MinecraftServer server;
    private final BankPolicy policy;
    private final CobbleDollarsBank provider;
    private final Method milestone;
    final BankLedger ledger;
    private final ExecutorService io = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("bbe-bank-journal").factory());
    private final Set<UUID> crediting = new HashSet<>();
    private final Set<UUID> witnessed = new HashSet<>();
    private final Set<UUID> awaitingMilestone = new HashSet<>();
    private int ticks;

    private FabricBank(MinecraftServer server, BankPolicy policy, CobbleDollarsBank provider, Method milestone, BankLedger ledger) {
        this.server = server;
        this.policy = policy;
        this.provider = provider;
        this.milestone = milestone;
        this.ledger = ledger;
    }

    public static void register() {
        BankPhone.register();
        var permissions = PermissionRegistry.getInstance();
        var category = PermissionRegistry.PermissionCategory.ECONOMY;
        permissions.register(USE, "Abrir o banco e ler o próprio histórico", category);
        permissions.register(EXCHANGE, "Confirmar câmbio de CobbleDollars para coins", category);
        permissions.register(RECONCILE, "Auditar e conciliar câmbios", category);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (active != null && active.server == server && ++active.ticks % 600 == 0) {
                active.recoverCredits();
                active.retryMilestones();
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var bank = current(server);
            if (bank != null) bank.onJoin(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            var bank = current(server);
            if (bank != null) {
                bank.witnessed.remove(handler.player.getUUID());
                bank.awaitingMilestone.remove(handler.player.getUUID());
            }
        });
    }

    public static void start(MinecraftServer server) {
        if (!server.isDedicatedServer()) return;
        Path directory = server.getWorldPath(LevelResource.ROOT).resolve("serverconfig/bigbangessentials");
        BankPolicy policy;
        try {
            policy = BankPolicy.load(directory.resolve("bank.json"));
        } catch (IOException | RuntimeException error) {
            LOGGER.error("Banco: configuração inválida. Novas trocas desativadas.", error);
            policy = BankPolicy.disabled();
        }
        CobbleDollarsBank provider = null;
        Method milestone = null;
        try {
            provider = CobbleDollarsBank.load();
        } catch (ReflectiveOperationException | LinkageError error) {
            LOGGER.error("Banco: API do CobbleDollars indisponível.", error);
        }
        if (FabricLoader.getInstance().isModLoaded("bigminecraftaddons")) {
            try {
                milestone = Class.forName("com.pedrodalben.bigminecraftaddons.mission.Missions")
                        .getMethod("recordMilestone", ServerPlayer.class, String.class);
            } catch (ReflectiveOperationException | LinkageError error) {
                LOGGER.warn("Banco: API da Jornada indisponível.", error);
            }
        }

        Path journal = directory.resolve("bank.sqlite");
        if (!policy.enabled() && !java.nio.file.Files.exists(journal)) return;
        try {
            java.nio.file.Files.createDirectories(directory);
            var bank = new FabricBank(server, policy, provider, milestone, new BankLedger(journal));
            active = bank;
            LOGGER.info("Banco: diário aberto, novas trocas {}.", bank.canTrade() ? "disponíveis" : "indisponíveis");
            bank.recoverCredits();
        } catch (IOException | SQLException | LinkageError | RuntimeException error) {
            LOGGER.error("Banco: não foi possível abrir o diário de trocas.", error);
        }
    }

    public static void stop(MinecraftServer server) {
        FabricBank bank = current(server);
        if (bank == null) return;
        active = null;
        bank.io.execute(() -> {
            try {
                bank.ledger.close();
            } catch (SQLException error) {
                LOGGER.error("Banco: falha ao fechar o diário.", error);
            }
        });
        bank.io.shutdown();
        try {
            if (!bank.io.awaitTermination(5, TimeUnit.SECONDS)) {
                LOGGER.warn("Banco: diário ainda em fechamento após 5 segundos.");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    static FabricBank current(MinecraftServer server) {
        return active != null && active.server == server ? active : null;
    }

    static boolean allowed(CommandSourceStack source, String permission) {
        if (source.getEntity() instanceof ServerPlayer player) return allowed(player, permission);
        return RECONCILE.equals(permission) && source.getEntity() == null && source.hasPermission(4);
    }

    static boolean allowed(ServerPlayer player, String permission) {
        return PermissionAPI.hasPermission(player.getUUID(), permission);
    }

    private boolean online(ServerPlayer player) {
        return server.getPlayerList().getPlayer(player.getUUID()) == player;
    }

    private boolean canTrade() {
        return policy.enabled() && provider != null && BankCredit.available();
    }

    private boolean canTrade(ServerPlayer player) {
        return canTrade() && allowed(player, USE) && allowed(player, EXCHANGE) && online(player);
    }

    private BigInteger balance(ServerPlayer player) {
        if (provider == null) return null;
        try {
            return provider.balance(player);
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOGGER.warn("Banco: consulta de saldo falhou para {}.", player.getUUID(), error);
            return null;
        }
    }

    private void withAccount(ServerPlayer player, java.util.function.BiConsumer<BankLedger.Account, BigInteger> action) {
        UUID account = player.getUUID();
        var origin = player.containerMenu;
        String phoneSession = BankPhone.currentSession(player);
        read(player.createCommandSourceStack(), () -> ledger.account(account, BankPolicy.day(Instant.now())), info -> {
            if (current(player.server) == this && online(player) && allowed(player, USE) && player.containerMenu == origin
                    && java.util.Objects.equals(phoneSession, BankPhone.currentSession(player))) {
                action.accept(info, balance(player));
            }
        });
    }

    void open(ServerPlayer player) {
        withAccount(player, (info, balance) -> showHome(player, info, balance));
    }

    private void showHome(ServerPlayer player, BankLedger.Account info, BigInteger balance) {
        var origin = player.containerMenu;
        String phoneSession = BankPhone.currentSession(player);
        var economy = com.pedrodalben.bigbangessentials.economy.managers.EconomyManager.getInstance();
        var coins = economy.isEnabled() ? economy.getBalanceAsync(player.getUUID())
                : java.util.concurrent.CompletableFuture.<java.math.BigDecimal>failedFuture(
                        new IllegalStateException("Economia indisponível"));
        coins.whenComplete((value, error) -> player.server.execute(() -> {
            if (current(player.server) == this && online(player) && allowed(player, USE) && player.containerMenu == origin
                    && java.util.Objects.equals(phoneSession, BankPhone.currentSession(player))) {
                BankMenus.home(this, player, policy, info, balance,
                        error == null && value != null ? value.toPlainString() : "Indisponível", canTrade(player));
            }
        }));
    }

    void chooseAmount(ServerPlayer player) {
        withAccount(player, (info, balance) -> {
            if (!canTrade(player) || balance == null || info.pending() != null
                    || policy.available(balance, info.used()) < policy.minimum()) {
                showHome(player, info, balance);
                return;
            }
            BankMenus.amount(this, player, policy.minimum(), policy.available(balance, info.used()), balance,
                    policy.minimum());
        });
    }

    void quote(ServerPlayer player, long amount) {
        if (!canTrade(player)) {
            tell(player, "Câmbio indisponível para sua conta.");
            return;
        }
        withAccount(player, (info, balance) -> {
            if (!canTrade(player)) return;
            if (balance == null || balance.compareTo(BigInteger.valueOf(amount)) < 0) {
                tell(player, balance == null ? "Saldo em CobbleDollars indisponível."
                        : "Saldo insuficiente. Você tem " + balance + " CobbleDollars.");
                return;
            }
            if (info.pending() != null) {
                tell(player, "Acompanhe a troca em andamento pelo recibo do Banco.");
                return;
            }
            if (amount > policy.available(balance, info.used())) {
                tell(player, "Você pode trocar até " + policy.available(balance, info.used()) + " CD agora.");
                return;
            }
            try {
                BankMenus.quote(this, player, policy.quote(player.getUUID(), amount, ConfigManager.getEconomyCurrencyScale(),
                        ConfigManager.getInstance().getMaxEconomyAmount(), Instant.now()));
            } catch (IllegalArgumentException error) {
                tell(player, error.getMessage());
            }
        });
    }

    void history(ServerPlayer player, int page) {
        read(player.createCommandSourceStack(), () -> ledger.history(player.getUUID(), page * 18L), entries -> {
            if (online(player) && allowed(player, USE)) BankMenus.history(this, player, entries, page);
        });
    }

    void confirm(ServerPlayer player, BankPolicy.Quote quote, BankMenus menu) {
        if (!canTrade(player) || !quote.player().equals(player.getUUID())) {
            tell(player, "Câmbio indisponível para sua conta.");
            return;
        }
        var now = Instant.now();
        if (!quote.validAt(now)) {
            tell(player, "A cotação expirou. Selecione o valor novamente.");
            return;
        }
        var source = player.createCommandSourceStack();
        read(source, () -> ledger.reserve(quote, policy.daily(), Instant.now()), reservation -> {
            if (!reservation.created()) {
                notifyPlayer(reservation.entry(), menu);
                return;
            }
            prepare(player, reservation.entry(), menu);
        });
    }

    private void prepare(ServerPlayer player, BankLedger.Entry entry, BankMenus menu) {
        if (!canTrade(player)) {
            concludeDebit(entry, CANCELLED, "Jogador desconectado ou câmbio indisponível antes do débito", menu);
            return;
        }
        BigInteger before;
        try {
            before = provider.balance(player);
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOGGER.warn("Banco: leitura anterior ao débito {} falhou.", entry.id(), error);
            concludeDebit(entry, CANCELLED, "Leitura de saldo indisponível", menu);
            return;
        }
        if (before.compareTo(BigInteger.valueOf(entry.amount())) < 0) {
            concludeDebit(entry, CANCELLED, "Saldo insuficiente em CobbleDollars", menu);
            return;
        }
        tell(player, "Confirmando a troca " + entry.id() + "…");
        read(player.createCommandSourceStack(), () -> ledger.arm(entry, before), armed -> {
            if (armed != null) debit(player, armed, menu);
        });
    }

    private void debit(ServerPlayer player, BankLedger.Entry entry, BankMenus menu) {
        if (!canTrade(player) || !entry.day().equals(BankPolicy.day(Instant.now()))
                || entry.coins().scale() != ConfigManager.getEconomyCurrencyScale()) {
            concludeDebit(entry, CANCELLED, "Sessão, dia, precisão ou disponibilidade mudou antes do débito", menu);
            return;
        }
        try {
            if (!new BigInteger(entry.before()).equals(provider.balance(player))) {
                concludeDebit(entry, CANCELLED, "Saldo mudou. Solicite nova cotação.", menu);
                return;
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOGGER.warn("Banco: nova leitura de saldo falhou para {}.", entry.id(), error);
            concludeDebit(entry, CANCELLED, "Leitura de saldo indisponível", menu);
            return;
        }
        try {
            provider.debit(player, new BigInteger(entry.after()));
        } catch (ReflectiveOperationException | IOException | RuntimeException | LinkageError error) {
            LOGGER.warn("Banco: débito incerto na troca {}.", entry.id(), error);
            concludeDebit(entry, DEBIT_REVIEW, "Gravação do débito não comprovada. Exige prova externa.", menu);
            return;
        }
        concludeDebit(entry, DEBITED, "Débito confirmado no saldo online, NBT e arquivo de conta", menu);
    }

    private void concludeDebit(BankLedger.Entry entry, BankLedger.State next, String detail, BankMenus menu) {
        journal(() -> ledger.transition(entry, next, "bank", detail, null)).whenComplete((updated, error) -> onServer(() -> {
            if (error != null) {
                LOGGER.error("Banco: falha ao persistir {} na troca {}.", next, entry.id(), error);
                // DEBITING remains locked. Only try to record uncertainty after the debit call has returned.
                if (entry.state() == DEBITING && next != DEBIT_REVIEW) {
                    concludeDebit(entry, DEBIT_REVIEW, "Resultado do débito não gravado. Exige prova externa.", menu);
                } else {
                    var player = server.getPlayerList().getPlayer(entry.player());
                    if (player != null) tell(player, "Troca " + entry.id() + " bloqueada até conciliação.");
                }
                return;
            }
            if (updated == null) return;
            if (next == DEBITED) credit(updated, menu);
            else notifyPlayer(updated, menu);
        }));
    }

    private void recoverCredits() {
        if (!BankCredit.available()) return;
        read(null, () -> ledger.queue(DEBITED, 0), entries -> entries.forEach(entry -> credit(entry, null)));
    }

    private void credit(BankLedger.Entry entry, BankMenus menu) {
        if (!BankCredit.available()) {
            notifyPlayer(entry, menu);
            return;
        }
        if (!crediting.add(entry.id())) return;
        BankCredit.credit(entry).whenComplete((receipt, error) -> onServer(() -> {
            journal(() -> recordCredit(entry, receipt, error)).whenComplete((updated, writeError) -> onServer(() -> {
                crediting.remove(entry.id());
                if (writeError != null) {
                    LOGGER.error("Banco: gravação do recibo falhou para {}. A chave original será consultada.", entry.id(), writeError);
                    var player = server.getPlayerList().getPlayer(entry.player());
                    if (player != null) tell(player, "Aguardando conferência do recibo " + entry.id() + ".");
                    return;
                }
                if (updated == null) return;
                notifyPlayer(updated, menu);
                if (updated.state() == COMPLETED) {
                    var player = server.getPlayerList().getPlayer(entry.player());
                    if (player != null) witness(player);
                }
            }));
        }));
    }

    private BankLedger.Entry recordCredit(BankLedger.Entry entry, EconomyOperationReceipt receipt, Throwable error) throws SQLException {
        if (error != null || receipt == null) {
            String reason = error == null ? "Crédito suspenso até restaurar a precisão original da economia"
                    : "Crédito sem resposta conclusiva. A chave original será consultada.";
            ledger.deferCredit(entry, reason);
            return ledger.entry(entry.id());
        }
        if (BankCredit.completed(entry, receipt)) {
            return ledger.transition(entry, COMPLETED, "bank", "Débito e crédito comprovados", receipt.id().toString());
        }
        // A validation failure can be returned without having persisted any operation.
        // If this is the case the same key remains safe to use after the settings are corrected.
        if (receipt.fingerprint() == null || receipt.status() == EconomyOperationStatus.PENDING) {
            ledger.deferCredit(entry, "Aguardando um recibo persistido para a chave original");
            return ledger.entry(entry.id());
        }
        return ledger.transition(entry, CREDIT_REVIEW, "bank", "Recibo de economia exige conferência: " + receipt.status(),
                receipt.id().toString());
    }

    private void onJoin(ServerPlayer player) {
        if (milestone == null) return;
        read(null, () -> ledger.account(player.getUUID(), BankPolicy.day(Instant.now())).completed(),
                completed -> {
                    if (completed && online(player)) witness(player);
                });
    }

    private void retryMilestones() {
        for (UUID playerId : Set.copyOf(awaitingMilestone)) {
            var player = server.getPlayerList().getPlayer(playerId);
            if (player != null) witness(player);
        }
    }

    private void witness(ServerPlayer player) {
        if (milestone == null || !online(player) || witnessed.contains(player.getUUID())) return;
        try {
            if (Boolean.TRUE.equals(milestone.invoke(null, player, "cambio"))) {
                // Persist the player's advancement before suppressing repeated attempts for this login.
                ((PlayerListSaveInvoker) server.getPlayerList()).bigbangessentials$save(player);
                witnessed.add(player.getUUID());
                awaitingMilestone.remove(player.getUUID());
            } else {
                awaitingMilestone.add(player.getUUID());
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            awaitingMilestone.add(player.getUUID());
            LOGGER.warn("Banco: marco cambio indisponível para {}.", player.getUUID(), error);
        }
    }

    private void notifyPlayer(BankLedger.Entry entry, BankMenus previous) {
        var player = server.getPlayerList().getPlayer(entry.player());
        if (player == null) return;
        if (previous != null && player.containerMenu == previous && allowed(player, USE)) {
            BankMenus.receipt(this, player, entry);
        } else if (previous == null) {
            BankPhone.showReceiptIfCurrent(this, player, entry);
        }
        tell(player, entry.state().label + " · " + entry.id() + " · " + entry.detail());
    }

    void resolveDebit(CommandSourceStack source, UUID id, boolean debited, String evidence) {
        String actor = actor(source);
        read(source, () -> {
            var entry = ledger.entry(id);
            if (entry == null || entry.state() != DEBIT_REVIEW) {
                throw new BankLedger.Rejected("A troca não está em conciliação de débito.");
            }
            return ledger.transition(entry, debited ? DEBITED : CANCELLED, actor, evidence, null);
        }, updated -> {
            reportDecision(source, updated);
            if (updated != null && debited) credit(updated, null);
        });
    }

    void restartCredit(CommandSourceStack source, UUID id, String reason) {
        if (!BankCredit.available()) {
            source.sendFailure(Component.literal("Economia DATABASE indisponível."));
            return;
        }
        read(source, () -> ledger.entry(id), entry -> {
            if (entry == null || entry.state() != CREDIT_REVIEW) {
                source.sendFailure(Component.literal("A troca não está em conciliação de crédito."));
                return;
            }
            BankCredit.find(entry).whenComplete((receipt, error) -> onServer(() -> {
                if (error != null || !BankCredit.matches(entry, receipt) || receipt.status() != EconomyOperationStatus.REJECTED) {
                    source.sendFailure(Component.literal("A chave original ainda exige conferência. Consulte o recibo da economia."));
                    return;
                }
                read(source, () -> ledger.restartCredit(entry, actor(source), reason, receipt.id().toString()), updated -> {
                    reportDecision(source, updated);
                    if (updated != null) credit(updated, null);
                });
            }));
        });
    }

    private static void reportDecision(CommandSourceStack source, BankLedger.Entry updated) {
        if (updated == null) {
            source.sendFailure(Component.literal("O estado já mudou. Confira o recibo."));
        } else {
            source.sendSuccess(() -> Component.literal("Decisão gravada · " + updated.id() + " · " + updated.state().label), false);
        }
    }

    private static String actor(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer player ? player.getStringUUID() : source.getTextName();
    }

    private static void tell(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
    }

    <T> void read(CommandSourceStack source, SqlTask<T> task, Consumer<T> action) {
        journal(task).whenComplete((result, error) -> onServer(() -> {
            if (error == null) {
                action.accept(result);
            } else if (error.getCause() instanceof BankLedger.Rejected rejection && source != null) {
                source.sendFailure(Component.literal(rejection.getMessage()));
            } else {
                LOGGER.error("Banco: erro no diário.", error);
                if (source != null) source.sendFailure(Component.literal("Diário indisponível. Consulte o histórico antes de tentar de novo."));
            }
        }));
    }

    private <T> CompletableFuture<T> journal(SqlTask<T> task) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return task.run();
            } catch (SQLException | RuntimeException error) {
                throw new CompletionException(error);
            }
        }, io);
    }

    private void onServer(Runnable task) {
        server.executeIfPossible(() -> {
            if (current(server) == this) task.run();
        });
    }

    @FunctionalInterface
    interface SqlTask<T> {
        T run() throws SQLException;
    }
}
