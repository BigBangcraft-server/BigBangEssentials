package com.pedrodalben.bigbangessentials.teleportation;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class HomeWarmupsTest {
    private MockedStatic<com.pedrodalben.bigbangessentials.config.ConfigManager> config;

    @BeforeEach void setupConfig() {
        config = Mockito.mockStatic(com.pedrodalben.bigbangessentials.config.ConfigManager.class);
        var instance = mock(com.pedrodalben.bigbangessentials.config.ConfigManager.class);
        config.when(com.pedrodalben.bigbangessentials.config.ConfigManager::getInstance).thenReturn(instance);
    }

    @AfterEach void closeConfig() { config.close(); }

    @Test void waitsForAllTicksWhileStationary() {
        var server = mock(MinecraftServer.class);
        var player = mock(ServerPlayer.class);
        var level = mock(Level.class);
        when(player.getServer()).thenReturn(server);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.level()).thenReturn(level);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(player.position()).thenReturn(Vec3.ZERO);
        when(player.isAlive()).thenReturn(true);
        var completed = new AtomicInteger();

        when(server.getTickCount()).thenReturn(100);
        HomeWarmups.start(player, 100, completed::incrementAndGet);
        when(server.getTickCount()).thenReturn(199);
        HomeWarmups.tick(server);
        assertEquals(0, completed.get());
        when(server.getTickCount()).thenReturn(200);
        HomeWarmups.tick(server);
        assertEquals(1, completed.get());
        HomeWarmups.tick(server);
        assertEquals(1, completed.get());
    }

    @Test void movingAndReturningDoesNotResumeTeleport() {
        var server = mock(MinecraftServer.class);
        var player = mock(ServerPlayer.class);
        var level = mock(Level.class);
        when(player.getServer()).thenReturn(server);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.level()).thenReturn(level);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(player.position()).thenReturn(Vec3.ZERO, new Vec3(1, 0, 0), Vec3.ZERO);
        when(player.isAlive()).thenReturn(true);
        var completed = new AtomicInteger();

        HomeWarmups.start(player, 100, completed::incrementAndGet);
        HomeWarmups.tick(server);
        when(server.getTickCount()).thenReturn(101);
        HomeWarmups.tick(server);
        assertEquals(0, completed.get());
    }
}
