package com.pedrodalben.bigbangessentials.fabric.sidebar;

import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import org.slf4j.LoggerFactory;

public final class PortoSidebar {
    private static final Path FILE = Path.of(ResourceUtil.CONFIG_DIR, "sidebar-porto.yml");
    private static final Map<ServerGamePacketListenerImpl,Session> sessions = new HashMap<>();
    private static SidebarConfig config = SidebarConfig.OFF;

    record Pins(List<String> ids) implements CustomPacketPayload {
        static final Type<Pins> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath("bigbangessentials", "sidebar/pins_v1"));
        static final StreamCodec<FriendlyByteBuf,Pins> CODEC = StreamCodec.composite(
                ByteBufCodecs.collection(java.util.ArrayList::new, ByteBufCodecs.stringUtf8(70), 4),
                Pins::ids, Pins::new);
        public Type<Pins> type() { return TYPE; }
    }

    record Visibility(boolean visible) implements CustomPacketPayload {
        static final Type<Visibility> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath("bigbangessentials", "sidebar/visibility_v1"));
        public Type<Visibility> type() { return TYPE; }
    }

    private static boolean reload() {
        try {
            config = SidebarConfig.load(FILE);
            return true;
        } catch (IOException | RuntimeException error) {
            LoggerFactory.getLogger("BigBangEssentials").warn("sidebar-porto.yml inválido. Mantida configuração anterior.", error);
            return false;
        }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Visibility.TYPE, StreamCodec.composite(
                ByteBufCodecs.BOOL, Visibility::visible, Visibility::new));
        PayloadTypeRegistry.playC2S().register(Pins.TYPE, Pins.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Pins.TYPE, (message, context) -> {
            var session = sessions.get(context.player().connection);
            if (session != null) {
                session.keys = message.ids().stream().filter(k -> k.matches("(fixed|[0-9]{1,19})/[a-z0-9_-]{1,48}"))
                        .distinct().limit(4).toList();
            }
        });
        // No signal from a legacy client means no session and no native packets.
        ServerPlayNetworking.registerGlobalReceiver(Visibility.TYPE, (message, context) -> {
            var player = context.player();
            sessions.computeIfAbsent(player.connection, ignored -> new Session()).visible = message.visible();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> sessions.remove(handler));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> reload());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            sessions.clear();
            config = SidebarConfig.OFF;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) ->
                dispatcher.register(Commands.literal("bbsidebar").requires(source -> source.hasPermission(4))
                        .then(Commands.literal("reload").executes(ctx -> {
                            if (!reload()) {
                                ctx.getSource().sendFailure(Component.literal("Configuração inválida. Mantida a anterior."));
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("Placar recarregado."), true);
                            return 1;
                        }))));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int tick = server.getTickCount();
            if (tick % 5 != 0) return;
            for (var p : server.getPlayerList().getPlayers()) {
                var session = sessions.get(p.connection);
                if (session != null && p.connection.isAcceptingMessages()) session.tick(p, tick);
            }
        });
    }

    static boolean occupied(ServerPlayer player) {
        var scores = player.getScoreboard();
        if (scores.getDisplayObjective(DisplaySlot.SIDEBAR) != null) return true;
        var team = player.getTeam();
        var slot = team == null ? null : DisplaySlot.teamColorToSlot(team.getColor());
        return slot != null && scores.getDisplayObjective(slot) != null;
    }

    private static final class Session {
        boolean visible;
        List<String> keys = List.of();
        final NativeBoard board = new NativeBoard();
        final SidebarMoney wallet = new SidebarMoney();
        String balance = SidebarMoney.UNKNOWN;
        Map<String,String> data;
        int nextRead;

        void tick(ServerPlayer p, int tick) {
            if (!config.enabled()) {
                board.update(false, "", List.of(), p.connection::send);
                data = null;
                nextRead = tick;
                return;
            }
            if (tick - nextRead >= 0) {
                data = PortoData.read(p);
                nextRead = tick + 40;
            }
            if (data == null) {
                board.update(false, "", List.of(), p.connection::send);
                return;
            }
            if (!config.visible() || !visible || occupied(p) || data.isEmpty() || p.getTags().contains("bbg_league_active")
                    || p.getTags().contains("bbd_result_open")) {
                board.update(true, "", List.of(), p.connection::send);
                return;
            }
            if (config.lines().stream().anyMatch(line -> line.contains("{money}")))
                wallet.tick(p.getUUID(), tick, value -> balance = value);
            data.put("money", balance);
            var pins = config.lines().contains(MissionRows.SLOT) ? MissionRows.read(p, keys) : List.<String>of();
            board.tracking(!pins.isEmpty(), p.connection::send);
            board.update(true, config.title(), MissionRows.merge(config.render(data), pins), p.connection::send);
        }
    }
}
