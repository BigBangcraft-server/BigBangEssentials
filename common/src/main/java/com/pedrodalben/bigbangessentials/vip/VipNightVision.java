package com.pedrodalben.bigbangessentials.vip;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Short renewable effect marked separately from regular visible potions. */
public final class VipNightVision {
    private static final String TAG = "bbe_vip_nightvision";
    private VipNightVision() {}

    public static boolean enable(ServerPlayer player) {
        if (VipActivityGuard.blocked(player)) {
            player.sendSystemMessage(Component.literal("§cA visão noturna está indisponível durante esta atividade."));
            return false;
        }
        player.addTag(TAG);
        refresh(player);
        return true;
    }

    public static boolean disable(ServerPlayer player) {
        if (!player.getTags().contains(TAG)) return false;
        player.removeTag(TAG);
        var effect = player.getEffect(MobEffects.NIGHT_VISION);
        if (ours(effect)) player.removeEffect(MobEffects.NIGHT_VISION);
        return true;
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.getTags().contains(TAG)) continue;
            boolean permitted;
            try {
                permitted = PermissionAPI.hasPermission(player.getUUID(), "bigbangessentials.nightvision");
            } catch (RuntimeException | LinkageError error) {
                permitted = false;
            }
            if (!permitted || VipActivityGuard.blocked(player)) disable(player);
            else refresh(player);
        }
    }

    private static void refresh(ServerPlayer player) {
        var existing = player.getEffect(MobEffects.NIGHT_VISION);
        if (existing == null || ours(existing) && existing.getDuration() < 120) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false, false));
        }
    }

    private static boolean ours(MobEffectInstance effect) {
        return effect != null && effect.isAmbient() && !effect.isVisible() && !effect.showIcon()
            && effect.getAmplifier() == 0 && effect.getDuration() <= 240;
    }
}
