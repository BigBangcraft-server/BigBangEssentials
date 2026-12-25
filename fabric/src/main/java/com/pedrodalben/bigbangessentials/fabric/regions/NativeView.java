package com.pedrodalben.bigbangessentials.fabric.regions;

import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket.Action;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket.Parameters;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import net.minecraft.world.scores.Team.CollisionRule;

/** A client predicts only its own displacement. Suppress contact with the remote side in that view. */
public final class NativeView {
    private record Position(String dimension, boolean protectedHere) {}
    private static final Map<ServerGamePacketListenerImpl, NativeView> views = new WeakHashMap<>();
    private static Map<String, Position> previous = Map.of();

    private final Map<String, Parameters> original = new HashMap<>();
    private final Map<String, String> membership = new HashMap<>();
    private final Map<String, CollisionRule> overrides = new HashMap<>();
    private final Scoreboard scratch = new Scoreboard();
    private final PlayerTeam temporary = new PlayerTeam(scratch, "br" + UUID.randomUUID().toString().substring(0, 13));
    private boolean dirty = true;
    private boolean sending;
    private int skipped;

    static void reset() {
        views.clear();
        previous = Map.of();
    }

    public static void observe(ServerGamePacketListenerImpl connection, ClientboundSetPlayerTeamPacket packet) {
        var server = connection.player.getServer();
        if (server == null) return;
        if (!server.isSameThread()) {
            server.execute(() -> observe(connection, packet));
            return;
        }
        views.computeIfAbsent(connection, ignored -> new NativeView()).accept(packet);
    }

    void accept(ClientboundSetPlayerTeamPacket packet) {
        if (sending) return;
        var name = packet.getName();
        if (packet.getTeamAction() == Action.REMOVE || packet.getTeamAction() == Action.ADD) {
            membership.values().removeIf(name::equals);
            original.remove(name);
            overrides.remove(name);
        }
        packet.getParameters().ifPresent(params -> {
            original.put(name, params);
            overrides.remove(name); // a fresh update supersedes the previous client-side rule
        });
        for (var member : packet.getPlayers()) {
            if (packet.getPlayerAction() == Action.ADD) {
                membership.put(member, name);
                temporary.getPlayers().remove(member); // vanilla already moved this entry
            } else if (packet.getPlayerAction() == Action.REMOVE) membership.remove(member, name);
        }
        dirty = true;
    }

    static void tick(MinecraftServer server) {
        var players = server.getPlayerList().getPlayers();
        var positions = new HashMap<String, Position>();
        boolean any = false;
        for (var p : players) {
            var rule = Regions.at(p);
            boolean inside = rule != null && rule.noPush() && rule.nativeCollision();
            any |= inside;
            positions.put(p.getScoreboardName(), new Position(p.level().dimension().location().toString(), inside));
        }
        var before = previous;
        previous = any ? positions : Map.of();
        boolean changed = !previous.equals(before);
        if (!any && !changed) return;
        for (var p : players) {
            if (ServerPlayNetworking.canSend(p, Frame.TYPE)) continue;
            var view = views.computeIfAbsent(p.connection, ignored -> new NativeView());
            if (!changed && !view.dirty) continue;
            String viewer = p.getScoreboardName();
            var here = positions.get(viewer);
            var targets = new HashSet<String>();
            positions.forEach((name, there) -> {
                if (!name.equals(viewer) && here.dimension.equals(there.dimension)
                        && (here.protectedHere || there.protectedHere)) targets.add(name);
            });
            view.apply(viewer, targets, p.connection::send);
        }
    }

    void apply(String viewer, Set<String> targets, Consumer<ClientboundSetPlayerTeamPacket> send) {
        dirty = false;
        sending = true;
        try {
            var wanted = new HashSet<String>();
            var unassigned = new HashSet<String>();
            for (String target : targets) {
                String team = membership.get(target);
                if (team == null) unassigned.add(target);
                else wanted.add(team);
            }
            // A rule belongs to an entire team. Never extend it to bystanders or mobs.
            int total = wanted.size();
            membership.forEach((member, team) -> {
                if (!member.equals(viewer) && !targets.contains(member)) wanted.remove(team);
            });
            skipped = total - wanted.size();
            var updates = new HashSet<>(overrides.keySet());
            updates.addAll(wanted);
            for (var name : updates) {
                var params = original.get(name);
                if (params == null) continue;
                var base = CollisionRule.byName(params.getCollisionRule());
                var next = base;
                if (wanted.contains(name)) {
                    boolean same = name.equals(membership.get(viewer));
                    next = same && (base == CollisionRule.ALWAYS || base == CollisionRule.PUSH_OWN_TEAM)
                            ? CollisionRule.PUSH_OWN_TEAM : CollisionRule.NEVER;
                }
                if (next == overrides.getOrDefault(name, base)) continue;
                var copy = new PlayerTeam(scratch, name);
                copy.setDisplayName(params.getDisplayName());
                copy.setPlayerPrefix(params.getPlayerPrefix());
                copy.setPlayerSuffix(params.getPlayerSuffix());
                copy.setNameTagVisibility(Team.Visibility.byName(params.getNametagVisibility()));
                copy.setColor(params.getColor());
                copy.unpackOptions(params.getOptions());
                copy.setCollisionRule(next);
                send.accept(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(copy, false));
                if (next == base) overrides.remove(name);
                else overrides.put(name, next);
            }
            syncUnassigned(unassigned, send);
        } finally {
            sending = false;
        }
    }

    private boolean created;

    private void syncUnassigned(Set<String> names, Consumer<ClientboundSetPlayerTeamPacket> send) {
        if (names.isEmpty()) {
            if (created) send.accept(ClientboundSetPlayerTeamPacket.createRemovePacket(temporary));
            temporary.getPlayers().clear();
            created = false;
        } else if (!created) {
            temporary.setCollisionRule(CollisionRule.NEVER);
            temporary.setSeeFriendlyInvisibles(false);
            temporary.getPlayers().addAll(names);
            send.accept(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(temporary, true));
            created = true;
        } else {
            for (var old : Set.copyOf(temporary.getPlayers())) {
                if (!names.contains(old)) {
                    temporary.getPlayers().remove(old);
                    send.accept(ClientboundSetPlayerTeamPacket.createPlayerPacket(temporary, old, Action.REMOVE));
                }
            }
            for (var member : names) {
                if (temporary.getPlayers().add(member))
                    send.accept(ClientboundSetPlayerTeamPacket.createPlayerPacket(temporary, member, Action.ADD));
            }
        }
    }

    static int skippedTeams() {
        return views.values().stream().mapToInt(view -> view.skipped).sum();
    }
}
