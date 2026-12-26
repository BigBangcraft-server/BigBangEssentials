package com.pedrodalben.bigbangessentials.fabric.mixin;

import com.pedrodalben.bigbangessentials.economy.gems.wings.WingTrial;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ServerPlayer.class)
abstract class WingSprintMixin {
    // 1.21.1 call immediately following Stats.SPRINT_ONE_CM, never combat or jumping.
    @ModifyArg(method = "checkMovementStatistics", at = @At(value = "INVOKE", ordinal = 3,
            target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V"), index = 0, require = 0)
    private float wingSprint(float amount) {
        return WingTrial.sprint((ServerPlayer)(Object)this, amount);
    }
}
