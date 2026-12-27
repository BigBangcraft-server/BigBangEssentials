package com.pedrodalben.bigbangessentials.fabric.mixin;

import com.pedrodalben.bigbangessentials.fabric.regions.LeafDecay;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LeavesBlock.class)
abstract class LeavesMixin {
    @Inject(method = "tick", at = @At("RETURN"))
    private void afterDistanceUpdate(BlockState before, ServerLevel level, BlockPos pos,
                                     RandomSource random, CallbackInfo ci) {
        LeafDecay.updated(level, pos, before);
    }
}
