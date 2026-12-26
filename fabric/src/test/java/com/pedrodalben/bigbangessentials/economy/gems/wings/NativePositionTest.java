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
class NativePositionTest {
    @BeforeAll static void initialize() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void originalSelector() {
        var inside = mock(SpawnablePosition.class);
        var outside = mock(SpawnablePosition.class);
        var info = new SelectingSpawnInformation();
        var weights = info.getSpawnablePositionWeights();
        weights.put(inside, 4f);
        weights.put(outside, 6f);
        assertSame(info,NaturalRoll.weights(info,Map.of()));
        var boosted = new SelectingSpawnInformation();
        boosted.getSpawnablePositionWeights().putAll(LocalWeights.adjust(weights,
                pos -> pos == inside ? 100 : 101, (d,p) -> 1.1*p));
        int base = 0, equipped = 0;
        for (int i = 0; i < 50000; i++) {
            if (info.chooseSpawnablePosition() == inside) base++;
            if (boosted.chooseSpawnablePosition() == inside) equipped++;
        }
        System.out.println("Native selector / 50000, baseline=" + base + ", equipped=" + equipped);
        assertEquals(.4, base / 50000d, .015);
        assertEquals(.44, equipped / 50000d, .015);
        assertEquals(4f,weights.get(inside));
    }

    @Test void nativeShiny() throws Exception {
        var properties = new PokemonProperties();
        var check = PokemonProperties.class.getDeclaredMethod("checkRate",float.class);
        check.setAccessible(true);
        int base = 0, equipped = 0;
        float adjusted = LocalWeights.shiny(4f,(d,p) -> p*1.1,100);
        for (int i=0; i<50000; i++) {
            if ((boolean)check.invoke(properties,4f)) base++;
            if ((boolean)check.invoke(properties,adjusted)) equipped++;
        }
        System.out.println("Native checkRate / 50000, baseline=" + base + ", equipped=" + equipped);
        assertEquals(.25,base/50000d,.012);
        assertEquals(.275,equipped/50000d,.012);
    }

    private static String wing;
    public static String candidate(ServerPlayer p) { return wing; }
    @Test void scopedRoll() throws Exception {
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
        var zone = new SpawningZoneInput(cause,level,0,0,0,8,16,8);
        var pos = mock(SpawnablePosition.class);
        when(pos.getCause()).thenReturn(cause);
        when(pos.getWorld()).thenReturn(level);
        when(pos.getPosition()).thenReturn(BlockPos.ZERO);
        when(p.distanceToSqr(.5,1,.5)).thenReturn(100d);
        var action = mock(PokemonSpawnAction.class);
        when(action.getSpawnablePosition()).thenReturn(pos);
        var props = new PokemonProperties();
        var config = new Properties();
        try (var stream = getClass().getResourceAsStream("/wing-lab.properties")) { config.load(stream); }
        config.setProperty("simulation","true");
        var policy = new WingBenefits(config);
        var effects = new WingServerEffects(NativePositionTest.class.getMethod("candidate",ServerPlayer.class));
        try (var api = mockStatic(GemsApi.class); var regions = mockStatic(Regions.class)) {
            regions.when(() -> Regions.openForWingLab(p)).thenReturn(true);
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(Set.of("wing_04")));
            wing = "wing_04";
            var trial = WingTrial.join(p,effects,policy);
            trial.update();
            when(server.getTickCount()).thenReturn(1201);
            trial.update();
            assertEquals(8192f,NaturalRoll.shiny(props,p,8192));
            NaturalRoll.area(spawner,zone,() -> NaturalRoll.create(action,() -> {
                NaturalRoll.copied(props);
                assertEquals(8192f,NaturalRoll.shiny(new PokemonProperties(),p,8192));
                assertEquals(8192f,NaturalRoll.shiny(props,null,8192));
                assertEquals(8192/1.1,NaturalRoll.shiny(props,p,8192),.001);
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
