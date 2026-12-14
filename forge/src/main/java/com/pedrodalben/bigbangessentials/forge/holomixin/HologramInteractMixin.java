package com.pedrodalben.bigbangessentials.forge.holomixin;

import com.pedrodalben.bigbangessentials.holograms.action.InteractionHandler;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class HologramInteractMixin {
    @Unique private static final java.lang.reflect.Field bbe$entityId =
        ObfuscationReflectionHelper.findField(ServerboundInteractPacket.class,"f_134030_");

    @Inject(method = {"handleInteract","m_6946_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void bbe$interact(ServerboundInteractPacket packet, CallbackInfo ci) throws IllegalAccessException {
        var player = ((ServerGamePacketListenerImpl)(Object)this).player;
        if (player != null && InteractionHandler.route(player,bbe$entityId.getInt(packet),packet)) ci.cancel();
    }
}
