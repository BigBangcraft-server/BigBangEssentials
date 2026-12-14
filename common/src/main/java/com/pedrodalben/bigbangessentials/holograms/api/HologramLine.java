package com.pedrodalben.bigbangessentials.holograms.api;

import net.minecraft.network.chat.Component;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.List;

public final class HologramLine {
    private final String text;
    private final Component component;
    private final HologramContentType contentType;
    private final double height;
    private final double offsetX;
    private final double offsetY;
    private final double offsetZ;
    private final float scale;
    private final String facing;
    private final String requiredPermission;
    private final Set<HologramFlag> flags;
    private final String animation;
    private final String itemId;
    private final String headOwner;
    private final String headTexture;
    private final String blockId;
    private final Extras extras;

    public record Extras(List<HologramAction> actions, String itemData, String condition) {
        public static final Extras EMPTY = new Extras(List.of(), "", "");
        public Extras {
            actions = actions == null ? List.of() : List.copyOf(actions);
            itemData = itemData == null ? "" : itemData;
            condition = condition == null ? "" : condition;
        }
    }

    public Extras extras() { return extras; }

    public HologramLine withExtras(Extras value) {
        return new HologramLine(text, component, contentType, height, offsetX, offsetY, offsetZ, scale, facing,
            requiredPermission, flags, animation, itemId, headOwner, headTexture, blockId, value);
    }

    public HologramLine replaceContent(HologramLine line) {
        return new HologramLine(line.text, line.component, line.contentType,
            contentType == line.contentType ? height : line.height, offsetX, offsetY, offsetZ, scale, facing,
            requiredPermission, flags, animation, line.itemId, line.headOwner, line.headTexture, line.blockId,
            new Extras(extras.actions, line.extras.itemData, extras.condition));
    }


    private HologramLine(
        String text,
        Component component,
        HologramContentType contentType,
        double height,
        double offsetX,
        double offsetY,
        double offsetZ,
        float scale,
        String facing,
        String requiredPermission,
        Set<HologramFlag> flags,
        String animation,
        String itemId,
        String headOwner,
        String headTexture,
        String blockId, Extras extras
    ) {
        this.extras = extras == null ? Extras.EMPTY : extras;
        this.text = text;
        this.component = component;
        this.contentType = contentType == null ? HologramContentType.TEXT : contentType;
        this.height = height;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
        this.scale = scale;
        this.facing = facing;
        this.requiredPermission = requiredPermission == null ? "" : requiredPermission;
        this.flags = flags == null || flags.isEmpty()
            ? Collections.emptySet()
            : Collections.unmodifiableSet(EnumSet.copyOf(flags));
        this.animation = animation == null ? "" : animation;
        this.itemId = itemId == null ? "" : itemId;
        this.headOwner = headOwner == null ? "" : headOwner;
        this.headTexture = headTexture == null ? "" : headTexture;
        this.blockId = blockId == null ? "" : blockId;
    }

    public static HologramLine text(String text) {
        return new HologramLine(
            text == null ? "" : text, null,
            HologramContentType.TEXT,
            0.28, 0, 0, 0,
            1.0F, null, "",
            EnumSet.noneOf(HologramFlag.class), "",
            "", "", "", "", Extras.EMPTY);
    }

    public static HologramLine parse(String value) {
        if (value == null || !value.startsWith("#")) return text(value);
        int split = value.indexOf(':');
        if (split < 1 || split == value.length() - 1) return text(value);
        String payload = value.substring(split + 1).trim();
        return switch (value.substring(0, split)) {
            case "#ITEM" -> item(payload);
            case "#BLOCK" -> block(payload);
            case "#HEAD" -> head(payload);
            case "#SMALL_HEAD" -> text(payload, HologramContentType.SMALL_HEAD);
            default -> text(value);
        };
    }

    public static HologramLine block(String id) {
        return new HologramLine("", null, HologramContentType.BLOCK, 1.1, 0, 0, 0,
            1.0F, null, "", Set.of(), "", "", "", "", id, Extras.EMPTY);
    }

    public static HologramLine text(String text, HologramContentType type) {
        if (type == HologramContentType.BLOCK) return block(text);
        if (type == HologramContentType.ITEM) return item(text);
        if (type == null || type == HologramContentType.TEXT) return text(text);
        String value = text == null ? "" : text;
        boolean texture = value.length() > 16;
        return new HologramLine("", null, type, type == HologramContentType.SMALL_HEAD ? 0.55 : 1.1, 0, 0, 0, 1.0F, null, "", Set.of(),
            "", "", texture ? "" : value, texture ? value : "", "", Extras.EMPTY);
    }

