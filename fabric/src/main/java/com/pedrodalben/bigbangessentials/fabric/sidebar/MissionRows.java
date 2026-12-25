package com.pedrodalben.bigbangessentials.fabric.sidebar;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

final class MissionRows {
    static final String SLOT = "{missions}";
    private static final Method LOOKUP = lookup();
    private static Method lookup() {
        try {
            return Class.forName("com.pedrodalben.bigminecraftaddons.mission.Missions", false,
                    MissionRows.class.getClassLoader()).getMethod("sidebarObjective", ServerPlayer.class, String.class);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return null;
        }
    }

    record Pin(String id, String title, String count, String hint) {}

    static List<String> read(ServerPlayer player, List<String> keys) {
        if (LOOKUP == null || keys.isEmpty()) return List.of();
        var pins = new ArrayList<Pin>();
        try {
            for (var key : keys) {
                if (LOOKUP.invoke(null, player, key) instanceof List<?> fields && fields.size() == 3) {
                    pins.add(new Pin(key, clean(fields.get(0)), clean(fields.get(1)), clean(fields.get(2))));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return List.of(); // The client retains its own tracker until we display validated rows.
        }
        return format(pins);
    }

    private static String clean(Object value) {
        return value.toString().replaceAll("§.", "").replace('&', '+').replaceAll("\\s+", " ").strip();
    }

    static List<String> format(List<Pin> pins) {
        if (pins.isEmpty()) return List.of();
        var first = pins.getFirst();
        var result = new ArrayList<String>();
        result.add("&6- Missão - &b" + first.count());
        wrap(result, first.title(), "&f", 5);
        String hint = first.hint();
        if (hint.contains("Resgatar") || hint.contains("Retirar")) {
            hint = hint.substring(Math.max(0, hint.indexOf("/jornada")));
        } else {
            hint = switch (first.id()) {
                case "fixed/visita_inicial" -> "Botão direito na guia";
                case "fixed/boas_vindas" -> "Celular → Jornada";
                case "fixed/parceiro" -> "Escolha seu inicial";
                default -> hint.split("(?<=\\.) ", 2)[0];
            };
        }
        if (hint.length() > 48) hint = "/jornada • Ver detalhes";
        wrap(result, hint, "&b", 2);
        for (int i = 1; i < pins.size(); i++) {
            var other = pins.get(i);
            int limit = Math.max(6, 26 - other.count().length());
            String title = other.title();
            if (title.length() > limit) title = title.substring(0, limit - 1).stripTrailing() + "…";
            result.add("&f" + title + " &b" + other.count());
        }
        return List.copyOf(result);
    }

    private static void wrap(List<String> rows, String text, String color, int maxLines) {
        while (!text.isBlank() && maxLines-- > 0) {
            int end = text.offsetByCodePoints(0, Math.min(26, text.codePointCount(0, text.length())));
            if (end < text.length()) {
                int space = text.lastIndexOf(' ', end);
                if (space > 10 && text.length() - space <= 26 * maxLines) end = space;
            }
            rows.add(color + text.substring(0, end).strip());
            text = text.substring(end).stripLeading();
        }
    }

    static List<String> merge(List<String> template, List<String> pins) {
        var rows = new ArrayList<>(template);
        int slot = rows.indexOf(SLOT);
        if (slot < 0) return rows;
        rows.remove(slot);
        // At GUI scale 2 the minimap caption reaches row 14 in a 960 x 640 window.
        while (rows.size() + pins.size() > 15
                || (!pins.isEmpty() && rows.size() + pins.size() > 13 && rows.contains(""))) {
            int blank = rows.lastIndexOf("");
            int removed = blank < 0 ? rows.size() - 1 : blank;
            rows.remove(removed);
            if (removed < slot) slot--;
        }
        rows.addAll(slot, pins);
        return List.copyOf(rows);
    }
}
