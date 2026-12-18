package com.pedrodalben.bigbangessentials.vip;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Abilities;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VipFlightTest {
    @Test void doesNotEnableFlightInAnActivityAndTracksVipFlight() {
        var player = mock(ServerPlayer.class);
        try (MockedStatic<VipActivityGuard> guard = mockStatic(VipActivityGuard.class)) {
            guard.when(() -> VipActivityGuard.blocked(player)).thenReturn(true);
            assertFalse(VipFlight.mayEnable(player));
            verify(player, never()).addTag("bbe_vip_flight");
            guard.when(() -> VipActivityGuard.blocked(player)).thenReturn(false);
            assertTrue(VipFlight.mayEnable(player));
            verify(player).addTag("bbe_vip_flight");
        }
    }

    @Test void revokesTrackedFlightWhenPermissionExpires() {
        var player = mock(ServerPlayer.class);
        var server = mock(MinecraftServer.class);
        var list = mock(PlayerList.class);
        var abilities = new Abilities();
        abilities.mayfly = true;
        abilities.flying = true;
        when(server.getPlayerList()).thenReturn(list);
        when(list.getPlayers()).thenReturn(List.of(player));
        when(player.getTags()).thenReturn(Set.of("bbe_vip_flight"));
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.getAbilities()).thenReturn(abilities);
        when(player.onGround()).thenReturn(true);
        try (MockedStatic<PermissionAPI> permissions = mockStatic(PermissionAPI.class)) {
            VipFlight.tick(server);
            assertFalse(abilities.mayfly);
            assertFalse(abilities.flying);
            verify(player).removeTag("bbe_vip_flight");
            verify(player).onUpdateAbilities();
        }
    }

    @Test void disablingTrackedFlightInTheAirStartsProtectedLanding() {
        var player = mock(ServerPlayer.class);
        var abilities = new Abilities();
        abilities.mayfly = true;
        abilities.flying = true;
        when(player.getTags()).thenReturn(Set.of("bbe_vip_flight"));
        when(player.getAbilities()).thenReturn(abilities);
        when(player.onGround()).thenReturn(false);
        assertTrue(VipFlight.disableSafely(player));
        assertFalse(abilities.mayfly);
        assertFalse(abilities.flying);
        verify(player).addTag("bbe_vip_landing");
        verify(player).addEffect(any(net.minecraft.world.effect.MobEffectInstance.class));
    }
}
