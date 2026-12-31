package com.pedrodalben.bigbangessentials.economy.gems.wings;

import com.pedrodalben.bigbangessentials.economy.gems.shop.BenefitReadout;
import java.util.List;
import java.util.IdentityHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

/** Only send to a player who has advertised the display channel, never to observers. */
public final class BenefitFeed {
    private BenefitFeed() {}
    private static final IdentityHashMap<ServerPlayer,Timers> cache = new IdentityHashMap<>();
    private record Timers(long at, List<List<String>> rows) {}
    private static long nextLog;

    public static void register() {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.SERVER) return;
        PayloadTypeRegistry.playS2C().register(BenefitFrame.TYPE, BenefitFrame.CODEC);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> cache.remove(handler.player));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> cache.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int tick = server.getTickCount();
            if (tick % 20 == 0) cache.keySet().removeIf(p -> server.getPlayerList().getPlayer(p.getUUID()) != p);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (Math.floorMod(tick + p.getId(), 20) != 0 || p.hasDisconnected()
                        || !ServerPlayNetworking.canSend(p, BenefitFrame.TYPE)) continue;
                try {
                    var hat = BenefitReadout.hat(p.getUUID());
                    var w = WingTrial.readout(p);
                    long now = System.currentTimeMillis();
                    var info = cache.get(p);
                    if (info == null || now < info.at() || now - info.at() >= 10000) {
                        info = new Timers(now, BenefitReadout.timers(p.getUUID()));
                        cache.put(p, info);
                    }
                    var boosts = new java.util.ArrayList<BenefitFrame.Boost>();
                    for (var row : info.rows()) {
                        long left = Long.parseLong(row.get(2)) - now;
                        if (left > 0 && row.get(1).length() <= 96 && row.get(5).length() <= 192)
                            boosts.add(new BenefitFrame.Boost(row.get(1), row.get(5),
                                    (int)Math.min(86400, 1 + (left - 1) / 1000)));
                    }
                    ServerPlayNetworking.send(p, new BenefitFrame(w.id(),w.badge(),w.state(),w.seconds(),
                            hat.id(),hat.label(), List.copyOf(boosts)));
                } catch (RuntimeException | LinkageError unavailable) {
                    cache.remove(p);
                    if (System.currentTimeMillis() >= nextLog) {
                        nextLog = System.currentTimeMillis() + 60000;
                        org.slf4j.LoggerFactory.getLogger("Benefits").warn("Display suspended", unavailable);
                    }
                }
            }
        });
    }
}
