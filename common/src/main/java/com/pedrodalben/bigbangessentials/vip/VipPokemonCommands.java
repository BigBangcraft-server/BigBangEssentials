package com.pedrodalben.bigbangessentials.vip;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.api.storage.pc.link.PCLinkManager;
import com.cobblemon.mod.common.net.messages.client.storage.pc.OpenPCPacket;
import com.mojang.brigadier.CommandDispatcher;
import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import java.io.IOException;
import java.util.ArrayList;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Server-side team healing; the regular /heal command affects the player instead. */
public final class VipPokemonCommands {
    private static final Logger LOG = LoggerFactory.getLogger(VipPokemonCommands.class);
    private VipPokemonCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("pokeheal")
            .requires(source -> source.getPlayer() != null && PermissionAPI.hasPermission(
                source.getPlayer().getUUID(), "bigbangessentials.pokeheal"))
            .executes(context -> heal(context.getSource())));
        dispatcher.register(Commands.literal("pc")
            .requires(source -> source.getPlayer() != null && PermissionAPI.hasPermission(
                source.getPlayer().getUUID(), "bigbangessentials.pokemon.pc"))
            .executes(context -> openPc(context.getSource())));
    }

    private static boolean pcAllowed(net.minecraft.server.level.ServerPlayer player) {
        try {
            return player != null && !player.hasDisconnected()
                && PermissionAPI.hasPermission(player.getUUID(), "bigbangessentials.pokemon.pc")
                && VipRuntime.policy(player).pcCooldownMillis() >= 0
                && !VipActivityGuard.blocked(player);
        } catch (RuntimeException | LinkageError error) {
            LOG.error("Could not recheck access to portable Pokémon PC", error);
            return false;
        }
    }

    private static int openPc(CommandSourceStack source) {
        var player = source.getPlayer();
        if (!pcAllowed(player)) {
            source.sendFailure(Component.literal("O PC portátil está indisponível durante esta atividade ou para seu plano."));
            return 0;
        }
        try {
            var policy = VipRuntime.policy(player);
            var store = Cobblemon.INSTANCE.getStorage().getPC(player);
            var result = VipRuntime.ledger(player.getServer()).useCooldown(player.getUUID(), "pokemon_pc",
                System.currentTimeMillis(), policy.pcCooldownMillis(), () -> {
                    PCLinkManager.INSTANCE.addLink(player.getUUID(), store, VipPokemonCommands::pcAllowed);
                    try {
                        new OpenPCPacket(store).sendToPlayer(player);
                        return true;
                    } catch (RuntimeException | LinkageError error) {
                        PCLinkManager.INSTANCE.removeLink(player.getUUID());
                        throw error;
                    }
                });
            if (result.status() == VipUsageLedger.Status.COOLDOWN) {
                long seconds = (result.remainingMillis() + 999) / 1000;
                source.sendFailure(Component.literal("Aguarde " + seconds + " segundo(s) para abrir o PC portátil novamente."));
                return 0;
            }
            if (result.status() != VipUsageLedger.Status.SUCCESS) return 0;
            LOG.info("Player {} opened portable Pokémon PC", player.getUUID());
            return 1;
        } catch (IOException | RuntimeException | LinkageError error) {
            LOG.error("Could not open VIP Pokémon PC for {}", player.getUUID(), error);
            source.sendFailure(Component.literal("Não foi possível abrir o PC agora. Tente novamente mais tarde."));
            return 0;
        }
    }

    private static int heal(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player == null || VipActivityGuard.blocked(player)) {
            source.sendFailure(Component.literal("Você não pode usar este benefício durante uma atividade."));
            return 0;
        }
        try {
            var policy = VipRuntime.policy(player);
            if (policy.commonCooldownMillis() < 0) {
                source.sendFailure(Component.literal("Você precisa de um VIP ativo para curar sua equipe."));
                return 0;
            }
            var party = Cobblemon.INSTANCE.getStorage().getParty(player);
            var toHeal = new ArrayList<Pokemon>();
            for (Pokemon pokemon : party) if (pokemon.canBeHealed()) toHeal.add(pokemon);
            if (toHeal.isEmpty()) {
                source.sendFailure(Component.literal("Sua equipe não precisa de cura."));
                return 0;
            }
            var result = VipRuntime.ledger(player.getServer()).useCooldown(player.getUUID(), "pokeheal",
                System.currentTimeMillis(), policy.commonCooldownMillis(), () -> {
                    toHeal.forEach(Pokemon::heal);
                    return true;
                });
            if (result.status() == VipUsageLedger.Status.COOLDOWN) {
                long seconds = (result.remainingMillis() + 999) / 1000;
                source.sendFailure(Component.literal("Aguarde " + seconds + " segundo(s) para curar sua equipe novamente."));
                return 0;
            }
            if (result.status() != VipUsageLedger.Status.SUCCESS) return 0;
            LOG.info("Player {} healed Pokémon team with VIP benefit", player.getUUID());
            source.sendSuccess(() -> Component.literal("Sua equipe Pokémon foi curada."), false);
            return 1;
        } catch (IOException | RuntimeException | LinkageError error) {
            LOG.error("Could not apply VIP Pokémon healing for {}", player.getUUID(), error);
            source.sendFailure(Component.literal("Não foi possível verificar seu benefício agora. Tente novamente mais tarde."));
            return 0;
        }
    }
}
