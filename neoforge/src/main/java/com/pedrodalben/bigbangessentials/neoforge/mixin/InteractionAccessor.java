package com.pedrodalben.bigbangessentials.neoforge.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(net.minecraft.world.entity.Interaction.class)
public interface InteractionAccessor {

    @Accessor("DATA_WIDTH_ID")
    static EntityDataAccessor<Float> getWidth() {
        throw new AssertionError();
    }

    @Accessor("DATA_HEIGHT_ID")
    static EntityDataAccessor<Float> getHeight() {
        throw new AssertionError();
    }
}
