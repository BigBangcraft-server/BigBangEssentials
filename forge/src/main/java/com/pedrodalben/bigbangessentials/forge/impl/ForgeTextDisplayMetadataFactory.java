package com.pedrodalben.bigbangessentials.forge.impl;

import com.pedrodalben.bigbangessentials.holograms.render.RenderSnapshot;
import com.pedrodalben.bigbangessentials.holograms.render.VirtualTextDisplayMetadataFactory;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Display;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import com.pedrodalben.bigbangessentials.holograms.api.HologramContentType;
import com.pedrodalben.bigbangessentials.holograms.render.ObjectDisplayContent;

public final class ForgeTextDisplayMetadataFactory implements VirtualTextDisplayMetadataFactory {
    // Forge 1.20.1 uses SRG field names in distribution jars. Resolve each field only once.
    private static final EntityDataAccessor<?> DATA_TEXT_ID =
        accessor(Display.TextDisplay.class, "DATA_TEXT_ID", "f_268542_");
    private static final EntityDataAccessor<?> DATA_LINE_WIDTH_ID =
        accessor(Display.TextDisplay.class, "DATA_LINE_WIDTH_ID", "f_268476_");
    private static final EntityDataAccessor<?> DATA_TEXT_OPACITY_ID =
        accessor(Display.TextDisplay.class, "DATA_TEXT_OPACITY_ID", "f_268481_");
    private static final EntityDataAccessor<?> DATA_BACKGROUND_COLOR_ID =
        accessor(Display.TextDisplay.class, "DATA_BACKGROUND_COLOR_ID", "f_268494_");
    private static final EntityDataAccessor<?> DATA_STYLE_FLAGS_ID =
        accessor(Display.TextDisplay.class, "DATA_STYLE_FLAGS_ID", "f_268636_");
    private static final EntityDataAccessor<?> DATA_BLOCK_STATE_ID =
        accessor(Display.BlockDisplay.class, "DATA_BLOCK_STATE_ID", "f_268543_");
    private static final EntityDataAccessor<?> DATA_ITEM_STACK_ID =
        accessor(Display.ItemDisplay.class, "DATA_ITEM_STACK_ID", "f_268455_");
    private static final EntityDataAccessor<?> DATA_BILLBOARD_RENDER_CONSTRAINTS_ID =
        accessor(Display.class, "DATA_BILLBOARD_RENDER_CONSTRAINTS_ID", "f_268593_");
    private static final EntityDataAccessor<?> DATA_VIEW_RANGE_ID =
        accessor(Display.class, "DATA_VIEW_RANGE_ID", "f_268421_");
    private static final EntityDataAccessor<?> DATA_SCALE_ID =
        accessor(Display.class, "DATA_SCALE_ID", "f_268489_");

    private static final EntityDataAccessor<?> DATA_WIDTH_ID = accessor(net.minecraft.world.entity.Interaction.class, "DATA_WIDTH_ID", "f_271210_");
    private static final EntityDataAccessor<?> DATA_HEIGHT_ID = accessor(net.minecraft.world.entity.Interaction.class, "DATA_HEIGHT_ID", "f_271237_");
    private static final EntityDataAccessor<?> DATA_SHARED_FLAGS_ID = accessor(net.minecraft.world.entity.Entity.class, "DATA_SHARED_FLAGS_ID", "f_19805_");
    private static final EntityDataAccessor<?> DATA_BRIGHTNESS_OVERRIDE_ID = accessor(net.minecraft.world.entity.Display.class, "DATA_BRIGHTNESS_OVERRIDE_ID", "f_268599_");
    private static final EntityDataAccessor<?> DATA_GLOW_COLOR_OVERRIDE_ID = accessor(net.minecraft.world.entity.Display.class, "DATA_GLOW_COLOR_OVERRIDE_ID", "f_268687_");
    private static final EntityDataAccessor<?> DATA_LEFT_ROTATION_ID = accessor(net.minecraft.world.entity.Display.class, "DATA_LEFT_ROTATION_ID", "f_268693_");
    private static final EntityDataAccessor<?> DATA_TRANSLATION_ID = accessor(net.minecraft.world.entity.Display.class, "DATA_TRANSLATION_ID", "f_268598_");
    private static final EntityDataAccessor<?> DATA_INTERPOLATION_DURATION_ID = accessor(net.minecraft.world.entity.Display.class, "DATA_INTERPOLATION_DURATION_ID", "f_268449_");
    private static final EntityDataAccessor<?> DATA_INTERPOLATION_START_DELTA_TICKS_ID = accessor(net.minecraft.world.entity.Display.class, "DATA_INTERPOLATION_START_DELTA_TICKS_ID", "f_276329_");
    private static EntityDataAccessor<?> accessor(Class<?> owner, String named, String srg) {
        try {
            java.lang.reflect.Field field;
            try {
                field = owner.getDeclaredField(named);
            } catch (NoSuchFieldException ignored) {
                field = owner.getDeclaredField(srg);
            }
            field.setAccessible(true);
            return (EntityDataAccessor<?>) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot resolve " + owner.getName() + "." + named, e);
        }
    }

