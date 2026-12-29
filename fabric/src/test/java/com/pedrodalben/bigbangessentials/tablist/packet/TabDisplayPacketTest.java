package com.pedrodalben.bigbangessentials.tablist.packet;

import com.pedrodalben.bigbangessentials.tablist.config.TablistConfig;
import com.pedrodalben.bigbangessentials.tablist.feature.playerlist.PlayerListFormattingFeature;
import com.pedrodalben.bigbangessentials.tablist.feature.sorting.SortingFeature;
import com.pedrodalben.bigbangessentials.tablist.state.TabPlayerState;
import java.util.*;
import com.pedrodalben.bigbangessentials.economy.magnata.MagnataManager;
import com.pedrodalben.bigbangessentials.tags.TagManager;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TabDisplayPacketTest {
    @Test void rankedNamesSurviveVanillaCodec() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var config = new TablistConfig();
        config.tablist.playerList.defaultFormat = "{prefix}{suffix} {tag}{name}{afk}";
        config.tablist.sorting.rules = List.of("GROUP_PRIORITY:diretor,campeao,default", "NAME_ASC");
        var names = new PlayerListFormattingFeature();
        var sort = new SortingFeature();
        names.loadConfig(config);
        sort.loadConfig(config);
        String previous = "";
        for (String group : List.of("diretor", "campeao", "default")) {
            String prefix = switch (group) {
                case "diretor" -> "&8[&6&lDIRETOR&8] &r";
                case "campeao" -> "&6[Campeão]&r";
                default -> "&7[Iniciante]&r";
            };
            var player = mock(ServerPlayer.class);
            var id = UUID.randomUUID();
            when(player.getUUID()).thenReturn(id);
            when(player.getName()).thenReturn(Component.literal("Sample"));
            var state = new TabPlayerState(id, "Sample");
            String suffix = switch (group) {
                case "diretor" -> " &b[Maré]&r";
                case "campeao" -> " &d[Aurora]&r";
                default -> "";
            };
            state.setSuffix(suffix);
            state.setPrefix(prefix);
            state.setPrimaryGroup(group);
            var adapter = mock(TabPacketAdapter.class);
            names.updatePlayer(player, state, null, adapter, null);
            var value = org.mockito.ArgumentCaptor.forClass(Component.class);
            verify(adapter).updateDisplayName(eq(player), eq(id), value.capture());
            var packet = NeoForgeTabPacketAdapter.displayPacket(id, value.getValue(), RegistryAccess.EMPTY);
            assertEquals(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), packet.actions());
            assertEquals(id, packet.entries().getFirst().profileId());
            assertEquals((prefix + suffix).replace('&', '§') + " Sample", packet.entries().getFirst().displayName().getString());
            String team = sort.generateSortString(player, state);
            assertTrue(team.compareTo(previous) > 0);
            previous = team;
        }
    }
    @Test void delayedViewersReceiveInitialAndChangedSuffix() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var config = new TablistConfig();
        config.tablist.performance.maxPacketUpdatesPerTick = 1;
        config.tablist.playerList.defaultFormat = "{prefix}{suffix} {tag}{name}{afk}";
        var server = mock(net.minecraft.server.MinecraftServer.class);
        var list = mock(net.minecraft.server.players.PlayerList.class);
        when(server.getPlayerList()).thenReturn(list);
        var adapter = mock(TabPacketAdapter.class);
        var coordinator = new com.pedrodalben.bigbangessentials.tablist.update.TablistUpdateCoordinator(
                adapter, new com.pedrodalben.bigbangessentials.tablist.render.TabAnimationRegistry());
        coordinator.registerFeature(new PlayerListFormattingFeature());
        var players = new ArrayList<ServerPlayer>();
        when(list.getPlayers()).thenReturn(players);
        for (String name : List.of("One", "Two", "Three")) {
            var player = mock(ServerPlayer.class);
            var id = UUID.randomUUID();
            when(player.getUUID()).thenReturn(id);
            when(player.getName()).thenReturn(Component.literal(name));
            when(list.getPlayer(id)).thenReturn(player);
            players.add(player);
            coordinator.onPlayerJoin(player);
        }
        coordinator.loadConfig(config);
        var first = players.getFirst();
        var state = coordinator.getPlayerState(first.getUUID());
        state.setPrefix("&7[Iniciante]&r");
        state.setSuffix(" &6[Farol]&r");
        for (int i = 0; i < 6; i++) coordinator.tick(server);
        assertEquals(0, coordinator.getBacklogSize());
        for (var viewer : players) {
            verify(adapter).updateDisplayName(viewer, first.getUUID(), Component.literal("§7[Iniciante]§r §6[Farol]§r One"));
        }
        state.setSuffix(" &d[Aurora]&r");
        state.markDirty(com.pedrodalben.bigbangessentials.tablist.state.TabDirtyFlag.PLAYER_LIST_NAME);
        coordinator.tick(server);
        coordinator.tick(server);
        for (var viewer : players) {
            verify(adapter).updateDisplayName(viewer, first.getUUID(), Component.literal("§7[Iniciante]§r §d[Aurora]§r One"));
        }
    }

    @Test void combinedBadgesSurviveReconnectAndHolderChanges() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var config = new TablistConfig();
        var rows = config.tablist.playerList;
        rows.defaultFormat = "{tag}{name}{afk}";
        rows.combineRoleTags = true;
        rows.hiddenTitles = List.of("[Iniciante]", "[Aprendiz]", "[Desafiante]", "[Veterano]", "[Campeão]");
        var names = new PlayerListFormattingFeature();
        names.loadConfig(config);
        var id = UUID.randomUUID();
        var player = mock(ServerPlayer.class);
        when(player.getUUID()).thenReturn(id);
        when(player.getName()).thenReturn(Component.literal("Sample"));
        var state = new TabPlayerState(id, "Sample");
        var manager = mock(MagnataManager.class);
        var tags = mock(TagManager.class);
        try (var mm = mockStatic(MagnataManager.class); var tm = mockStatic(TagManager.class)) {
            mm.when(MagnataManager::getInstance).thenReturn(manager);
            tm.when(TagManager::getInstance).thenReturn(tags);
            when(manager.isEnabled()).thenReturn(true);
            for (String rank : rows.hiddenTitles) {
                state.setPrefix("&6" + rank + "&r ");
                assertEquals("Sample", selfRow(names, player, state));
            }
            state.setTag("&d[Builder]");
            when(tags.getSelectedChatTag(player)).thenReturn("&d[Builder] §r");
            assertEquals("[Builder] Sample", selfRow(names, player, state));
            when(tags.getSelectedChatTag(player)).thenReturn("");
            assertEquals("Sample", selfRow(names, player, state));
            state.setPrefix("&8[&6&lDIRETOR&8] &r");
            state.setSuffix(" &b[Maré]&r");
            when(manager.getCurrentMagnataUuid()).thenReturn(id);
            assertEquals("[DIRETOR] [Maré] [Magnata] Sample", selfRow(names, player, state));
            names.onQuit(player, mock(TabPacketAdapter.class));
            assertEquals("[DIRETOR] [Maré] [Magnata] Sample", selfRow(names, player, state));
            when(manager.getCurrentMagnataUuid()).thenReturn(UUID.randomUUID());
            assertEquals("[DIRETOR] [Maré] Sample", selfRow(names, player, state));
        }
    }

    private String selfRow(PlayerListFormattingFeature names, ServerPlayer player, TabPlayerState state) {
        var adapter = mock(TabPacketAdapter.class);
        names.updatePlayer(player, state, null, adapter, null);
        var value = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(adapter).updateDisplayName(eq(player), eq(state.getUuid()), value.capture());
        var packet = NeoForgeTabPacketAdapter.displayPacket(state.getUuid(), value.getValue(), RegistryAccess.EMPTY);
        return net.minecraft.ChatFormatting.stripFormatting(packet.entries().getFirst().displayName().getString())
                .replaceAll(" +", " ");
    }
}
