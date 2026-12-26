package com.pedrodalben.bigbangessentials.economy.gems.wings;

import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.cobblemon.mod.common.api.spawning.selection.FlatSpawnablePositionWeightedSelector.SelectingSpawnInformation;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.spawning.SpawnCause;
import com.cobblemon.mod.common.api.spawning.detail.*;
import com.cobblemon.mod.common.api.spawning.spawner.*;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi;
import com.pedrodalben.bigbangessentials.fabric.regions.Regions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.core.BlockPos;
import java.util.concurrent.CompletableFuture;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfSystemProperty(named = "wing.cobblemon", matches = "true")
class WingZoneStudyTest {
    @BeforeAll static void initialize() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static String wing;
    public static String candidate(ServerPlayer p) { return wing; }
    // Synthetic flat ground. Keep the exact center, height, 64 columns and original cause.
    // This experiment stays outside the server artifact. Never change only a wearer's baseline.
    private static SpawningZoneInput rectangle(SpawningZoneInput zone, int length) {
        int width = 64 / length;
        var center = zone.getCenter();
        return new SpawningZoneInput(zone.getCause(),zone.getWorld(),
                (int)center.x - length/2,zone.getBaseY(),(int)center.z-width/2,
                length,zone.getHeight(),width);
    }

    @Test void twoAccountsAndOwner() throws Exception { exercise(false); }

    @Test void optInBands() throws Exception {
        var positions = Map.of(10,2f, 16,3f, 32,1f, 33,4f);
        var adjusted = LocalWeights.adjust(positions,x -> x*x,(d,p) -> p*1.1,true);
        assertEquals(2f,adjusted.get(10));
        assertEquals(4.4,adjusted.get(16)+adjusted.get(32),1e-5);
        assertEquals(3.6,adjusted.get(33),1e-5);
        var scarce = Map.of(32,100f,33,1f);
        assertSame(scarce,LocalWeights.adjust(scarce,x -> x*x,(d,p) -> fail(),true));
        exercise(true);
    }