    @Override
    public List<SynchedEntityData.DataValue<?>> createMetadata(RenderSnapshot snapshot) {
        return updateMetadata(null,snapshot);
    }

    @Override
    public List<SynchedEntityData.DataValue<?>> updateMetadata(RenderSnapshot previous, RenderSnapshot snapshot) {
        List<SynchedEntityData.DataValue<?>> values = new ArrayList<>();
        if (snapshot.hit() != null) {
            values.add(dataValue(DATA_WIDTH_ID, snapshot.hit().width()));
            values.add(dataValue(DATA_HEIGHT_ID, snapshot.hit().height()));
            return values;
        }
        var style = snapshot.style();
        if (previous != null && snapshot.object() == null && previous.style().equals(style)
            && previous.textFlags() == snapshot.textFlags() && previous.textOpacity() == snapshot.textOpacity()
            && previous.backgroundColor() == snapshot.backgroundColor() && previous.lineWidth() == snapshot.lineWidth()
            && previous.billboard() == snapshot.billboard() && previous.viewRange() == snapshot.viewRange()
            && previous.scale() == snapshot.scale()) {
            values.add(dataValue(DATA_TEXT_ID, snapshot.text() != null ? snapshot.text() : Component.empty()));
            return values;
        }
        values.add(dataValue(DATA_BRIGHTNESS_OVERRIDE_ID, style.brightness()));
        values.add(dataValue(DATA_GLOW_COLOR_OVERRIDE_ID, style.glow()));
        values.add(dataValue(DATA_SHARED_FLAGS_ID, (byte)(style.glow() < 0 ? 0 : 0x40)));
        values.add(dataValue(DATA_INTERPOLATION_DURATION_ID, style.duration()));
        values.add(dataValue(DATA_INTERPOLATION_START_DELTA_TICKS_ID, 0));
        values.add(dataValue(DATA_LEFT_ROTATION_ID, style.rotation()));
        values.add(dataValue(DATA_TRANSLATION_ID, style.translation(snapshot)));
        if (snapshot.object() == null) {
            values.add(dataValue(DATA_TEXT_ID, snapshot.text() != null ? snapshot.text() : Component.empty()));
            values.add(dataValue(DATA_LINE_WIDTH_ID, snapshot.lineWidth()));
            values.add(dataValue(DATA_TEXT_OPACITY_ID, snapshot.textOpacity()));
            values.add(dataValue(DATA_BACKGROUND_COLOR_ID, snapshot.backgroundColor()));
            values.add(dataValue(DATA_STYLE_FLAGS_ID, (byte)(snapshot.textFlags() | style.alignment())));
        } else if (previous != null && previous.object() == snapshot.object()) {
            // Only the transform changed. Reuse the client's item data or block state.
        } else if (snapshot.object().contentType() == HologramContentType.BLOCK) {
            values.add(dataValue(DATA_BLOCK_STATE_ID, ObjectDisplayContent.block(snapshot.object())));
        } else {
            values.add(dataValue(DATA_ITEM_STACK_ID, ObjectDisplayContent.item(snapshot.object())));
        }
        values.add(dataValue(DATA_BILLBOARD_RENDER_CONSTRAINTS_ID, billboardId(snapshot.billboard())));
        values.add(dataValue(DATA_VIEW_RANGE_ID, snapshot.viewRange()));
        values.add(dataValue(DATA_SCALE_ID, style.scale(snapshot.scale())));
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
