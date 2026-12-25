package com.pedrodalben.bigbangessentials.fabric.mixin.regions;

import com.pedrodalben.bigbangessentials.fabric.regions.NativeView;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class TeamPacketsMixin {
    // Mirror the viewer's actual vanilla + TAB memberships, including packets sent before JOIN.
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V",
            at = @At("RETURN"))
    private void bbe$observeTeam(Packet<?> packet, PacketSendListener callback, CallbackInfo ci) {
        if (packet instanceof ClientboundSetPlayerTeamPacket team
                && (Object)this instanceof ServerGamePacketListenerImpl connection)
            NativeView.observe(connection, team);
    }
}
