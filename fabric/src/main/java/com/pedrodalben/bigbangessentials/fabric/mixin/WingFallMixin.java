package com.pedrodalben.bigbangessentials.fabric.mixin;

import com.pedrodalben.bigbangessentials.economy.gems.wings.WingActions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(LivingEntity.class)
abstract class WingFallMixin {
    @ModifyArg(method="causeFallDamage", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"), index=1)
    private float wingFall(float amount) {
        return (Object)this instanceof ServerPlayer p ? WingActions.fall(p,amount) : amount;
    }
}
