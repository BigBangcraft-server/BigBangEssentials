package com.pedrodalben.bigbangessentials.fabric.bank;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

import static com.pedrodalben.bigbangessentials.fabric.bank.FabricBank.EXCHANGE;
import static com.pedrodalben.bigbangessentials.fabric.bank.FabricBank.RECONCILE;
import static com.pedrodalben.bigbangessentials.fabric.bank.FabricBank.USE;

public final class BankCommands {
    private BankCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("banco")
                .requires(source -> FabricBank.allowed(source, USE) || FabricBank.allowed(source, RECONCILE))
                .executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    if (!FabricBank.allowed(player, USE)) return error(ctx, "Permissão necessária para consultar o banco.");
                    return run(ctx, bank -> bank.open(player));
                })
                .then(Commands.literal("trocar")
                        .requires(source -> FabricBank.allowed(source, USE) && FabricBank.allowed(source, EXCHANGE))
                        .then(Commands.argument("valor", LongArgumentType.longArg(1))
                                .executes(ctx -> {
                                    var player = ctx.getSource().getPlayerOrException();
                                    return run(ctx, bank -> bank.quote(player, LongArgumentType.getLong(ctx, "valor")));
                                })))
                .then(Commands.literal("historico")
                        .requires(source -> FabricBank.allowed(source, USE))
                        .executes(ctx -> history(ctx, 0))
                        .then(Commands.argument("pagina", IntegerArgumentType.integer(1))
                                .executes(ctx -> history(ctx, IntegerArgumentType.getInteger(ctx, "pagina") - 1))))
                .then(Commands.literal("operacao")
                        .requires(source -> FabricBank.allowed(source, RECONCILE))
                        .then(Commands.literal("pendencias")
                                .then(queue("debito", BankLedger.State.DEBIT_REVIEW))
                                .then(queue("credito", BankLedger.State.CREDIT_REVIEW))
                                .then(queue("aguardando", BankLedger.State.DEBITED)))
                        .then(Commands.literal("auditar")
                                .then(Commands.argument("recibo", UuidArgument.uuid())
                                        .executes(ctx -> audit(ctx, 0))
                                        .then(Commands.argument("pagina", IntegerArgumentType.integer(1))
                                                .executes(ctx -> audit(ctx, IntegerArgumentType.getInteger(ctx, "pagina") - 1)))))
                        .then(decision("debito-comprovado"))
                        .then(decision("debito-descartado"))
                        .then(decision("retomar-credito"))));
    }

    private static int history(CommandContext<CommandSourceStack> ctx, int page) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        return run(ctx, bank -> bank.history(player, page));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> queue(String name, BankLedger.State state) {
        return Commands.literal(name).executes(ctx -> queue(ctx, state, 0))
                .then(Commands.argument("pagina", IntegerArgumentType.integer(1))
                        .executes(ctx -> queue(ctx, state, IntegerArgumentType.getInteger(ctx, "pagina") - 1)));
    }

    private static int queue(CommandContext<CommandSourceStack> ctx, BankLedger.State state, int page) {
        var source = ctx.getSource();
        return run(ctx, bank -> bank.read(source, () -> bank.ledger.queue(state, page * 16L), entries -> {
            output(source, state.label + " · página " + (page + 1));
            if (entries.isEmpty()) output(source, "Nenhuma troca nesta página.");
            entries.forEach(entry -> output(source, description(entry)));
        }));
    }

    private static int audit(CommandContext<CommandSourceStack> ctx, int page) {
        var source = ctx.getSource();
        UUID id = UuidArgument.getUuid(ctx, "recibo");
        return run(ctx, bank -> bank.read(source, () -> bank.ledger.entry(id), entry -> {
            if (entry == null) {
                error(ctx, "Recibo desconhecido.");
                return;
            }
            output(source, description(entry));
            output(source, "Conta de origem esperada: " + entry.before() + " → " + entry.after()
                    + " · dia " + entry.day() + " · cotação " + entry.rate().toPlainString()
                    + " · chave de coins " + entry.key() + " · último recibo de coins " + entry.receipt());
            bank.read(source, () -> bank.ledger.audit(id, page * 12L), events -> {
                for (var event : events) {
                    output(source, Instant.ofEpochMilli(event.when()).atZone(BankPolicy.ZONE) + " · " + event.from()
                            + " → " + event.to() + " · " + event.actor() + " · " + event.detail()
                            + (event.receipt() == null ? "" : " · recibo " + event.receipt()));
                }
            });
        }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> decision(String name) {
        return Commands.literal(name)
                .then(Commands.argument("recibo", UuidArgument.uuid())
                        .then(Commands.argument("evidencia", StringArgumentType.greedyString()).executes(ctx -> {
                            String evidence = StringArgumentType.getString(ctx, "evidencia").strip();
                            if (evidence.length() < 6 || evidence.length() > 240 || evidence.chars().anyMatch(Character::isISOControl)) {
                                return error(ctx, "Informe uma referência de evidência com 6 a 240 caracteres.");
                            }
                            return run(ctx, bank -> {
                                UUID id = UuidArgument.getUuid(ctx, "recibo");
                                if ("retomar-credito".equals(name)) bank.restartCredit(ctx.getSource(), id, evidence);
                                else bank.resolveDebit(ctx.getSource(), id, "debito-comprovado".equals(name), evidence);
                            });
                        })));
    }

    private static String description(BankLedger.Entry entry) {
        return entry.id() + " · " + entry.player() + " · " + entry.amount() + " CD → "
                + entry.coins().toPlainString() + " coins · " + entry.state().label + " · " + entry.detail();
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Consumer<FabricBank> action) {
        var bank = FabricBank.current(ctx.getSource().getServer());
        if (bank == null) return error(ctx, "Banco indisponível neste servidor.");
        action.accept(bank);
        return 1;
    }

    private static void output(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }

    private static int error(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendFailure(Component.literal(text));
        return 0;
    }
}
