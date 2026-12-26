package com.pedrodalben.bigbangessentials.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pedrodalben.bigbangessentials.economy.gems.wings.WingTrial;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
abstract class WingBallMixin {
    @WrapOperation(method="use", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/Item;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;"))
    private InteractionResultHolder<ItemStack> wingUse(Item item, Level world, Player player, InteractionHand hand,
                                                        Operation<InteractionResultHolder<ItemStack>> original) {
        if (player instanceof ServerPlayer p && WingTrial.trackBall(p,item)) {
            var stack = (ItemStack)(Object)this;
            int count = stack.getCount();
            boolean consumed = false;
            try {
                var result = original.call(item,world,player,hand);
                consumed = result.getResult().consumesAction() && stack.getCount() == count - 1;
                return result;
            } finally { WingTrial.finishBall(p,consumed); }
        }
        return original.call(item,world,player,hand);
    }
}
