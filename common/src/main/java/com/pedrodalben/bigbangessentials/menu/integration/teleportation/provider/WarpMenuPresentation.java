package com.pedrodalben.bigbangessentials.menu.integration.teleportation.provider;

import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

/** Presentation only; keys remain the existing warp command identifiers. */
public final class WarpMenuPresentation {
    private final JsonObject entries;

    private WarpMenuPresentation(JsonObject entries) {
        this.entries = entries;
    }

    public static WarpMenuPresentation fromConfig(JsonObject config) {
        return new WarpMenuPresentation(object(object(object(config, "teleportation"), "warpSettings"), "menuEntries"));
    }

    public record Display(String icon, String title, String description, String dimension) {}

    public Display resolve(String id, String world) {
        JsonObject entry = object(entries, id);
        String icon = text(entry, "icon", "minecraft:compass");
        ResourceLocation itemId = ResourceLocation.tryParse(icon);
        if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)
                || BuiltInRegistries.ITEM.get(itemId) == Items.AIR) icon = "minecraft:compass";
        String fallbackTitle = id.replace('_', ' ').replace('-', ' ');
        if (!fallbackTitle.isEmpty()) fallbackTitle = Character.toUpperCase(fallbackTitle.charAt(0)) + fallbackTitle.substring(1);
        String dimension = text(entry, "dimension", friendlyDimension(world));
        String description = text(entry, "description", "Destino do servidor.");
        if (!dimension.isBlank() && (entry.has("dimension") || world != null && !world.equals("minecraft:overworld"))) {
            description += " • " + dimension;
        }
        return new Display(icon, text(entry, "title", fallbackTitle), description, dimension);
    }

    private static String friendlyDimension(String world) {
        if (world == null) return "";
        return switch (world) {
            case "minecraft:overworld" -> "Mundo principal";
            case "minecraft:the_nether" -> "Nether";
            case "minecraft:the_end" -> "O End";
            default -> "Outra dimensão";
        };
    }

    private static JsonObject object(JsonObject parent, String key) {
        return parent != null && parent.has(key) && parent.get(key).isJsonObject()
                ? parent.getAsJsonObject(key) : new JsonObject();
    }

    private static String text(JsonObject entry, String key, String fallback) {
        if (!entry.has(key) || !entry.get(key).isJsonPrimitive() || !entry.getAsJsonPrimitive(key).isString()) return fallback;
        String value = entry.get(key).getAsString().strip().replace('\r', ' ').replace('\n', ' ').replace('\t', ' ');
        return value.isEmpty() ? fallback : value;
    }
}
