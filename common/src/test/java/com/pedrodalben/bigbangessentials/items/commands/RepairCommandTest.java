package com.pedrodalben.bigbangessentials.items.commands;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RepairCommandTest {
    @Test void rejectsEmptyUndamageableAndUndamagedItems() {
        var player = mock(ServerPlayer.class);
        var item = mock(ItemStack.class);
        when(player.getMainHandItem()).thenReturn(item);

        when(item.isEmpty()).thenReturn(true);
        assertFalse(RepairCommand.repairItem(player));
        when(item.isEmpty()).thenReturn(false);
        when(item.isDamageableItem()).thenReturn(false);
        assertFalse(RepairCommand.repairItem(player));
        when(item.isDamageableItem()).thenReturn(true);
        when(item.getDamageValue()).thenReturn(0);
        assertFalse(RepairCommand.repairItem(player));
        verify(item, never()).setDamageValue(anyInt());
    }

    @Test void repairsOnlyTheDamagedItemInTheMainHand() {
        var player = mock(ServerPlayer.class);
        var item = mock(ItemStack.class);
        when(player.getMainHandItem()).thenReturn(item);
        when(item.isDamageableItem()).thenReturn(true);
        when(item.getDamageValue()).thenReturn(12);
        when(item.getDisplayName()).thenReturn(Component.literal("Test"));
        when(player.getName()).thenReturn(Component.literal("Player"));

        assertTrue(RepairCommand.repairItem(player));
        verify(item).setDamageValue(0);
    }
}
