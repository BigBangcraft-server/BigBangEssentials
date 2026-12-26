package com.pedrodalben.bigbangessentials.fabric.mochila;

import com.cobblemon.mod.common.battles.BattleRegistry;
import com.pedrodalben.bigbangessentials.fabric.accessor.FabricEntityDataAccessor;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.LoggerFactory;

/** Reuse Addons activity membership, independently of wing ownership and regional flight rules. */
final class ActivityGuard {
    private Object gates;
    private Method blocked, events, eventOf, service, session;
    private volatile boolean available;

    void initialize() throws ReflectiveOperationException {
        if (!FabricEntityDataAccessor.class.isAssignableFrom(ServerPlayer.class))
            throw new IllegalStateException("Missing player persistence mixin");
        Class.forName("com.cobblemon.mod.common.battles.BattleRegistry");
        var loader = FabricLoader.getInstance();
        var type = Class.forName("com.pedrodalben.bigminecraftaddons.wings.ActivityGates");
        var constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        blocked = type.getDeclaredMethod("blocked", ServerPlayer.class);
        blocked.setAccessible(true);
        gates = constructor.newInstance();
        if (loader.isModLoaded("bigbangeventos")) {
            events = Class.forName("com.pedrodalben.bigbangeventos.BigBangEventos").getMethod("api");
            eventOf = events.getReturnType().getMethod("getSessionByPlayer", UUID.class);
        }
        if (loader.isModLoaded("bigbang_instances")) {
            service = Class.forName("br.com.bigbangcraft.instances.api.BigBangInstances")
                    .getMethod("service", MinecraftServer.class);
            session = service.getReturnType().getMethod("sessionOf", Entity.class);
        }
        available = true;
    }

    boolean available() { return available; }
    void disable() { available = false; }

    boolean safe(ServerPlayer p) {
        if (!available || !p.server.isSameThread() || p.server.getPlayerList().getPlayer(p.getUUID()) != p
                || !p.isAlive() || p.hasDisconnected() || p.isChangingDimension() || p.isRemoved()
                || p.level().dimension() != Level.OVERWORLD || p.isSleeping() || p.isPassenger() || p.isUsingItem()
                || p.gameMode.getGameModeForPlayer() != GameType.SURVIVAL || p.getTags().contains("bbg_league_active")
                || !p.inventoryMenu.getCraftSlots().isEmpty() || !p.inventoryMenu.getCarried().isEmpty()
                || !p.containerMenu.getCarried().isEmpty()) return false;
        try {
            if (BattleRegistry.getBattleByParticipatingPlayer(p) != null
                    || !Boolean.FALSE.equals(blocked.invoke(gates,p))) return false;
            if (events != null && ((Optional<?>) eventOf.invoke(events.invoke(null), p.getUUID())).isPresent())
                return false;
            if (service != null && ((Optional<?>) session.invoke(service.invoke(null,p.server),p)).isPresent())
                return false;
            // Also deny pending restores, including older arena vaults without a live session.
            var world = p.server.getWorldPath(LevelResource.ROOT);
            for (String vault : new String[]{"bigbangeventos/arena-vault","bigbangcobbleevents/vault","bigbang-bingo/vault"})
                if (!Files.notExists(world.resolve(vault).resolve(p.getStringUUID() + ".nbt"))) return false;
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            disable();
            LoggerFactory.getLogger("bbe.mochila").error("Backpacks locked: activity checks unavailable", unavailable);
            return false;
        }
    }
}
