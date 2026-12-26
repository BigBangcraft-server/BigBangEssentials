package com.pedrodalben.bigbangessentials.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pedrodalben.bigbangessentials.economy.gems.wings.WingActions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FireworkRocketItem.class)
abstract class WingRocketMixin {
    @WrapOperation(method="use", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
    private void wingConsume(ItemStack stack, int count, LivingEntity entity, Operation<Void> original) {
        if (count == 1 && entity instanceof ServerPlayer p && WingActions.saveRocket(p,stack)) {
            p.inventoryMenu.sendAllDataToRemote();
            return;
        }
        original.call(stack,count,entity);
    }
}
