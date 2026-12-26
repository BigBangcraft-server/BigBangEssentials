package com.pedrodalben.bigbangessentials.fabric.mixin.natural;

import com.cobblemon.mod.common.api.events.entity.SpawnEvent;
import com.pedrodalben.bigbangessentials.economy.gems.wings.NaturalIsolation;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "io.github.stainlessstasis.cobblemon_spawn_alerts.core.CobblemonSpawnAlerts", remap = false)
abstract class PrivateAlerts {
    @Inject(method = "lambda$initServer$2(Lcom/cobblemon/mod/common/api/events/entity/SpawnEvent;)Lkotlin/Unit;",
            at = @At("HEAD"), cancellable = true)
    private static void privateAlert(SpawnEvent<?> event, CallbackInfoReturnable<kotlin.Unit> result) {
        if (NaturalIsolation.restricted(event.getEntity(), null)) result.setReturnValue(kotlin.Unit.INSTANCE);
    }
}
