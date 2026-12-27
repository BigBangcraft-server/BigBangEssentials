package com.pedrodalben.bigbangessentials.fabric.regions;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class LeafDecay {
    private static final String PREFIX = "bigbangessentials.leaves.";
    private static final Direction[] SIDES = Direction.values();
    private static LeafDecay active;

    private record Area(ServerLevel level, long chunk) {}
    private record Pending(BlockState state, long due) {}
    private final LinkedHashMap<Area, LinkedHashMap<BlockPos, Pending>> areas = new LinkedHashMap<>();
    private final int delay, budget;
    private long tick;

    LeafDecay(int delay, int budget) {
        this.delay = Math.clamp(delay, 8, 100);
        this.budget = Math.clamp(budget, 1, 32);
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (!Boolean.getBoolean(PREFIX + "enabled")) return;
            if (List.of("bigbangregions", "flan", "openpartiesandclaims", "yawp", "griefdefender",
                    "cadmus", "goml", "landclaiming").stream().anyMatch(FabricLoader.getInstance()::isModLoaded)) {
                org.slf4j.LoggerFactory.getLogger(LeafDecay.class).warn("Proteção sem integração. Folhas em modo vanilla.");
                return;
            }
            active = new LeafDecay(Integer.getInteger(PREFIX + "delay", 12), Integer.getInteger(PREFIX + "budget", 12));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> active = null);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (active != null) active.drain(server.getAverageTickTimeNanos(), Regions::openForDecay);
        });
    }

    public static void updated(ServerLevel level, BlockPos pos, BlockState before) {
        if (active != null) active.observe(level, pos, before);
    }

    void observe(ServerLevel level, BlockPos pos, BlockState before) {
        if (before.getValue(LeavesBlock.PERSISTENT) || before.getValue(LeavesBlock.DISTANCE) >= 7
                || !before.is(BlockTags.LEAVES)) return;
        var state = level.getBlockState(pos);
        if (state != before.setValue(LeavesBlock.DISTANCE, 7) || !state.isRandomlyTicking()) return;
        var area = new Area(level, ChunkPos.asLong(pos));
        if (areas.size() >= 64 && !areas.containsKey(area)) return;
        var queue = areas.computeIfAbsent(area, ignored -> new LinkedHashMap<>());
        if (queue.size() < 128) queue.putIfAbsent(pos.immutable(), new Pending(state, tick + delay));
    }

    void drain(long nanos, BiPredicate<ServerLevel, BlockPos> open) {
        tick++;
        if (nanos >= 50_000_000) {
            areas.clear();
            return;
        }
        int left = budget;
        for (int i = Math.min(left, areas.size()); i > 0 && left > 0; i--) {
            var entry = areas.pollFirstEntry();
            var area = entry.getKey();
            var queue = entry.getValue();
            for (int j = 0; j < 4 && left > 0 && !queue.isEmpty(); j++) {
                if (queue.firstEntry().getValue().due > tick) break;
                var item = queue.pollFirstEntry();
                left--;
                if (tick - item.getValue().due <= 100)
                    decay(area.level, item.getKey(), item.getValue().state, open);
            }
            if (!queue.isEmpty()) areas.put(area, queue);
        }
    }

    static void decay(ServerLevel level, BlockPos pos, BlockState expected, BiPredicate<ServerLevel, BlockPos> open) {
        if (!level.shouldTickBlocksAt(ChunkPos.asLong(pos)) || !level.hasChunksAt(pos.offset(-6,-6,-6), pos.offset(6,6,6))
                || level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING) <= 0
                || !level.getWorldBorder().isWithinBounds(pos)
                || level.getBlockState(pos) != expected || !expected.is(BlockTags.LEAVES)) return;
        if (level.dimension() == Level.OVERWORLD) {
            int radius = level.getServer().getSpawnProtectionRadius();
            var spawn = level.getLevelData().getSpawnPos();
            if (!level.getWorldBorder().isWithinBounds(spawn)) return;
            if (Math.max(Math.abs(pos.getX()-spawn.getX()), Math.abs(pos.getZ()-spawn.getZ())) <= radius) return;
        }
        if (open.test(level, pos) && unsupported(pos, level::getBlockState))
            expected.randomTick(level, pos, level.random);
    }

    // A new log may have arrived this very tick, before distance updates reach this leaf.
    static boolean unsupported(BlockPos start, Function<BlockPos, BlockState> read) {
        var seen = new HashSet<BlockPos>();
        var next = new ArrayDeque<BlockPos>();
        seen.add(start);
        next.add(start);
        for (int depth = 0; depth < 6 && !next.isEmpty(); depth++) {
            for (int n = next.size(); n > 0; n--) {
                var current = next.remove();
                for (var side : SIDES) {
                    var pos = current.relative(side);
                    if (!seen.add(pos)) continue;
                    var state = read.apply(pos);
                    if (state.is(BlockTags.LOGS)) return false;
                    if (state.hasProperty(LeavesBlock.DISTANCE)) next.add(pos);
                }
            }
        }
        return true;
    }
}
