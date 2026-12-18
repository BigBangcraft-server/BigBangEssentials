package com.pedrodalben.bigbangessentials.vip;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Rechecks portable menus after opening so expiry or entering an activity closes them. */
public final class VipPortableAccess {
    private VipPortableAccess() {}

    public static boolean allowed(Player player, String permission) {
        return player instanceof ServerPlayer serverPlayer
            && PermissionAPI.hasPermission(serverPlayer.getUUID(), permission)
            && !VipActivityGuard.blocked(serverPlayer);
    }

    public static boolean announceIfDenied(ServerPlayer player, String permission) {
        if (allowed(player, permission)) return true;
        player.sendSystemMessage(Component.literal("§cEsta estação portátil está indisponível durante esta atividade."));
        return false;
    }
}
