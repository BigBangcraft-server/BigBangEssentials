package com.pedrodalben.bigbangessentials.vip;

import java.io.IOException;
import java.time.Instant;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Applies VIP limits while retaining existing behavior for non-VIP permission holders. */
public final class VipActionGate {
    public enum Outcome { SUCCESS, ACTION_FAILED, BLOCKED }
    private static final Logger LOG = LoggerFactory.getLogger(VipActionGate.class);
    private VipActionGate() {}

    public static Outcome cooldown(ServerPlayer player, String action, BooleanSupplier perform) {
        return run(player, action, false, perform);
    }

    public static Outcome repair(ServerPlayer player, BooleanSupplier perform) {
        return run(player, "repair", true, perform);
    }

    private static Outcome run(ServerPlayer player, String action, boolean repair, BooleanSupplier perform) {
        try {
            var policy = VipRuntime.policy(player);
            if (policy.commonCooldownMillis() < 0) return perform.getAsBoolean() ? Outcome.SUCCESS : Outcome.ACTION_FAILED;
            if (VipActivityGuard.blocked(player)) {
                player.sendSystemMessage(Component.literal("§cEste benefício está bloqueado durante esta atividade."));
                return Outcome.BLOCKED;
            }
            var ledger = VipRuntime.ledger(player.getServer());
            var result = repair ? ledger.useRepair(player.getUUID(), Instant.now(), policy.dailyRepairs(), perform)
                : ledger.useCooldown(player.getUUID(), action, System.currentTimeMillis(), policy.commonCooldownMillis(), perform);
            return switch (result.status()) {
                case SUCCESS -> Outcome.SUCCESS;
                case ACTION_FAILED -> Outcome.ACTION_FAILED;
                case LIMIT_REACHED -> {
                    player.sendSystemMessage(Component.literal("§cVocê atingiu o limite diário de reparos do seu VIP."));
                    yield Outcome.BLOCKED;
                }
                case COOLDOWN -> {
                    long seconds = (result.remainingMillis() + 999) / 1000;
                    player.sendSystemMessage(Component.literal("§cAguarde " + seconds + " segundo(s) para usar este benefício novamente."));
                    yield Outcome.BLOCKED;
                }
            };
        } catch (IOException | RuntimeException | LinkageError error) {
            LOG.error("Could not apply VIP benefit {} for {}", action, player.getUUID(), error);
            player.sendSystemMessage(Component.literal("§cNão foi possível verificar seu benefício agora. Tente mais tarde."));
            return Outcome.BLOCKED;
        }
    }
}
