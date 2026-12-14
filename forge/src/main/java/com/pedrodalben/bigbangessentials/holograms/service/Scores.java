package com.pedrodalben.bigbangessentials.holograms.service;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;

public final class Scores {
    private Scores() {}

    public static List<String> top(MinecraftServer server, String name) {
        var board = server.getScoreboard();
        var objective = board.getObjective(name);
        if (objective == null) return List.of("Placar indisponível: " + name);
        return board.getPlayerScores(objective).stream()
            .map(row -> Map.entry(row.getOwner(), row.getScore()))
            .filter(row -> !row.getKey().startsWith("#"))
            .sorted(Map.Entry.<String,Integer>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
            .limit(20).map(row -> row.getKey()+" · "+row.getValue()).toList();
    }

    public static boolean meets(ServerPlayer player, String name, int minimum) {
        var board = player.getScoreboard();
        var objective = board.getObjective(name);
        if (objective == null) return false;
        String nameKey = player.getScoreboardName();
        return board.hasPlayerScore(nameKey,objective) && board.getOrCreatePlayerScore(nameKey,objective).getScore() >= minimum;
    }

    public static void capture(ServerPlayer player) {
        var server = player.getServer();
        if (server == null) return;
        server.execute(() -> {
            var board = server.getScoreboard();
            var objective = board.getObjective("bbe_captures");
            if (objective == null || objective.getCriteria().isReadOnly()) return;
            board.getOrCreatePlayerScore(player.getScoreboardName(),objective).add(1);
            LiveContent.invalidate("captures");
        });
    }
}