    public static HologramLine component(Component component) {
        if (component == null) {
            throw new IllegalArgumentException("Hologram component cannot be null");
        }
        return new HologramLine(
            null, component,
            HologramContentType.TEXT,
            0.28, 0, 0, 0,
            1.0F, null, "",
            EnumSet.noneOf(HologramFlag.class), "",
            "", "", "", "", Extras.EMPTY);
    }

    public static HologramLine item(String itemId) {
        return new HologramLine(
            "", null,
            HologramContentType.ITEM,
            1.1, 0, 0, 0,
            1.0F, null, "",
            EnumSet.noneOf(HologramFlag.class), "",
            itemId == null ? "" : itemId, "", "", "", Extras.EMPTY);
    }

    public static HologramLine head(String ownerOrTexture) {
        return text(ownerOrTexture, HologramContentType.HEAD);
    }

    public boolean isComponent() {
        return component != null;
    }

    public String text() {
        return text;
    }

    public Component component() {
        return component;
    }

    public HologramContentType contentType() {
        return contentType;
    }

    public double height() {
        return height;
    }

    public double offsetX() {
        return offsetX;
    }

    public double offsetY() {
        return offsetY;
    }

    public double offsetZ() {
        return offsetZ;
    }

    public float scale() {
        return scale;
    }

    public String facing() {
        return facing;
    }

    public String requiredPermission() {
        return requiredPermission;
    }

    public Set<HologramFlag> flags() {
        return flags;
    }

    public String animation() {
        return animation;
    }

    public String itemId() {
        return itemId;
    }

    public String headOwner() {
        return headOwner;
    }

    public String headTexture() {
        return headTexture;
    }

    public String blockId() {
        return blockId;
    }

    public HologramLine withHeight(double height) {
        return new HologramLine(text, component, contentType, height, offsetX, offsetY, offsetZ,
            scale, facing, requiredPermission, flags, animation, itemId, headOwner, headTexture, blockId, extras);
    }

    public HologramLine withOffset(double offsetX, double offsetY, double offsetZ) {
        return new HologramLine(text, component, contentType, height, offsetX, offsetY, offsetZ,
            scale, facing, requiredPermission, flags, animation, itemId, headOwner, headTexture, blockId, extras);
    }

    public HologramLine withScale(float scale) {
        return new HologramLine(text, component, contentType, height, offsetX, offsetY, offsetZ,
            scale, facing, requiredPermission, flags, animation, itemId, headOwner, headTexture, blockId, extras);
    }

    public HologramLine withFacing(String facing) {
        return new HologramLine(text, component, contentType, height, offsetX, offsetY, offsetZ,
            scale, facing, requiredPermission, flags, animation, itemId, headOwner, headTexture, blockId, extras);
    }

    public HologramLine withRequiredPermission(String requiredPermission) {
        return new HologramLine(text, component, contentType, height, offsetX, offsetY, offsetZ,
            scale, facing, requiredPermission, flags, animation, itemId, headOwner, headTexture, blockId, extras);
    }

    public HologramLine withFlagAdded(HologramFlag flag) {
        Set<HologramFlag> newFlags = flags.isEmpty() ? EnumSet.noneOf(HologramFlag.class) : EnumSet.copyOf(flags);
        newFlags.add(flag);
        return new HologramLine(text, component, contentType, height, offsetX, offsetY, offsetZ,
            scale, facing, requiredPermission, newFlags, animation, itemId, headOwner, headTexture, blockId, extras);
    }

    public HologramLine withFlagRemoved(HologramFlag flag) {
        Set<HologramFlag> newFlags = flags.isEmpty() ? EnumSet.noneOf(HologramFlag.class) : EnumSet.copyOf(flags);
        newFlags.remove(flag);
        return new HologramLine(text, component, contentType, height, offsetX, offsetY, offsetZ,
            scale, facing, requiredPermission, newFlags, animation, itemId, headOwner, headTexture, blockId, extras);
    }

    public String persistentValue() {
        if (component != null) {
            return component.getString();
        }
        switch (contentType) {
            case ITEM:
                return "#ITEM:" + itemId;
            case HEAD:
                return "#HEAD:" + (headOwner.isEmpty() ? headTexture : headOwner);
            case BLOCK:
                return "#BLOCK:" + blockId;
            case SMALL_HEAD:
                return "#SMALL_HEAD:" + (headOwner.isEmpty() ? headTexture : headOwner);
            case TEXT:
            default:
                return text;
        }
    }
}
