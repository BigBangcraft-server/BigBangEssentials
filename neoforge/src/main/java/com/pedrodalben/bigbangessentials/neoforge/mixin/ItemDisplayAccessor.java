package com.pedrodalben.bigbangessentials.neoforge.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Display.ItemDisplay.class)
public interface ItemDisplayAccessor {
    @Accessor("DATA_ITEM_STACK_ID")
    static EntityDataAccessor<net.minecraft.world.item.ItemStack> getItemStackId() {
        throw new AssertionError();
    }
}
