package com.pedrodalben.bigbangessentials.vip;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VipHatPolicyTest {
    @Test void permitsOneOrdinaryItemAndRejectsStackOrStoredInventory() {
        var held = mock(ItemStack.class);
        var helmet = mock(ItemStack.class);
        when(held.getCount()).thenReturn(1);
        when(helmet.isEmpty()).thenReturn(true);
        assertTrue(VipHatPolicy.allowed(held, helmet, false));
        when(held.getCount()).thenReturn(2);
        assertFalse(VipHatPolicy.allowed(held, helmet, false));
        when(held.getCount()).thenReturn(1);
        when(held.has(DataComponents.CONTAINER)).thenReturn(true);
        assertFalse(VipHatPolicy.allowed(held, helmet, false));
        when(held.has(DataComponents.CONTAINER)).thenReturn(false);
        when(held.has(DataComponents.BUNDLE_CONTENTS)).thenReturn(true);
        assertFalse(VipHatPolicy.allowed(held, helmet, false));
    }

    @Test void cannotRemoveBindingHelmetUnlessCreative() {
        var held = mock(ItemStack.class);
        var helmet = mock(ItemStack.class);
        when(held.getCount()).thenReturn(1);
        try (MockedStatic<EnchantmentHelper> enchantments = mockStatic(EnchantmentHelper.class)) {
            enchantments.when(() -> EnchantmentHelper.has(helmet, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)).thenReturn(true);
            assertFalse(VipHatPolicy.allowed(held, helmet, false));
            assertTrue(VipHatPolicy.allowed(held, helmet, true));
        }
    }
}