    private void exercise(boolean bands) throws Exception {
        var p = mock(ServerPlayer.class);
        var server = mock(MinecraftServer.class);
        var field = ServerPlayer.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(p,server);
        var id = UUID.randomUUID();
        var level = mock(ServerLevel.class);
        when(p.getUUID()).thenReturn(id);
        when(p.level()).thenReturn(level);
        when(p.serverLevel()).thenReturn(level);
        when(level.players()).thenReturn(List.of(p));
        when(server.isSameThread()).thenReturn(true);
        when(server.getPlayerCount()).thenReturn(1);
        doAnswer(c -> { ((Runnable)c.getArgument(0)).run(); return null; }).when(server).execute(any(Runnable.class));
        var cause = mock(SpawnCause.class);
        var spawner = mock(PlayerSpawner.class);
        when(spawner.getUuid()).thenReturn(id);
        when(cause.getEntityUUID()).thenReturn(id);
        when(cause.getEntity()).thenReturn(p);
        when(cause.getSpawner()).thenReturn(spawner);
        var original = new SpawningZoneInput(cause,level,bands ? 28 : 13,-7,-4,8,16,8);
        var zone = bands ? original : rectangle(original,16);
        assertEquals(original.getCenter(),zone.getCenter());
        assertSame(cause,zone.getCause());
        assertEquals(64,zone.getLength()*zone.getWidth());
        var other = mock(ServerPlayer.class);
        when(other.getUUID()).thenReturn(UUID.randomUUID());
        when(other.distanceToSqr(p)).thenReturn(9d);
        var pos = mock(SpawnablePosition.class);
        when(pos.getCause()).thenReturn(cause);
        when(pos.getWorld()).thenReturn(level);
        when(pos.getPosition()).thenReturn(new BlockPos(bands ? 29 : 9,0,0));
        var far = mock(SpawnablePosition.class);
        when(far.getCause()).thenReturn(cause);
        when(far.getWorld()).thenReturn(level);
        when(far.getPosition()).thenReturn(new BlockPos(bands ? 34 : 16,0,0));
        when(p.distanceToSqr(16.5,1,.5)).thenReturn(272.5d);
        var info = new SelectingSpawnInformation();
        info.getSpawnablePositionWeights().put(pos,1f);
        info.getSpawnablePositionWeights().put(far,15f);
        var details = Map.<SpawnDetail,SelectingSpawnInformation>of(mock(PokemonSpawnDetail.class),info);
        when(p.distanceToSqr(9.5,1,.5)).thenReturn(90.5d);
        when(p.distanceToSqr(29.5,1,.5)).thenReturn(870.5d);
        when(p.distanceToSqr(34.5,1,.5)).thenReturn(1190.5d);
        var action = mock(PokemonSpawnAction.class);
        when(action.getSpawnablePosition()).thenReturn(pos);
        var props = new PokemonProperties();
        var config = new Properties();
        try (var stream = getClass().getResourceAsStream("/wing-lab.properties")) { config.load(stream); }
        config.setProperty("simulation","true");
        if (bands) config.setProperty("naturalBands","jade32-eclipse64");
        var policy = new WingBenefits(config);
        if (bands) {
            assertFalse(policy.inArea(WingBenefits.Effect.LOCAL_SHINY,255.99));
            assertTrue(policy.inArea(WingBenefits.Effect.LOCAL_SHINY,4096));
            assertFalse(policy.inArea(WingBenefits.Effect.LOCAL_SHINY,4096.01));
        }
        var effects = new WingServerEffects(WingZoneStudyTest.class.getMethod("candidate",ServerPlayer.class));
        try (var api = mockStatic(GemsApi.class); var regions = mockStatic(Regions.class)) {
            regions.when(() -> Regions.openForWingLab(p)).thenReturn(true);
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(Set.of("wing_02","wing_04")));
            wing = "wing_02";
            var trial = WingTrial.join(p,effects,policy);
            trial.update();
            when(server.getTickCount()).thenReturn(1201);
            trial.update();
            when(level.players()).thenReturn(List.of(p,other));
            when(server.getPlayerCount()).thenReturn(2);
            assertSame(info,NaturalRoll.area(spawner,zone,() -> NaturalRoll.weights(info,details)));
            when(level.players()).thenReturn(List.of(p));
            when(server.getPlayerCount()).thenReturn(1);
            var foreignId = other.getUUID();
            when(spawner.getUuid()).thenReturn(foreignId);
            assertSame(info,NaturalRoll.area(spawner,zone,() -> NaturalRoll.weights(info,details)));
            when(spawner.getUuid()).thenReturn(id);
            if (bands) {
                assertSame(info,NaturalRoll.area(spawner,zone,() -> NaturalRoll.weights(info,details)));
                regions.when(() -> Regions.openWingTarget(eq(p),any(BlockPos.class))).thenReturn(true);
            }
            var result = NaturalRoll.area(spawner,zone,() -> NaturalRoll.weights(info,details));
            assertEquals(1.1,result.getSpawnablePositionWeights().get(pos),1e-6);
            assertEquals(14.9,result.getSpawnablePositionWeights().get(far),1e-6);
            assertEquals(1,info.getSpawnablePositionWeights().get(pos));
            assertSame(info,NaturalRoll.area(spawner,zone,() -> NaturalRoll.weights(info,details)));
            if (bands) when(action.getSpawnablePosition()).thenReturn(far);
            wing = "wing_04";
            trial.update();
            when(server.getTickCount()).thenReturn(2501);
            trial.update();
            when(level.players()).thenReturn(List.of(p,other));
            when(server.getPlayerCount()).thenReturn(2);
            NaturalRoll.area(spawner,zone,() -> NaturalRoll.create(action,() -> {
                NaturalRoll.copied(props);
                assertEquals(8192f,NaturalRoll.shiny(props,p,8192));
                return null;
            }));
            when(level.players()).thenReturn(List.of(p));
            when(server.getPlayerCount()).thenReturn(1);
            assertEquals(8192f,NaturalRoll.shiny(props,p,8192));
            NaturalRoll.area(spawner,zone,() -> NaturalRoll.create(action,() -> {
                NaturalRoll.copied(props);
                assertEquals(8192f,NaturalRoll.shiny(new PokemonProperties(),p,8192));
                assertEquals(8192f,NaturalRoll.shiny(props,null,8192));
                float rate = NaturalRoll.shiny(props,p,8192);
                assertEquals(8192/1.1,rate,.001);
                // An exactly representable Kotlin nextFloat value between the two thresholds.
                float draw = 2100f / (1<<24);
                assertFalse(draw < 1f/8192);
                assertTrue(draw < 1f/rate);
                assertEquals(8192f,NaturalRoll.shiny(props,p,8192));
                throw new IllegalArgumentException("cancelled");
            }));
            fail();
        } catch (IllegalArgumentException expected) {
            assertEquals("cancelled",expected.getMessage());
            assertEquals(8192f,NaturalRoll.shiny(props,p,8192));
        } finally { WingTrial.remove(p); }
    }
}
