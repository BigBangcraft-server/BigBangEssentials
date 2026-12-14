package com.pedrodalben.bigbangessentials.holograms.service;

import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.util.Platform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class LiveContentTest {
    @Test void publishedRowsUpdateViewersOnlyOnChangeAndRespectLineBudget() {
        var live = new LiveContent(BigBangHologramsManager.getInstance());
        var def = HologramDefinition.builder("wins").lines(List.of("Torneio"))
            .location(new HologramLocation(Level.OVERWORLD,1,2,3)).metadata("source.ranking","tournaments").build();
        var managed = new HologramRegistry().add(def);
        var updates = new AtomicInteger();
        live.register(managed);
        try (var platform = mockStatic(Platform.class)) {
            var server = mock(MinecraftServer.class);
            platform.when(Platform::getCurrentServer).thenReturn(server);
            LiveContent.publish("tournaments",List.of("Ana","João"));
            live.tick(20,2,40,h -> updates.incrementAndGet());
            assertTrue(managed.extraLines().isEmpty());
            managed.viewers.add(UUID.randomUUID());
            live.tick(40,2,40,h -> updates.incrementAndGet());
            assertEquals(1,managed.extraLines().size());
            assertEquals("#1 Ana",managed.extraLines().get(0).text());
            live.tick(60,2,40,h -> updates.incrementAndGet());
            assertEquals(1,updates.get());
            LiveContent.publish("tournaments",List.of("João"));
            live.tick(80,2,40,h -> updates.incrementAndGet());
            assertEquals("#1 João",managed.extraLines().get(0).text());
            assertEquals(2,updates.get());
        } finally { live.clear(); }
    }
}
