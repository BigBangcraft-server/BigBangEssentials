package com.pedrodalben.bigbangessentials.fabric.mixin.regions;

import com.pedrodalben.bigbangessentials.fabric.regions.Regions;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(FoodData.class)
abstract class FoodMixin {
    @Shadow private float exhaustionLevel;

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
