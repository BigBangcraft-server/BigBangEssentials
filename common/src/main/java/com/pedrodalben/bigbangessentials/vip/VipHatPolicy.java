package com.pedrodalben.bigbangessentials.vip;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** Avoid moving stored inventories into the armor slot or bypassing binding curse. */
public final class VipHatPolicy {
    private VipHatPolicy() {}

    public static boolean allowed(ItemStack held, ItemStack helmet, boolean creative) {
        return !held.isEmpty() && held.getCount() == 1
            && !held.has(DataComponents.CONTAINER)
            && !held.has(DataComponents.BUNDLE_CONTENTS)
            && !held.has(DataComponents.BLOCK_ENTITY_DATA)
            && (creative || helmet.isEmpty()
                || !EnchantmentHelper.has(helmet, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE));
    }
}
