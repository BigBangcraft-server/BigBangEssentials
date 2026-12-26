package com.pedrodalben.bigbangessentials.fabric.mixin.natural;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.spawning.detail.*;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.cobblemon.mod.common.api.spawning.selection.FlatSpawnablePositionWeightedSelector;
import com.cobblemon.mod.common.api.spawning.selection.FlatSpawnablePositionWeightedSelector.SelectingSpawnInformation;
import com.cobblemon.mod.common.api.spawning.spawner.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.pedrodalben.bigbangessentials.economy.gems.wings.NaturalRoll;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PlayerSpawner.class, remap = false)
abstract class NaturalArea {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/api/spawning/spawner/Spawner;runForArea$default(Lcom/cobblemon/mod/common/api/spawning/spawner/Spawner;Lcom/cobblemon/mod/common/api/spawning/spawner/SpawningZoneInput;Ljava/lang/Integer;ILjava/lang/Object;)Ljava/util/List;"))
    private List<?> area(Spawner spawner, SpawningZoneInput zone, Integer count, int mask,
                         Object marker, Operation<List<?>> original) {
        return NaturalRoll.area(spawner,zone,() -> original.call(spawner,zone,count,mask,marker));
    }
}

@Mixin(value = FlatSpawnablePositionWeightedSelector.class, remap = false)
abstract class NaturalSelector {
    @WrapOperation(method = "selectSpawnAction", at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/api/spawning/selection/FlatSpawnablePositionWeightedSelector$SelectingSpawnInformation;chooseSpawnablePosition()Lcom/cobblemon/mod/common/api/spawning/position/SpawnablePosition;"), require = 2)
    private SpawnablePosition choose(SelectingSpawnInformation info, Operation<SpawnablePosition> original,
            @Local(index = 6) Map<SpawnDetail,SelectingSpawnInformation> details) {
        var adjusted = NaturalRoll.weights(info, details);
        var result = original.call(adjusted);
        if (adjusted != info) NaturalRoll.chosen(result);
        return result;
    }

    @Inject(method = "selectSpawnAction", at = @At("RETURN"))
    private void selected(CallbackInfoReturnable<SpawnAction<?>> result) {
        NaturalRoll.bind(result.getReturnValue());
    }
}

@Mixin(value = PokemonSpawnAction.class, remap = false)
abstract class NaturalCreation {
    @WrapMethod(method = "createEntity()Lcom/cobblemon/mod/common/entity/pokemon/PokemonEntity;")
    private PokemonEntity create(Operation<PokemonEntity> original) {
        return NaturalRoll.create((PokemonSpawnAction)(Object)this, () -> original.call());
    }

    @ModifyExpressionValue(method = "createEntity", at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/api/pokemon/PokemonProperties;copy()Lcom/cobblemon/mod/common/api/pokemon/PokemonProperties;"))
    private PokemonProperties copied(PokemonProperties properties) {
        NaturalRoll.copied(properties);
        return properties;
    }
}

@Mixin(value = PokemonProperties.class, remap = false)
abstract class NaturalShiny {
    @WrapOperation(method = "roll", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/cobblemon/mod/common/api/pokemon/PokemonProperties;checkRate(F)Z"))
    private boolean rate(PokemonProperties props, float base, Operation<Boolean> original, @Local(argsOnly = true) ServerPlayer player) {
        return original.call(props, NaturalRoll.shiny(props, player, base));
    }
}
