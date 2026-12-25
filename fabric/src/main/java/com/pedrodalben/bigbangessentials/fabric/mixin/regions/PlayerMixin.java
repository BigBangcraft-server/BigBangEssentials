package com.pedrodalben.bigbangessentials.fabric.mixin.regions;

import com.pedrodalben.bigbangessentials.fabric.regions.Regions;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class PlayerMixin {
    @Inject(method = "causeFoodExhaustion", at = @At("HEAD"), cancellable = true)
    private void spawnExhaustion(float amount, CallbackInfo ci) {
        if (Regions.noHunger((Player)(Object)this)) ci.cancel();
    }
}
