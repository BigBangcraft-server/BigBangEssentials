package com.pedrodalben.bigbangessentials.fabric.regions;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.HashSet;
import java.util.Set;

final class Claims {
    static boolean claimed(net.minecraft.server.level.ServerPlayer player, int x, int z) {
        return claimed(player.serverLevel(), x, z);
    }

    static boolean claimed(net.minecraft.server.level.ServerLevel level, int x, int z) {
        return FTBChunksAPI.api().getManager().getChunk(
                new dev.ftb.mods.ftblibrary.math.ChunkDimPos(level.dimension(), x, z)) != null;
    }

    static void listen() {
        ClaimedChunkEvent.After update = (source, chunk) -> {
            var team = chunk.getTeamData().getTeam();
            if (team.isServerTeam()) Regions.changed(team.getTeamId());
        };
        ClaimedChunkEvent.AFTER_CLAIM.register(update);
        ClaimedChunkEvent.AFTER_UNCLAIM.register(update);
    }

    static Set<Long> read(Selection rule) {
        var team = FTBTeamsAPI.api().getManager().getTeamByID(rule.team());
        if (team.isEmpty() || !team.get().isServerTeam())
            throw new IllegalArgumentException(rule.id() + ": equipe administrativa FTB não encontrada");
        var chunks = new HashSet<Long>();
        for (var claim : FTBChunksAPI.api().getManager().getOrCreateData(team.get()).getClaimedChunks()) {
            var pos = claim.getPos();
            long key = pos.chunkPos().toLong();
            if (pos.dimension().location().equals(rule.dimension())
                    && (rule.bounds() == null || rule.bounds().contains(key))) chunks.add(key);
        }
        return chunks;
    }
}
