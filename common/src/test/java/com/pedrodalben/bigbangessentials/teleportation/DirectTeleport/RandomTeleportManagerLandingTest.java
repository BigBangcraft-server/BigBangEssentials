package com.pedrodalben.bigbangessentials.teleportation.DirectTeleport;

import com.pedrodalben.bigbangessentials.npcs.MinecraftTestBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RandomTeleportManagerLandingTest {
    private static final BlockPos FEET = new BlockPos(-17, 64, -1);

    private ServerLevel level;
    private Holder<Biome> biome;

    @BeforeAll
    static void bootstrap() throws Exception {
        MinecraftTestBootstrap.bootStrap();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setupDryLand() {
        level = mock(ServerLevel.class);
        biome = mock(Holder.class);
        when(level.getBiome(FEET)).thenReturn(biome);
        when(level.getBlockState(FEET.below())).thenReturn(Blocks.SAND.defaultBlockState());
        when(level.getBlockState(FEET)).thenReturn(Blocks.AIR.defaultBlockState());
        when(level.getBlockState(FEET.above())).thenReturn(Blocks.AIR.defaultBlockState());
    }

    @Test
    void acceptsDryGroundOutsideOcean() {
        assertTrue(RandomTeleportManager.isDryLanding(level, FEET));
    }

    @Test
    void rejectsDryGroundInOceanBiome() {
        when(biome.is(BiomeTags.IS_OCEAN)).thenReturn(true);
        assertFalse(RandomTeleportManager.isDryLanding(level, FEET));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 1})
    void rejectsWaterInTheLandingColumn(int yOffset) {
        when(level.getBlockState(FEET.offset(0, yOffset, 0))).thenReturn(Blocks.WATER.defaultBlockState());
        assertFalse(RandomTeleportManager.isDryLanding(level, FEET));
    }

    @Test
    void rejectsWaterloggedGround() {
        var dryStairs = Blocks.OAK_STAIRS.defaultBlockState();
        when(level.getBlockState(FEET.below())).thenReturn(dryStairs);
        assertTrue(RandomTeleportManager.isDryLanding(level, FEET));

        var waterloggedStairs = dryStairs.setValue(BlockStateProperties.WATERLOGGED, true);
        when(level.getBlockState(FEET.below())).thenReturn(waterloggedStairs);
        assertFalse(RandomTeleportManager.isDryLanding(level, FEET));
    }

    @Test
    void rejectsLavaAtFeet() {
        when(level.getBlockState(FEET)).thenReturn(Blocks.LAVA.defaultBlockState());
        assertFalse(RandomTeleportManager.isDryLanding(level, FEET));
    }

    @Test
    void rejectsLandingWithoutGround() {
        when(level.getBlockState(FEET.below())).thenReturn(Blocks.AIR.defaultBlockState());
        assertFalse(RandomTeleportManager.isDryLanding(level, FEET));
    }
}
