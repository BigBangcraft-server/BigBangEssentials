package com.pedrodalben.bigbangessentials.holograms.service;

import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.holograms.persistence.HologramPersistenceService;
import com.pedrodalben.bigbangessentials.holograms.render.TextDisplayMetadata;
import com.pedrodalben.bigbangessentials.util.Platform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HologramBatchTest {
    @Test
    void reconcilesOnceWhenReloadingAndLeavesRuntimeEntriesAlone() {
        var storage = mock(HologramPersistenceService.class);
        var manager = new BigBangHologramsManager(storage);
        var server = mock(MinecraftServer.class);
        var players = mock(PlayerList.class);
        var player = mock(ServerPlayer.class);
        var level = mock(ServerLevel.class);
        when(server.getPlayerList()).thenReturn(players);
        when(server.isSameThread()).thenReturn(true);
        when(server.getAllLevels()).thenReturn(List.of());
        when(players.getPlayers()).thenReturn(List.of(player));
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.level()).thenReturn(level);
        when(player.serverLevel()).thenReturn(level);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(player.chunkPosition()).thenReturn(new ChunkPos(0, 0));
        player.connection = mock(ServerGamePacketListenerImpl.class);
        var location = new HologramLocation(Level.OVERWORLD, 0, 60, 0);
        var definitions = IntStream.range(0, 30).mapToObj(i -> HologramDefinition.builder("test:p" + i)
            .location(location).lines(List.of("item " + i)).persistent(true).build()).toList();
        try (var platform = mockStatic(Platform.class); var metadata = mockStatic(TextDisplayMetadata.class)) {
            platform.when(Platform::getCurrentServer).thenReturn(server);
            manager.initialize();
            manager.createOrUpdate(HologramDefinition.builder("test:runtime").location(location)
                .lines(List.of("unchanged")).build());
            when(storage.loadAll()).thenReturn(definitions);
            clearInvocations(player);
            manager.reload();
            verify(player, times(1)).getX();
            assertEquals(31, manager.getStats().activeViewerEntries());
            clearInvocations(player.connection);
            manager.reload();
            verifyNoInteractions(player.connection);
            manager.savePersistent();
            verify(storage).saveAll(argThat(saved -> saved.size() == 30));
            when(storage.loadAll()).thenReturn(List.of());
            manager.reload();
            assertEquals(1, manager.getStats().activeViewerEntries());
            assertTrue(manager.exists("test:runtime"));
            verify(storage, never()).delete(anyString());
            manager.shutdown();
        }
    }
}
