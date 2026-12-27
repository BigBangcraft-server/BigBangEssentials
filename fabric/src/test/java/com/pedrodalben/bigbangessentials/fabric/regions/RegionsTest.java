package com.pedrodalben.bigbangessentials.fabric.regions;

import java.io.StringReader;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import static org.mockito.Mockito.*;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RegionsTest {
    private static final ResourceLocation WORLD = ResourceLocation.parse("minecraft:overworld");
    private static final String MANUAL = """
          - id: harbor
            enabled: true
            dimension: minecraft:overworld
            priority: 3
            chunks: [-2, -2, 2, 2]
            noHunger: true
            noPush: false
            noFall: true
        """;
    private static final String TEAM = MANUAL.replace("harbor", "spawn").replace("priority: 3","priority: 10")
            .replace("noPush: false","noPush: true").replace("noFall: true","noFall: false")
            .replace("chunks:", "team: 00000000-0000-4000-8000-000000000001\n    chunks:");

    private static List<Selection> parse(String entries) {
        return Selection.read(new StringReader("regions:\n" + entries));
    }

    @Test void emptyOrDisabledNeverProtects() {
        assertTrue(Selection.read(new StringReader("regions: []")).isEmpty());
        assertTrue(parse(TEAM.replace("enabled: true","enabled: false")).isEmpty());
    }

    @Test void higherPriorityWinsWholeRuleAndTieUsesFileOrder() {
        var key = ChunkPos.asLong(-1,-2);
        var index = Index.build(parse(MANUAL+TEAM), r -> Set.of(key));
        assertTrue(index.at(WORLD,key).noPush());
        assertFalse(index.at(WORLD,key).noFall());
        assertEquals(Set.of(key), index.frame().chunks().get(WORLD));
        assertEquals("harbor",index.at(WORLD,ChunkPos.asLong(2,2)).id());
        assertNull(index.at(WORLD,ChunkPos.asLong(3,2)));
        assertNull(index.at(ResourceLocation.parse("minecraft:the_nether"), key));
        assertFalse(Index.build(parse(MANUAL+TEAM.replace("priority: 10","priority: 3")),
                r -> Set.of(key)).at(WORLD,key).noPush());
    }

    @Test void noFtbOrUnclaimDoesNotExpandToBounds() {
        var rules = parse(TEAM);
        long key = ChunkPos.asLong(-2,-2);
        assertTrue(rules.getFirst().bounds().contains(key));
        assertFalse(rules.getFirst().bounds().contains(ChunkPos.asLong(-3,-2)));
        assertNotNull(Index.build(rules, r -> Set.of(key)).at(WORLD,key));
        assertNull(Index.build(rules, r -> Set.of()).at(WORLD,key));
        assertTrue(Index.build(parse(MANUAL+TEAM), r -> Set.of()).at(WORLD,key).noFall());
    }

    @Test void fishingChecksBothEndpointsAndReleasesOldLines() throws ReflectiveOperationException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var level = mock(ServerLevel.class);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        var angler = mock(ServerPlayer.class);
        var target = mock(ServerPlayer.class);
        var hook = mock(FishingHook.class);
        var otherLevel = mock(ServerLevel.class);
        var cow = mock(net.minecraft.world.entity.animal.Cow.class);
        var cod = mock(net.minecraft.world.entity.animal.Cod.class);
        when(hook.level()).thenReturn(level);
        when(angler.level()).thenReturn(level);
        when(target.level()).thenReturn(level);
        when(hook.getPlayerOwner()).thenReturn(angler);
        var pier = new ChunkPos(-1, 0);
        var outside = new ChunkPos(0, 0);
        when(angler.chunkPosition()).thenReturn(outside);
        when(target.chunkPosition()).thenReturn(outside);
        var active = Regions.class.getDeclaredField("active");
        active.setAccessible(true);
        var previous = active.get(null);
        try {
            active.set(null, Index.build(parse(MANUAL + TEAM), r -> Set.of(pier.toLong())));
            assertFalse(Regions.preventHook(hook, target));
            when(hook.getHookedIn()).thenReturn(target);
            assertFalse(Regions.releaseHook(hook));
            when(target.chunkPosition()).thenReturn(pier);
            assertTrue(Regions.preventHook(hook, target));
            assertTrue(Regions.releaseHook(hook));
            verify(hook).discard();

            when(target.chunkPosition()).thenReturn(outside);
            assertFalse(Regions.preventHook(hook, target));
            when(angler.chunkPosition()).thenReturn(pier);
            assertTrue(Regions.preventHook(hook, target));
            when(target.chunkPosition()).thenReturn(pier);
            assertTrue(Regions.preventHook(hook, target));
            when(hook.getHookedIn()).thenReturn(null);
            assertFalse(Regions.releaseHook(hook));
            when(hook.getHookedIn()).thenReturn(cod);
            assertFalse(Regions.releaseHook(hook));
            when(hook.getHookedIn()).thenReturn(cow);
            assertFalse(Regions.releaseHook(hook));
            verify(hook, times(1)).discard();

            when(target.level()).thenReturn(otherLevel);
            assertFalse(Regions.preventHook(hook, target));
            when(target.level()).thenReturn(level);
            active.set(null, Index.EMPTY);
            assertFalse(Regions.preventHook(hook, target));
        } finally {
            active.set(null, previous);
        }
    }

    @Test void rejectInvalidSnapshots() {
        for (String bad : List.of(MANUAL+MANUAL, MANUAL.replace("true","'true'"),
                MANUAL.replace("noPush","noPsh"), MANUAL.replace("[-2, -2, 2, 2]","[3,0,1,0]"),
                MANUAL.replace("[-2, -2, 2, 2]","[0,0,256,256]"), TEAM.replace("00000001","invalid"),
                MANUAL.replace("chunks: [-2, -2, 2, 2]", "priority: 8"),
                MANUAL.replace("priority: 3", "priority: 3\n    priority: 4")))
            assertThrows(RuntimeException.class, () -> parse(bad), bad);
    }
}
