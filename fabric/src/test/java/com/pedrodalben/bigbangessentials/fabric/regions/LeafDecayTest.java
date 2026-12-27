package com.pedrodalben.bigbangessentials.fabric.regions;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LeafDecayTest {
    private final BlockPos pos = new BlockPos(8, 64, 8);
    private ServerLevel level;
    private BlockState before, after;
    private final LeafDecay queue = new LeafDecay(8, 5);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @BeforeEach void setup() {
        level = mock(ServerLevel.class);
        before = mock(BlockState.class);
        after = mock(BlockState.class);
        when(before.getValue(LeavesBlock.PERSISTENT)).thenReturn(false);
        when(before.getValue(LeavesBlock.DISTANCE)).thenReturn(1);
        when(before.is(BlockTags.LEAVES)).thenReturn(true);
        when(before.setValue(LeavesBlock.DISTANCE, 7)).thenReturn(after);
        when(after.is(BlockTags.LEAVES)).thenReturn(true);
        when(after.isRandomlyTicking()).thenReturn(true);
        when(level.getBlockState(any())).thenReturn(after);
        when(level.shouldTickBlocksAt(anyLong())).thenReturn(true);
        when(level.hasChunksAt(any(), any())).thenReturn(true);
        var rules = mock(GameRules.class);
        when(rules.getInt(GameRules.RULE_RANDOMTICKING)).thenReturn(3);
        when(level.getGameRules()).thenReturn(rules);
        when(level.getWorldBorder()).thenReturn(new WorldBorder());
    }

    private void advance(int count) {
        for (int i=0; i<count; i++) queue.drain(1, (world, block) -> true);
    }

    @Test void vanillaScheduledTickKeepsWaterWhenLogDisappears() {
        var oak = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.WATERLOGGED, true);
        var supported = oak.setValue(LeavesBlock.DISTANCE, 1);
        when(level.getBlockState(any())).thenReturn(Blocks.AIR.defaultBlockState());
        supported.tick(level, pos, net.minecraft.util.RandomSource.create(1));
        verify(level).setBlock(pos, oak.setValue(LeavesBlock.DISTANCE, 7), 3);
        assertFalse(oak.getFluidState().isEmpty());
    }

    @Test void taggedLeavesLosingSupportUseOneVanillaTick() {
        queue.observe(level, pos, before);
        queue.observe(level, pos, before);
        advance(7);
        verify(after, never()).randomTick(any(), any(), any());
        advance(5);
        verify(after).randomTick(level, pos, level.random);
    }

    @Test void connectedPersistentUntaggedAndReplacedAreSkipped() {
        when(level.getBlockState(pos)).thenReturn(before);
        queue.observe(level, pos, before);
        when(before.getValue(LeavesBlock.PERSISTENT)).thenReturn(true);
        queue.observe(level, pos.east(), before);
        when(before.getValue(LeavesBlock.PERSISTENT)).thenReturn(false);
        when(before.is(BlockTags.LEAVES)).thenReturn(false);
        queue.observe(level, pos.west(), before);
        when(before.is(BlockTags.LEAVES)).thenReturn(true);
        queue.observe(level, pos.north(), before);
        when(level.getBlockState(pos.north())).thenReturn(Blocks.AIR.defaultBlockState());
        advance(9);
        verify(after, never()).randomTick(any(), any(), any());
    }

    @Test void remainingOrNewTaggedLogAcrossMixedCanopy() {
        var log = mock(BlockState.class);
        when(log.is(BlockTags.LOGS)).thenReturn(true);
        var oak = Blocks.OAK_LEAVES.defaultBlockState();
        var birch = Blocks.BIRCH_LEAVES.defaultBlockState();
        assertFalse(LeafDecay.unsupported(pos, p -> p.equals(pos.east(6)) ? log :
                p.getX() % 2 == 0 ? oak : birch));
        assertTrue(LeafDecay.unsupported(pos, p -> p.equals(pos.east(7)) ? log : oak));
    }

    @Test void protectionAndUnloadedNeighborsVetoAtExecution() {
        queue.observe(level, pos, before);
        advance(7);
        queue.drain(1, (world, block) -> false);
        queue.observe(level, pos, before);
        when(level.hasChunksAt(any(), any())).thenReturn(false);
        advance(9);
        verify(after, never()).randomTick(any(), any(), any());
    }

    @Test void spawnAndDisabledRandomTicksStayVanilla() {
        var server = mock(net.minecraft.server.MinecraftServer.class);
        var data = mock(net.minecraft.world.level.storage.LevelData.class);
        when(level.getServer()).thenReturn(server);
        when(level.dimension()).thenReturn(net.minecraft.world.level.Level.OVERWORLD);
        when(level.getLevelData()).thenReturn(data);
        when(data.getSpawnPos()).thenReturn(pos);
        when(server.getSpawnProtectionRadius()).thenReturn(16);
        queue.observe(level, pos, before);
        advance(8);
        when(data.getSpawnPos()).thenReturn(pos.east(32));
        when(level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING)).thenReturn(0);
        queue.observe(level, pos, before);
        advance(8);
        verify(after, never()).randomTick(any(), any(), any());
    }

    @Test void perChunkAndGlobalBudgetsAndLagFallback() {
        for (int i=0; i<10; i++) {
            queue.observe(level, pos.above(i), before);
            queue.observe(level, pos.east(16).above(i), before);
        }
        advance(8);
        verify(after, times(5)).randomTick(any(), any(), any());
        verify(after, never()).randomTick(eq(level), eq(pos.above(4)), any());
        queue.drain(50_000_000, (world, block) -> true);
        advance(20);
        verify(after, times(5)).randomTick(any(), any(), any());
    }
}
