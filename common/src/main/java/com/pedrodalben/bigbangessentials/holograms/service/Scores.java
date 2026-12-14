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
        return board.listPlayerScores(objective).stream()
            .map(row -> Map.entry(row.owner(), row.value()))
            .filter(row -> !row.getKey().startsWith("#"))
            .sorted(Map.Entry.<String,Integer>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
            .limit(20).map(row -> row.getKey()+" · "+row.getValue()).toList();
    }

    public static boolean meets(ServerPlayer player, String name, int minimum) {
        var board = player.getScoreboard();
        var objective = board.getObjective(name);
        if (objective == null) return false;
        var score = board.getPlayerScoreInfo(player,objective);
        return score != null && score.value() >= minimum;
    }

    public static void capture(ServerPlayer player) {
        var server = player.getServer();
        if (server == null) return;
        server.execute(() -> {
            var board = server.getScoreboard();
            var objective = board.getObjective("bbe_captures");
            if (objective == null || objective.getCriteria().isReadOnly()) return;
            board.getOrCreatePlayerScore(player,objective).increment();
            LiveContent.invalidate("captures");
        });
    }
}
