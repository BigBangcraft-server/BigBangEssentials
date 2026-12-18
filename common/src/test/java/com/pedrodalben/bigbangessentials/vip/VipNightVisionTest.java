package com.pedrodalben.bigbangessentials.vip;

import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VipNightVisionTest {
    @Test void activityBlocksEnabling() {
        var player = mock(ServerPlayer.class);
        try (MockedStatic<VipActivityGuard> guard = mockStatic(VipActivityGuard.class)) {
            guard.when(() -> VipActivityGuard.blocked(player)).thenReturn(true);
            assertFalse(VipNightVision.enable(player));
            verify(player, never()).addTag("bbe_vip_nightvision");
        }
    }

    @Test void stoppingVipEffectDoesNotRemoveARegularVisiblePotion() {
        var player = mock(ServerPlayer.class);
        var potion = mock(MobEffectInstance.class);
        when(player.getTags()).thenReturn(Set.of("bbe_vip_nightvision"));
        when(player.getEffect(MobEffects.NIGHT_VISION)).thenReturn(potion);
        when(potion.isVisible()).thenReturn(true);
        assertTrue(VipNightVision.disable(player));
        verify(player, never()).removeEffect(MobEffects.NIGHT_VISION);
        verify(player).removeTag("bbe_vip_nightvision");
    }
}
