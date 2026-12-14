package com.pedrodalben.bigbangessentials.holograms.persistence;

import com.google.gson.*;
import com.pedrodalben.bigbangessentials.holograms.api.*;
import java.util.*;

public final class PageCodec {
    private static final Gson GSON = new Gson();

    private PageCodec() {}

    private record SavedLine(String value, double height, double x, double y, double z, float scale,
                             String facing, String permission, Set<HologramFlag> flags, boolean literal, HologramLine.Extras extras) {
        SavedLine(HologramLine line) {
            this(line.persistentValue(), line.height(), line.offsetX(), line.offsetY(), line.offsetZ(),
                line.scale(), line.facing(), line.requiredPermission(), line.flags(),
                line.contentType() == HologramContentType.TEXT, line.extras());
        }

        HologramLine restore() {
            HologramLine line = literal ? HologramLine.text(value) : HologramLine.parse(value);
            for (var flag : flags) line = line.withFlagAdded(flag);
            return line.withHeight(height).withOffset(x, y, z).withScale(scale)
                .withFacing(facing).withRequiredPermission(permission).withExtras(extras);
        }
    }

    private record SavedPage(List<SavedLine> lines, List<HologramAction> actions, int durationTicks,
                             String permission, Set<HologramFlag> flags) {}

    public static JsonArray write(List<HologramPage> pages) {
        JsonArray result = new JsonArray();
        for (var page : pages) {
            var lines = page.lines().stream().map(SavedLine::new).toList();
            result.add(GSON.toJsonTree(new SavedPage(lines, page.actions(), page.durationTicks(),
                page.requiredPermission(), page.flags())));
        }
        return result;
    }

    public static List<HologramPage> read(JsonArray pages) {
        List<HologramPage> result = new ArrayList<>();
        for (var element : pages) {
            if (element.isJsonArray()) {
                List<String> legacy = new ArrayList<>();
                for (var line : element.getAsJsonArray()) legacy.add(line.getAsString());
                result.add(HologramPage.ofLines(legacy));
            } else {
                SavedPage page = GSON.fromJson(element, SavedPage.class);
                result.add(new HologramPage(page.lines.stream().map(SavedLine::restore).toList(),
                    page.actions, page.durationTicks, page.permission, page.flags));
            }
        }
        return result;
    }
}
