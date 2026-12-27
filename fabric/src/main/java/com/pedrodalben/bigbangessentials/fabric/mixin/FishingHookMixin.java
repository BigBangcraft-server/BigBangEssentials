package com.pedrodalben.bigbangessentials.fabric.mixin;

import com.pedrodalben.bigbangessentials.jobs.listeners.JobsEventListener;
import com.pedrodalben.bigbangessentials.rankup.listener.RankupEventListener;
import com.pedrodalben.bigbangessentials.fabric.regions.Regions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.sugar.Local;

import java.util.List;

@Mixin(FishingHook.class)
public abstract class FishingHookMixin {
    @Shadow private int timeUntilLured;
    @Shadow @org.spongepowered.asm.mixin.Final private int lureSpeed;
    @org.spongepowered.asm.mixin.Unique private int wingBefore;

    @Inject(method="catchingFish", at=@At("HEAD"))
    private void wingBeforeWait(net.minecraft.core.BlockPos pos, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        wingBefore = timeUntilLured;
    }

    @Inject(method="catchingFish", at=@At("RETURN"))
    private void wingAfterWait(net.minecraft.core.BlockPos pos, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (wingBefore <= 0 && timeUntilLured > 0 && lureSpeed == 0)
            timeUntilLured = com.pedrodalben.bigbangessentials.economy.gems.wings.WingActions.fishing(
                    (FishingHook)(Object)this, timeUntilLured);
    }

    @Shadow public abstract net.minecraft.world.entity.player.Player getPlayerOwner();

    // Ignore protected players during ray tracing so the line can still reach water.
    @Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true, require = 1)
    private void bbe$filterPlayer(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (Regions.preventHook((FishingHook)(Object)this, target)) cir.setReturnValue(false);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 1)
    private void bbe$releasePlayer(CallbackInfo ci) {
        if (Regions.releaseHook((FishingHook)(Object)this)) ci.cancel();
    }

    // A reel packet can arrive before tick. Stop both pullEntity and client event 31.
    @Inject(method = "retrieve", at = @At("HEAD"), cancellable = true, require = 1)
    private void bbe$cancelPull(ItemStack rod, CallbackInfoReturnable<Integer> cir) {
        if (Regions.releaseHook((FishingHook)(Object)this)) cir.setReturnValue(0);
    }

    @Inject(
        method = "retrieve",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/advancements/critereon/FishingRodHookedTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/projectile/FishingHook;Ljava/util/Collection;)V"
        )
    )
    private void onHooked(ItemStack rod, CallbackInfoReturnable<Integer> cir, @Local List<ItemStack> list) {
        net.minecraft.world.entity.player.Player player = this.getPlayerOwner();
        if (player instanceof ServerPlayer serverPlayer) {
            JobsEventListener.onItemFished(serverPlayer, list);
            RankupEventListener.onItemFished(serverPlayer, list, false);
        }
    }
}
