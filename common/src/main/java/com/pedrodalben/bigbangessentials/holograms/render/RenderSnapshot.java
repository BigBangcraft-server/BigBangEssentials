package com.pedrodalben.bigbangessentials.holograms.render;

import com.pedrodalben.bigbangessentials.holograms.api.HologramLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;

import java.util.UUID;

public record RenderSnapshot(
    int entityId,
    UUID entityUuid,
    HologramLocation location,
    double offsetX,
    double offsetY,
    double offsetZ,
    Component text,
    int lineWidth,
    byte textOpacity,
    int backgroundColor,
    byte textFlags,
    float viewRange,
    Display.BillboardConstraints billboard,
    float scale,
    com.pedrodalben.bigbangessentials.holograms.api.HologramLine object
) {
    public net.minecraft.world.entity.EntityType<?> entityType() {
        if (object == null) return net.minecraft.world.entity.EntityType.TEXT_DISPLAY;
        return object.contentType() == com.pedrodalben.bigbangessentials.holograms.api.HologramContentType.BLOCK
            ? net.minecraft.world.entity.EntityType.BLOCK_DISPLAY : net.minecraft.world.entity.EntityType.ITEM_DISPLAY;
    }
}
