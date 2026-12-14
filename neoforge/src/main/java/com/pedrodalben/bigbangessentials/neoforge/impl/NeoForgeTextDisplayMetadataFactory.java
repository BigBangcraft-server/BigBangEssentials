package com.pedrodalben.bigbangessentials.neoforge.impl;

import com.pedrodalben.bigbangessentials.neoforge.mixin.DisplayAccessor;
import com.pedrodalben.bigbangessentials.neoforge.mixin.TextDisplayAccessor;
import com.pedrodalben.bigbangessentials.holograms.render.RenderSnapshot;
import com.pedrodalben.bigbangessentials.holograms.render.VirtualTextDisplayMetadataFactory;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Display;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import com.pedrodalben.bigbangessentials.neoforge.mixin.EntityAccessor;
import com.pedrodalben.bigbangessentials.neoforge.mixin.InteractionAccessor;
import com.pedrodalben.bigbangessentials.holograms.api.HologramContentType;
import com.pedrodalben.bigbangessentials.holograms.render.ObjectDisplayContent;
import com.pedrodalben.bigbangessentials.neoforge.mixin.ItemDisplayAccessor;
import com.pedrodalben.bigbangessentials.neoforge.mixin.BlockDisplayAccessor;

public final class NeoForgeTextDisplayMetadataFactory implements VirtualTextDisplayMetadataFactory {
    @Override
    public List<SynchedEntityData.DataValue<?>> createMetadata(RenderSnapshot snapshot) {
        return updateMetadata(null,snapshot);
    }

    @Override
    public List<SynchedEntityData.DataValue<?>> updateMetadata(RenderSnapshot previous, RenderSnapshot snapshot) {
        List<SynchedEntityData.DataValue<?>> values = new ArrayList<>();
        if (snapshot.hit() != null) {
            values.add(dataValue(InteractionAccessor.getWidth(), snapshot.hit().width()));
            values.add(dataValue(InteractionAccessor.getHeight(), snapshot.hit().height()));
            return values;
        }
        var style = snapshot.style();
        if (previous != null && snapshot.object() == null && previous.style().equals(style)
            && previous.textFlags() == snapshot.textFlags() && previous.textOpacity() == snapshot.textOpacity()
            && previous.backgroundColor() == snapshot.backgroundColor() && previous.lineWidth() == snapshot.lineWidth()
            && previous.billboard() == snapshot.billboard() && previous.viewRange() == snapshot.viewRange()
            && previous.scale() == snapshot.scale()) {
            values.add(dataValue(TextDisplayAccessor.getDataTextId(), snapshot.text() != null ? snapshot.text() : Component.empty()));
            return values;
        }
        values.add(dataValue(DisplayAccessor.getBrightness(), style.brightness()));
        values.add(dataValue(DisplayAccessor.getGlow(), style.glow()));
        values.add(dataValue(EntityAccessor.getSharedFlags(), (byte)(style.glow() < 0 ? 0 : 0x40)));
        values.add(dataValue(DisplayAccessor.getDuration(), style.duration()));
        values.add(dataValue(DisplayAccessor.getStart(), 0));
        values.add(dataValue(DisplayAccessor.getRotation(), style.rotation()));
        values.add(dataValue(DisplayAccessor.getTranslation(), style.translation(snapshot)));
        if (snapshot.object() == null) {
            values.add(dataValue(TextDisplayAccessor.getDataTextId(), snapshot.text() != null ? snapshot.text() : Component.empty()));
            values.add(dataValue(TextDisplayAccessor.getDataLineWidthId(), snapshot.lineWidth()));
            values.add(dataValue(TextDisplayAccessor.getDataTextOpacityId(), snapshot.textOpacity()));
            values.add(dataValue(TextDisplayAccessor.getDataBackgroundColorId(), snapshot.backgroundColor()));
            values.add(dataValue(TextDisplayAccessor.getDataStyleFlagsId(), (byte)(snapshot.textFlags() | style.alignment())));
        } else if (previous != null && previous.object() == snapshot.object()) {
            // Only the transform changed. Reuse the client's item data or block state.
        } else if (snapshot.object().contentType() == HologramContentType.BLOCK) {
            values.add(dataValue(BlockDisplayAccessor.getBlockStateId(), ObjectDisplayContent.block(snapshot.object())));
        } else {
            values.add(dataValue(ItemDisplayAccessor.getItemStackId(), ObjectDisplayContent.item(snapshot.object())));
        }
        values.add(dataValue(DisplayAccessor.getDataBillboardConstraintsId(), billboardId(snapshot.billboard())));
        values.add(dataValue(DisplayAccessor.getDataViewRangeId(), snapshot.viewRange()));
        values.add(dataValue(DisplayAccessor.getDataScaleId(), style.scale(snapshot.scale())));
        return values;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> SynchedEntityData.DataValue<?> dataValue(EntityDataAccessor<?> accessor, T value) {
        return SynchedEntityData.DataValue.create((EntityDataAccessor) accessor, value);
    }

    private static byte billboardId(Display.BillboardConstraints billboard) {
        return switch (billboard) {
            case FIXED -> 0;
            case VERTICAL -> 1;
            case HORIZONTAL -> 2;
            case CENTER -> 3;
        };
    }
}
