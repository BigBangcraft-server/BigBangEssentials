package com.pedrodalben.bigbangessentials.vip;

import com.pedrodalben.bigbangessentials.util.Platform;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Conservative bridge to optional activities; invoke only on the server thread. */
public final class VipActivityGuard {
    private static final Logger LOG = LoggerFactory.getLogger(VipActivityGuard.class);

    private VipActivityGuard() {}

    public static boolean blocked(ServerPlayer player) {
        try {
            if (player == null || player.getServer() == null || !player.getServer().isSameThread()) return true;
            if (Platform.isModLoaded("bigbangdungeon") && booleanCall(
                "com.bigbangcraft.dungeon.DungeonApi", "isInExpedition", java.util.UUID.class, player.getUUID())) return true;
            if (Platform.isModLoaded("bigbangsafari") && booleanCall(
                "com.bigbangcraft.safari.BigBangSafari", "inRun", ServerPlayer.class, player)) return true;
            if (Platform.isModLoaded("bigbanggyms") && booleanCall(
                "com.bigbangcraft.gyms.Hooks", "locked", ServerPlayer.class, player)) return true;
            if (Platform.isModLoaded("bigminecraftaddons") && !booleanCall(
                "com.pedrodalben.bigminecraftaddons.mission.Missions", "permanentInventoryAvailable", ServerPlayer.class, player)) return true;
            if (Platform.isModLoaded("cobblemon") && staticCall(
                "com.cobblemon.mod.common.battles.BattleRegistry", "getBattleByParticipatingPlayer", ServerPlayer.class, player) != null) return true;
            if (Platform.isModLoaded("cobblemonraiddens") && inRaid(player)) return true;
            return false;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            LOG.error("Could not verify VIP activity restrictions; refusing the action", error);
            return true;
        }
    }

    private static boolean inRaid(ServerPlayer player) throws ReflectiveOperationException {
        var helper = Class.forName("com.necro.raid.dens.common.raids.helpers.RaidHelper");
        Object active = helper.getField("ACTIVE_RAIDS").get(null);
        if (!(active instanceof Map<?, ?> raids)) throw new IllegalStateException("Invalid raid registry");
        Class<?> session = Class.forName("com.necro.raid.dens.common.raids.RaidSession");
        Method isPlayerIn = session.getMethod("isPlayerIn", ServerPlayer.class);
        for (Object raid : raids.values()) {
            Object result = isPlayerIn.invoke(raid, player);
            if (!(result instanceof Boolean)) throw new IllegalStateException("Invalid raid result");
            if ((Boolean) result) return true;
        }
        return false;
    }

    private static boolean booleanCall(String type, String method, Class<?> parameter, Object value)
        throws ReflectiveOperationException {
        Object result = staticCall(type, method, parameter, value);
        if (!(result instanceof Boolean)) throw new IllegalStateException("Invalid result from " + type + "." + method);
        return (Boolean) result;
    }

    private static Object staticCall(String type, String method, Class<?> parameter, Object value)
        throws ReflectiveOperationException {
        return Class.forName(type).getMethod(method, parameter).invoke(null, value);
    }
}
