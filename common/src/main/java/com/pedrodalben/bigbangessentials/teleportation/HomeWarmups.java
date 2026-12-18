package com.pedrodalben.bigbangessentials.teleportation;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Home requests are checked every server tick, including if the player walks back. */
public final class HomeWarmups {
    private static final double MOVEMENT_TOLERANCE_SQUARED = 0.05 * 0.05;
    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private HomeWarmups() {}

    private record Pending(MinecraftServer server, ServerPlayer player, ResourceKey<Level> dimension,
                           Vec3 origin, int deadline, Runnable complete, Runnable damageCancel) {}

    public static void start(ServerPlayer player, int ticks, Runnable complete) {
        var server = player.getServer();
        if (server == null) return;
        Pending previous = PENDING.remove(player.getUUID());
        if (previous != null) unregister(previous);
        Runnable[] cancel = new Runnable[1];
        cancel[0] = () -> {
            Pending current = PENDING.get(player.getUUID());
            if (current != null && current.damageCancel() == cancel[0]) {
                PENDING.remove(player.getUUID());
                player.sendSystemMessage(Component.literal("§cTeleporte cancelado porque você sofreu dano."));
            }
        };
        Runnable damageCancel = cancel[0];
        Pending pending = new Pending(server, player, player.level().dimension(),
                player.position(), server.getTickCount() + ticks, complete, damageCancel);
        PENDING.put(player.getUUID(), pending);
        if (com.pedrodalben.bigbangessentials.config.ConfigManager.getInstance().isCancelOnDamageEnabled()) {
            TeleportDamageCancelHandler.registerPendingTeleport(player, damageCancel);
        }
        player.sendSystemMessage(Component.literal("§eTeleporte em " + (ticks / 20) + " segundos. Não se mova."));
    }

    public static void tick(MinecraftServer server) {
        Iterator<Pending> iterator = PENDING.values().iterator();
        while (iterator.hasNext()) {
            Pending pending = iterator.next();
            if (pending.server() != server) continue;
            ServerPlayer player = pending.player();
            if (player.hasDisconnected() || !player.isAlive()) {
                iterator.remove();
                unregister(pending);
            } else if (!player.level().dimension().equals(pending.dimension())
                    || player.position().distanceToSqr(pending.origin()) > MOVEMENT_TOLERANCE_SQUARED) {
                iterator.remove();
                unregister(pending);
                player.sendSystemMessage(Component.literal("§cTeleporte cancelado porque você se moveu."));
            } else if (server.getTickCount() >= pending.deadline()) {
                iterator.remove();
                unregister(pending);
                pending.complete().run();
            }
        }
    }

    private static void unregister(Pending pending) {
        TeleportDamageCancelHandler.unregisterPendingTeleport(pending.player(), pending.damageCancel());
    }

    public static void stop(MinecraftServer server) {
        PENDING.values().removeIf(pending -> {
            if (pending.server() != server) return false;
            unregister(pending);
            return true;
        });
    }
}
