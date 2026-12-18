package com.pedrodalben.bigbangessentials.vip;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VipPortableAccessTest {
    @Test void accessIsRecheckedForPermissionAndActivity() {
        var player = mock(ServerPlayer.class);
        var id = UUID.randomUUID();
        when(player.getUUID()).thenReturn(id);
        try (MockedStatic<PermissionAPI> permissions = mockStatic(PermissionAPI.class);
             MockedStatic<VipActivityGuard> activity = mockStatic(VipActivityGuard.class)) {
            assertFalse(VipPortableAccess.allowed(player, "bigbangessentials.loom"));
            permissions.when(() -> PermissionAPI.hasPermission(id, "bigbangessentials.loom")).thenReturn(true);
            assertTrue(VipPortableAccess.allowed(player, "bigbangessentials.loom"));
            activity.when(() -> VipActivityGuard.blocked(player)).thenReturn(true);
            assertFalse(VipPortableAccess.allowed(player, "bigbangessentials.loom"));
            permissions.when(() -> PermissionAPI.hasPermission(id, "bigbangessentials.loom")).thenReturn(false);
            activity.when(() -> VipActivityGuard.blocked(player)).thenReturn(false);
            assertFalse(VipPortableAccess.allowed(player, "bigbangessentials.loom"));
        }
    }
}
