package com.pedrodalben.bigbangessentials.fabric.regions;

import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

record Index(List<Selection> rules, Map<ResourceLocation, Map<Long, Selection>> byWorld, Frame frame) {
    static final Index EMPTY = new Index(List.of(), Map.of(), new Frame(Map.of()));

    static Index build(List<Selection> rules, Function<Selection, Set<Long>> claims) {
        var worlds = new HashMap<ResourceLocation, Map<Long, Selection>>();
        var blocked = new HashMap<ResourceLocation, Set<Long>>();
        int count = 0;
        for (var rule : rules) {
            var world = worlds.computeIfAbsent(rule.dimension(), ignored -> new HashMap<>());
            if (rule.team() != null) {
                for (long key : claims.apply(rule)) {
                    if (world.putIfAbsent(key, rule) == null) count++;
                }
            } else {
                var b = rule.bounds();
                for (int x = b.minX(); x <= b.maxX(); x++)
                    for (int z = b.minZ(); z <= b.maxZ(); z++)
                        if (world.putIfAbsent(ChunkPos.asLong(x,z), rule) == null) count++;
            }
            if (count > 65536) throw new IllegalArgumentException("Mais de 65536 chunks efetivos");
        }
        worlds.forEach((dimension, world) -> world.forEach((key, rule) -> {
            if (rule.noPush()) blocked.computeIfAbsent(dimension, ignored -> new HashSet<>()).add(key);
        }));
        return new Index(rules, worlds, new Frame(blocked));
    }

    Selection at(ResourceLocation dim, long chunk) {
        var world = byWorld.get(dim);
        return world == null ? null : world.get(chunk);
    }
}
