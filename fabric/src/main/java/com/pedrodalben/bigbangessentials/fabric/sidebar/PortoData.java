package com.pedrodalben.bigbangessentials.fabric.sidebar;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;

/** Only server-side, public APIs. Missing optional data never becomes a synthetic zero. */
final class PortoData {
    private static final String MISSIONS = "com.pedrodalben.bigminecraftaddons.mission.Missions";
    private static final String STATE = "com.gitlab.srcmc.rctmod.api.data.sync.PlayerState";
    private static final Set<String> BADGES = Set.of("insignia_agua", "insignia_planta", "insignia_rocha",
            "insignia_eletrico", "insignia_fantasma", "insignia_sombrio");
    private static final Method PROGRESS = method(MISSIONS, "journeyProgress", true);
    private static final Method TEMP = method(MISSIONS, "temporaryInventory", true);
    private static final Method PROFILE = method(MISSIONS, "trainerRankSummary", true);
    private static final Method GET = method(STATE, "get", true);
    private static final Method CAP = method(STATE, "getLevelCap", false);

    private static Method method(String type, String name, boolean player) {
        try {
            for (var m : Class.forName(type, false, PortoData.class.getClassLoader()).getMethods()) {
                if (m.getName().equals(name) && (player ? m.getParameterCount() == 1
                        && m.getParameterTypes()[0].isAssignableFrom(ServerPlayer.class)
                        : m.getParameterCount() == 0)) return m;
            }
        } catch (ClassNotFoundException | LinkageError ignored) {}
        return null;
    }

    static Map<String,String> read(ServerPlayer p) {
        if (PROGRESS == null || TEMP == null) return null;
        var fields = new HashMap<String,String>();
        try {
            if (!(PROGRESS.invoke(null, p) instanceof Set<?> done) || !done.contains("porto_ativo"))
                return null;
            if (!Boolean.FALSE.equals(TEMP.invoke(null, p))) return Map.of();
            fields.put("badges", BADGES.stream().filter(done::contains).count() + "/" + BADGES.size());
            fields.put("chapter", chapter(done));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
        try {
            if (PROFILE != null && PROFILE.invoke(null, p) instanceof String profile) profile(fields, profile);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        try {
            if (GET != null && CAP != null && CAP.invoke(GET.invoke(null, p)) instanceof Number cap)
                fields.put("cap", Integer.toString(cap.intValue()));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        return fields;
    }

    static void profile(Map<String,String> out, String profile) {
        for (var section : profile.split("  •  ")) {
            var pair = section.split(" ", 2);
            if (pair.length != 2 || pair[1].isBlank()) continue;
            String key = switch (pair[0]) {
                case "Graduação" -> "rank";
                case "Medalhas" -> "medals";
                case "Elo" -> "elo";
                default -> "";
            };
            if (!key.isEmpty()) out.put(key, pair[1].replaceAll("[§&\\p{Cntrl}]", ""));
        }
    }

    static String chapter(Set<?> done) {
        if (done.contains("rota_54")) return "Depois da Liga";
        if (done.contains("rota_49")) return "A Liga";
        if (done.contains("rota_34")) return "Guardiões das Ruínas";
        if (done.contains("insignia_sombrio")) return "Seu ginásio";
        if (done.contains("rota_18")) return "De volta aos líderes";
        if (done.contains("licenca_porto")) return "Estradas abertas";
        return done.contains("treino_lago") ? "Duas insígnias" : "Primeiros passos";
    }
}
