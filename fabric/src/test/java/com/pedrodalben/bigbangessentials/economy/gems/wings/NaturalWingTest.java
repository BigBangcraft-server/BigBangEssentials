package com.pedrodalben.bigbangessentials.economy.gems.wings;

import com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi;
import com.pedrodalben.bigbangessentials.fabric.regions.Regions;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.*;
import static com.pedrodalben.bigbangessentials.economy.gems.wings.WingBenefits.Effect.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NaturalWingTest {
    private static String selected;
    public static String candidate(ServerPlayer p) { return selected; }

    @BeforeAll static void init() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void probabilityMass() {
        var positions = Map.of(100, 1f, 64, 3f, 101, 6f);
        assertSame(positions, LocalWeights.adjust(positions, x -> x, (d,p) -> p));
        var weights = LocalWeights.adjust(positions, x -> x, (d,p) -> p*1.1);
        assertEquals(4.4, weights.get(64)+weights.get(100),1e-5);
        assertEquals(5.6, weights.get(101),1e-5);
        assertEquals(3,weights.get(64)/weights.get(100),1e-5);
        assertEquals(6,positions.get(101));
        var allOutside = Map.of(101,1f);
        assertSame(allOutside, LocalWeights.adjust(allOutside, x -> x, (d,p) -> fail()));
        var certain = Map.of(100,1f);
        assertSame(certain, LocalWeights.adjust(certain, x -> x, (d,p) -> fail()));
        assertEquals(8192/1.1,LocalWeights.shiny(8192,(d,p) -> p*1.1,100),0.001);
        assertEquals(1,LocalWeights.shiny(1,(d,p) -> fail(),100));
    }

    @Test void ownerOnly() throws Exception {
        var server = mock(MinecraftServer.class);
        var level = mock(ServerLevel.class);
        var p = mock(ServerPlayer.class);
        var other = mock(ServerPlayer.class);
        var field = ServerPlayer.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(p, server);
        field.set(other, server);
        var id = UUID.randomUUID();
        when(p.getUUID()).thenReturn(id);
        when(other.getUUID()).thenReturn(UUID.randomUUID());
        when(server.isSameThread()).thenReturn(true);
        when(server.getPlayerCount()).thenReturn(2);
        when(p.serverLevel()).thenReturn(level);
        when(level.players()).thenReturn(List.of(p,other));
        doAnswer(c -> { ((Runnable)c.getArgument(0)).run(); return null; }).when(server).execute(any(Runnable.class));
        var config = new Properties();
        try (var stream = getClass().getResourceAsStream("/wing-lab.properties")) { config.load(stream); }
        config.setProperty("simulation","true");
        var policy = new WingBenefits(config);
        var effects = new WingServerEffects(NaturalWingTest.class.getMethod("candidate",ServerPlayer.class));
        try (var api = mockStatic(GemsApi.class); var regions = mockStatic(Regions.class)) {
            regions.when(() -> Regions.openForWingLab(p)).thenReturn(true);
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(Set.of("wing_02","wing_04")));
            selected = "wing_02";
            var trial = WingTrial.join(p,effects,policy);
            trial.update();
            when(server.getTickCount()).thenReturn(1201);
            trial.update();
            when(other.distanceToSqr(p)).thenReturn(4d);
            assertEquals(.4,trial.local(LOCAL_SPAWN,id,100,.4));
            assertNull(WingTrial.natural(other));
            when(other.distanceToSqr(p)).thenReturn(40000d);
            assertEquals(.4,trial.local(LOCAL_SPAWN,other.getUUID(),100,.4));
            assertEquals(.4,trial.local(LOCAL_SPAWN,id,100.01,.4));
            assertEquals(.4,trial.local(LOCAL_SHINY,id,100,.4));
            when(server.isPvpAllowed()).thenReturn(true);
            assertEquals(.4,trial.local(LOCAL_SPAWN,id,100,.4));
            when(server.isPvpAllowed()).thenReturn(false);
            assertEquals(.44,trial.local(LOCAL_SPAWN,id,100,.4),1e-8);
            assertEquals(.4,trial.local(LOCAL_SPAWN,id,100,.4));
            selected = "wing_04";
            trial.update();
            when(server.getTickCount()).thenReturn(1901);
            trial.update();
            assertEquals(.4,trial.local(LOCAL_SHINY,id,100,.4));
            when(server.getTickCount()).thenReturn(2501);
            assertEquals(.4,trial.local(LOCAL_SHINY,id,100,.4));
            trial.update();
            assertEquals(1.1/8192,trial.local(LOCAL_SHINY,id,100,1d/8192),1e-12);
            var pokemon = mock(Entity.class);
            Set<String> tags = new HashSet<>();
            when(pokemon.getTags()).thenReturn(tags);
            when(pokemon.addTag(anyString())).thenAnswer(c -> tags.add(c.getArgument(0)));
            NaturalIsolation.mark(pokemon,id,"wing_04");
            assertTrue(NaturalIsolation.restricted(pokemon,other));
            assertFalse(NaturalIsolation.restricted(pokemon,p));
            WingTrial.remove(p);
            var fresh = WingTrial.join(p,effects,policy);
            fresh.update();
            assertEquals(.4,trial.local(LOCAL_SHINY,id,100,.4));
            assertEquals(.4,fresh.local(LOCAL_SHINY,id,100,.4));
        } finally { WingTrial.remove(p); }
    }
}
