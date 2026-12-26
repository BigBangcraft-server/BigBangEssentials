package com.pedrodalben.bigbangessentials.fabric.mixin.natural;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.pedrodalben.bigbangessentials.economy.gems.wings.NaturalIsolation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
abstract class PrivateWild {
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void visible(ServerPlayer viewer, CallbackInfoReturnable<Boolean> result) {
        if (NaturalIsolation.restricted((Entity)(Object)this, viewer)) result.setReturnValue(false);
    }

}

@Mixin(Projectile.class)
abstract class PrivateProjectile {
    @Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
    private void canHit(Entity target, CallbackInfoReturnable<Boolean> result) {
        if (NaturalIsolation.restricted(target, ((Projectile)(Object)this).getOwner())) result.setReturnValue(false);
    }
}

@Mixin(value = PokemonEntity.class, remap = false)
abstract class PrivateBattle {
    // Cobblemon overrides the Minecraft methods. Match intermediary and the named dev runtime.
    @Inject(method = {"method_31746", "shouldBeSaved"}, at = @At("HEAD"), cancellable = true)
    private void temporary(CallbackInfoReturnable<Boolean> result) {
        if (NaturalIsolation.restricted((Entity)(Object)this, null)) result.setReturnValue(false);
    }

    @Inject(method = {"method_5773", "tick"}, at = @At("HEAD"), cancellable = true)
    private void isolation(CallbackInfo result) {
        var pokemon = (PokemonEntity)(Object)this;
        if (!NaturalIsolation.restricted(pokemon, null) || pokemon.isBattling()) return;
        NaturalIsolation.check(pokemon);
        if (pokemon.isRemoved()) result.cancel();
    }

    @Inject(method = {"method_5992", "mobInteract"}, at = @At("HEAD"), cancellable = true)
    private void interact(Player viewer, net.minecraft.world.InteractionHand hand,
                          CallbackInfoReturnable<net.minecraft.world.InteractionResult> result) {
        if (NaturalIsolation.restricted((Entity)(Object)this, viewer))
            result.setReturnValue(net.minecraft.world.InteractionResult.FAIL);
    }

    @Inject(method = "canBattle", at = @At("HEAD"), cancellable = true)
    private void battle(Player viewer, CallbackInfoReturnable<Boolean> result) {
        if (NaturalIsolation.restricted((Entity)(Object)this, viewer)) result.setReturnValue(false);
    }
}

// Also protect Cobblemon hits dispatched independently of the vanilla ray trace.
@Mixin(value = com.cobblemon.mod.common.entity.pokeball.EmptyPokeBallEntity.class, remap = false)
abstract class PrivateBall {
    @Inject(method = {"method_7454", "onHitEntity"}, at = @At("HEAD"), cancellable = true)
    private void privateCapture(net.minecraft.world.phys.EntityHitResult hit, CallbackInfo callback) {
        if (NaturalIsolation.restricted(hit.getEntity(), ((Projectile)(Object)this).getOwner()))
            callback.cancel();
    }
}
