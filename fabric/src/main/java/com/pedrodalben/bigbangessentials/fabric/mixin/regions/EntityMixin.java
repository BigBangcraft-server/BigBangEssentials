package com.pedrodalben.bigbangessentials.fabric.mixin.regions;

import com.pedrodalben.bigbangessentials.fabric.regions.Regions;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class EntityMixin {
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void spawnCollision(Entity other, CallbackInfo ci) {
        if (Regions.noPush((Entity)(Object)this, other)) ci.cancel();
    }
}
