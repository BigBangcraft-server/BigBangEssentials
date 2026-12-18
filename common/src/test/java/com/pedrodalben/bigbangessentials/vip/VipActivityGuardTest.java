package com.pedrodalben.bigbangessentials.vip;

import com.pedrodalben.bigbangessentials.util.Platform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VipActivityGuardTest {
    @Test void requiresServerThreadAndFailsClosedWhenLoadedIntegrationIsMissing() {
        var player = mock(ServerPlayer.class);
        var server = mock(MinecraftServer.class);
        when(player.getServer()).thenReturn(server);
        try (MockedStatic<Platform> platform = mockStatic(Platform.class)) {
            assertTrue(VipActivityGuard.blocked(null));
            assertTrue(VipActivityGuard.blocked(player));
            when(server.isSameThread()).thenReturn(true);
            assertFalse(VipActivityGuard.blocked(player));
            platform.when(() -> Platform.isModLoaded("bigbangdungeon")).thenReturn(true);
            assertTrue(VipActivityGuard.blocked(player));
        }
    }
}
