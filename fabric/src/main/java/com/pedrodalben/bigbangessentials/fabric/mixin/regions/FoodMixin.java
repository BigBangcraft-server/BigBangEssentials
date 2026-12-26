package com.pedrodalben.bigbangessentials.fabric.mixin.regions;

import com.pedrodalben.bigbangessentials.fabric.regions.Regions;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pedrodalben.bigbangessentials.economy.gems.wings.WingTrial;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FoodData.class)
abstract class FoodMixin {
    @Shadow private float exhaustionLevel;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"), require = 0)
    private void wingHeal(Player player, float base, Operation<Void> original) {
        original.call(player, player instanceof ServerPlayer server ? WingTrial.heal(server, base) : base);
    }

    // Keep vanilla regeneration, starvation and timers, including pending exhaustion on exit.
    @WrapMethod(method = "tick")
    private void spawnFood(Player player, Operation<Void> original) {
        if (!Regions.noHunger(player)) {
            original.call(player);
            return;
        }
        float previous = exhaustionLevel;
        exhaustionLevel = 0;
        try {
            original.call(player);
        } finally {
            exhaustionLevel = previous;
        }
    }
}
