package com.pedrodalben.bigbangessentials.vip;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Persists ownership of VIP flight and keeps slow falling until the player lands. */
public final class VipFlight {
    private static final String FLIGHT_TAG = "bbe_vip_flight";
    private static final String LANDING_TAG = "bbe_vip_landing";
    private VipFlight() {}

    public static boolean mayEnable(ServerPlayer player) {
        if (VipActivityGuard.blocked(player)) {
            player.sendSystemMessage(Component.literal("§cO voo está indisponível durante esta atividade."));
            return false;
        }
        player.addTag(FLIGHT_TAG);
        return true;
    }

    public static boolean disableSafely(ServerPlayer player) {
        if (!player.getTags().contains(FLIGHT_TAG) || player.isCreative() || player.isSpectator()) return false;
        land(player, false);
        return true;
    }

    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getTags().contains(LANDING_TAG) && server.getTickCount() % 20 == 0) {
                if (player.onGround() || player.isCreative() || player.isSpectator()) player.removeTag(LANDING_TAG);
                else ensureSlowFalling(player);
            }
            if (!player.getTags().contains(FLIGHT_TAG) || player.isCreative() || player.isSpectator()) continue;
            boolean permitted;
            try {
                permitted = PermissionAPI.hasPermission(player.getUUID(), "bigbangessentials.fly");
            } catch (RuntimeException | LinkageError error) {
                permitted = false;
            }
            if (!permitted || VipActivityGuard.blocked(player)) land(player, true);
        }
    }

    private static void land(ServerPlayer player, boolean notify) {
        player.removeTag(FLIGHT_TAG);
        if (!player.onGround()) {
            player.addTag(LANDING_TAG);
            ensureSlowFalling(player);
        }
        player.getAbilities().mayfly = false;
        player.getAbilities().flying = false;
        player.fallDistance = 0;
        player.onUpdateAbilities();
        if (notify) player.sendSystemMessage(Component.literal("§eSeu voo foi encerrado. Pouse com segurança."));
    }

    private static void ensureSlowFalling(ServerPlayer player) {
        var active = player.getEffect(MobEffects.SLOW_FALLING);
        if (active == null || active.getDuration() < 40) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, true, false, true));
        }
    }
}
