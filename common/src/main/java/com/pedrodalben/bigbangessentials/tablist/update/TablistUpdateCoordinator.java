package com.pedrodalben.bigbangessentials.tablist.update;

import com.pedrodalben.bigbangessentials.tablist.config.TablistConfig;
import com.pedrodalben.bigbangessentials.tablist.feature.TablistFeature;
import com.pedrodalben.bigbangessentials.tablist.packet.TabPacketAdapter;
import com.pedrodalben.bigbangessentials.tablist.render.TabAnimationRegistry;
import com.pedrodalben.bigbangessentials.tablist.state.RenderedTabState;
import com.pedrodalben.bigbangessentials.tablist.state.TabDirtyFlag;
import com.pedrodalben.bigbangessentials.tablist.state.TabPlayerState;
import com.pedrodalben.bigbangessentials.tablist.state.TabPlayerStateResolver;
import com.pedrodalben.bigbangessentials.tablist.state.ViewerTargetState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;


public class TablistUpdateCoordinator {
    private static final Logger LOGGER = LoggerFactory.getLogger(TablistUpdateCoordinator.class);

    private final Map<UUID, TabPlayerState> playerStates = new ConcurrentHashMap<>();
    private final Map<UUID, RenderedTabState> renderedStates = new ConcurrentHashMap<>();

    private final Map<UUID, Map<UUID, ViewerTargetState>> viewerTargetStates = new ConcurrentHashMap<>();

    private final List<TablistFeature> features = new ArrayList<>();
    private final TabPacketAdapter packetAdapter;
    private final TabAnimationRegistry animationRegistry;

    private int maxUpdatesPerTick = 250;
    TabPlayerStateResolver stateResolver; // package-private for re-hydration access

    // Coalesce repeated changes without starving viewers beyond the first tick's budget.
    private final LinkedHashSet<QueuedUpdate> pendingQueue = new LinkedHashSet<>();

    public TablistUpdateCoordinator(TabPacketAdapter packetAdapter, TabAnimationRegistry animationRegistry) {
        this.packetAdapter = packetAdapter;
        this.animationRegistry = animationRegistry;
    }

    public void registerFeature(TablistFeature feature) {
        features.add(feature);
    }

    public void loadConfig(TablistConfig config) {
        this.maxUpdatesPerTick = config.tablist.performance.maxPacketUpdatesPerTick;
        this.stateResolver = new TabPlayerStateResolver(config);
        for (TablistFeature feature : features) {
            feature.loadConfig(config);
        }
    }

    public void tick(MinecraftServer server) {
        animationRegistry.tickAll();

        for (TablistFeature feature : features) {
            feature.tick(server, animationRegistry);
        }

        List<ServerPlayer> onlinePlayers = server.getPlayerList().getPlayers();
        int budget = maxUpdatesPerTick;

        List<UUID> dirty = new ArrayList<>();
        for (ServerPlayer player : onlinePlayers) {
            var state = playerStates.get(player.getUUID());
            if (state == null || !hasViewerRelevantDirtyFlags(state)) continue;
            dirty.add(player.getUUID());
            for (TablistFeature feature : features) {
                feature.updatePlayer(player, state, renderedStates.get(player.getUUID()), packetAdapter, animationRegistry);
            }
        }
        for (UUID target : dirty) {
            for (ServerPlayer viewer : onlinePlayers) {
                if (!target.equals(viewer.getUUID())) pendingQueue.add(new QueuedUpdate(viewer.getUUID(), target));
            }
            playerStates.get(target).clearDirtyFlags();
        }

        while (budget-- > 0 && !pendingQueue.isEmpty()) {
            var pair = pendingQueue.removeFirst();
            var viewer = server.getPlayerList().getPlayer(pair.viewerId);
            var target = server.getPlayerList().getPlayer(pair.targetId);
            var viewerState = playerStates.get(pair.viewerId);
            var targetState = playerStates.get(pair.targetId);
            if (viewer == null || target == null || viewerState == null || targetState == null) continue;
            var sent = viewerTargetStates.get(pair.viewerId).computeIfAbsent(pair.targetId,
                    id -> new ViewerTargetState(pair.viewerId, id));
            // Deferred pairs render current values. Per-viewer caches suppress unchanged packets.
            targetState.withFullRefresh(() -> {
                for (TablistFeature feature : features) {
                    feature.updateViewerTarget(viewer, target, viewerState, targetState, sent, packetAdapter, animationRegistry);
                }
            });
        }
    }

    private boolean hasViewerRelevantDirtyFlags(TabPlayerState state) {
        // HEADER_FOOTER is viewer-specific (processed in updatePlayer), not viewer-target.
        // But we must include it so the outer loop runs when only header/footer changed.
        return state.hasDirtyFlag(TabDirtyFlag.HEADER_FOOTER)
                || state.hasDirtyFlag(TabDirtyFlag.PLAYER_LIST_NAME)
                || state.hasDirtyFlag(TabDirtyFlag.NAME_TAG)
                || state.hasDirtyFlag(TabDirtyFlag.SORT_ORDER)
                || state.hasDirtyFlag(TabDirtyFlag.VISIBILITY)
                || state.hasDirtyFlag(TabDirtyFlag.LATENCY)
                || state.hasDirtyFlag(TabDirtyFlag.OBJECTIVE)
                || state.hasDirtyFlag(TabDirtyFlag.FULL);
    }

    public void onPlayerJoin(ServerPlayer player) {
        UUID uuid = player.getUUID();
        TabPlayerState state = new TabPlayerState(uuid, player.getName().getString());
        if (stateResolver != null) {
            stateResolver.hydrate(player, state);
        }
        // A new viewer also needs the display names and teams of existing players.
        playerStates.values().forEach(existing -> existing.markDirty(TabDirtyFlag.FULL));
        playerStates.put(uuid, state);
        renderedStates.put(uuid, new RenderedTabState(uuid));
        viewerTargetStates.put(uuid, new ConcurrentHashMap<>());
    }

    public void onPlayerQuit(ServerPlayer player) {
        UUID uuid = player.getUUID();
        playerStates.remove(uuid);
        renderedStates.remove(uuid);
        viewerTargetStates.remove(uuid);

        for (Map<UUID, ViewerTargetState> map : viewerTargetStates.values()) {
            map.remove(uuid);
        }

        pendingQueue.removeIf(q -> q.viewerId.equals(uuid) || q.targetId.equals(uuid));

        for (TablistFeature feature : features) {
            feature.onQuit(player, packetAdapter);
        }
    }

    public void clearAll() {
        playerStates.clear();
        renderedStates.clear();
        viewerTargetStates.clear();
        pendingQueue.clear();
    }

    public TabPlayerState getPlayerState(UUID uuid) {
        return playerStates.get(uuid);
    }

    public TabPlayerStateResolver getStateResolver() {
        return stateResolver;
    }

    public int getPlayerStatesCount() {
        return playerStates.size();
    }

    public int getBacklogSize() {
        return pendingQueue.size();
    }

    private record QueuedUpdate(UUID viewerId, UUID targetId) {}
}
