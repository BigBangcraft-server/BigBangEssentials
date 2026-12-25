package com.pedrodalben.bigbangessentials.fabric.regions;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket.Action;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class NativeViewTest {
    @org.junit.jupiter.api.BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private final NativeView view = new NativeView();
    private final PlayerTeam team = new PlayerTeam(new Scoreboard(), "existing");
    private final List<ClientboundSetPlayerTeamPacket> packets = new ArrayList<>();

    private void members(String... names) {
        team.getPlayers().addAll(List.of(names));
        view.accept(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team, true));
    }

    private void update(String... targets) {
        packets.clear();
        view.apply("viewer", Set.of(targets), packets::add);
    }

    private ClientboundSetPlayerTeamPacket.Parameters changed() {
        assertEquals(1, packets.size());
        var packet = packets.getFirst();
        assertEquals("existing", packet.getName());
        assertNull(packet.getTeamAction());
        assertNull(packet.getPlayerAction());
        return packet.getParameters().orElseThrow();
    }

    @Test void keepsMetadataAndRestoresMostRecentRule() {
        team.setPlayerPrefix(Component.literal("VIP"));
        team.setColor(ChatFormatting.GREEN);
        team.setNameTagVisibility(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
        team.setAllowFriendlyFire(false);
        members("remote");
        update("remote");
        assertEquals("never", changed().getCollisionRule());
        assertEquals("VIP", changed().getPlayerPrefix().getString());
        assertEquals(ChatFormatting.GREEN, changed().getColor());
        assertEquals(team.getNameTagVisibility().name, changed().getNametagVisibility());
        assertEquals(team.packOptions(), changed().getOptions());
        update("remote");
        assertTrue(packets.isEmpty());
        team.setPlayerSuffix(Component.literal("AFK"));
        team.setCollisionRule(Team.CollisionRule.PUSH_OWN_TEAM);
        view.accept(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team, false));
        update("remote");
        assertEquals("AFK", changed().getPlayerSuffix().getString());
        update();
        assertEquals("pushOwnTeam", changed().getCollisionRule());
        assertEquals("AFK", changed().getPlayerSuffix().getString());
    }

    @Test void mixedTeamRemainsUnmodifiedAndAnExistingOverrideIsUndone() {
        members("remote","viewer");
        update("remote");
        assertEquals("pushOwnTeam", changed().getCollisionRule());
        view.accept(ClientboundSetPlayerTeamPacket.createPlayerPacket(team, "outside", Action.ADD));
        update("remote");
        assertEquals("always", changed().getCollisionRule());
        update("remote");
        assertTrue(packets.isEmpty());
        view.accept(ClientboundSetPlayerTeamPacket.createPlayerPacket(team, "outside", Action.REMOVE));
        update("remote");
        assertEquals("pushOwnTeam", changed().getCollisionRule());
    }

    @Test void temporaryTeamNeverClaimsAnAssignedMember() {
        update("remote");
        assertEquals(Action.ADD, packets.getFirst().getTeamAction());
        assertEquals(List.of("remote"), List.copyOf(packets.getFirst().getPlayers()));
        var temporary = packets.getFirst().getName();
        members("remote");
        update("remote");
        assertEquals(2, packets.size());
        assertEquals("existing", packets.getFirst().getName());
        assertNull(packets.getFirst().getPlayerAction());
        assertEquals(temporary, packets.getLast().getName());
        assertEquals(Action.REMOVE, packets.getLast().getTeamAction());
        view.accept(ClientboundSetPlayerTeamPacket.createRemovePacket(team));
        update();
        assertTrue(packets.isEmpty());
    }
}
