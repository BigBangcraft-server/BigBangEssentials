package com.pedrodalben.bigbangessentials.holograms;

import com.pedrodalben.bigbangessentials.holograms.animation.AnimationEngine;
import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.holograms.metrics.MetricsService;
import com.pedrodalben.bigbangessentials.holograms.placeholder.PlaceholderEngine;
import com.pedrodalben.bigbangessentials.holograms.render.RenderService;
import com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager;
import com.pedrodalben.bigbangessentials.holograms.service.HologramRegistry;
import com.pedrodalben.bigbangessentials.holograms.viewer.ViewerService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import com.pedrodalben.bigbangessentials.holograms.render.TextDisplayMetadata;
import com.pedrodalben.bigbangessentials.holograms.render.ObjectDisplayContent;
import com.pedrodalben.bigbangessentials.holograms.persistence.PageCodec;
import static org.mockito.Mockito.when;

class HologramRuntimeTest {
    private static final String ID = "test:runtime";

    private HologramDefinitionBuilder definition() {
        return HologramDefinition.builder(ID)
            .location(new HologramLocation(Level.OVERWORLD, 500, 64, 0))
            .lines(List.of("{value}"));
    }

    @Test
    void globalIndexTracksReplacementOffsetsAndRemoval() {
        var registry = new HologramRegistry();
        registry.add(definition().visibilityPolicy(HologramVisibilityPolicy.GLOBAL).build());
        assertEquals(Set.of(ID), registry.candidates(Level.OVERWORLD.location(), 0, 0, 16));
        assertTrue(registry.candidates(Level.NETHER.location(), 0, 0, 16).isEmpty());
        registry.add(definition().build());
        assertTrue(registry.candidates(Level.OVERWORLD.location(), 0, 0, 16).isEmpty());
        registry.add(definition().offset(-500, 0, 0).build());
        assertEquals(Set.of(ID), registry.candidates(Level.OVERWORLD.location(), 0, 0, 16));
        registry.remove(ID);
        assertTrue(registry.candidates(Level.OVERWORLD.location(), 0, 0, 16).isEmpty());
    }

    @Test
    void sharesOnlyGlobalTextWithinTheSameTick() {
        var registry = new HologramRegistry();
        var engine = new PlaceholderEngine();
        var calls = new AtomicInteger();
        engine.register(new HologramPlaceholderResolver() {
            public boolean supports(String key) { return true; }
            public boolean isPlayerScoped() { return false; }
            public String resolve(String key, HologramDefinition def, ServerPlayer viewer) {
                return Integer.toString(calls.incrementAndGet());
            }
        });
        var render = new RenderService(registry, mock(ViewerService.class), MetricsService.getInstance(), engine, new AnimationEngine());
        var hologram = registry.add(definition().build(), true, false);
        for (int i = 0; i < 100; i++) {
            assertEquals("1", render.buildSnapshot(hologram, null, 10).text().getString());
        }
        assertEquals("2", render.buildSnapshot(hologram, null, 11).text().getString());
        assertEquals(2, calls.get());
    }

    @Test
    void latePersonalResolverInvalidatesSharedText() {
        var registry = new HologramRegistry();
        var engine = new PlaceholderEngine();
        var render = new RenderService(registry, mock(ViewerService.class), MetricsService.getInstance(), engine, new AnimationEngine());
        var hologram = registry.add(definition().build(), true, false);
        assertEquals("{value}", render.buildSnapshot(hologram, null, 1).text().getString());
        var calls = new AtomicInteger();
        engine.register(new HologramPlaceholderResolver() {
            public boolean supports(String key) { return true; }
            public boolean isPlayerScoped() { return true; }
            public String resolve(String key, HologramDefinition def, ServerPlayer viewer) {
                return Integer.toString(calls.incrementAndGet());
            }
        });
        assertEquals("1", render.buildSnapshot(hologram, null, 1).text().getString());
        assertEquals("2", render.buildSnapshot(hologram, null, 1).text().getString());
    }

    @Test
    void independentCooldownsAreReleasedOnHide() {
        var a = new ViewerService.ViewerSession(UUID.randomUUID());
        var b = new ViewerService.ViewerSession(UUID.randomUUID());
        assertTrue(a.acceptClick(7, 1, 10));
        assertTrue(b.acceptClick(7, 1, 10));
        a.forget(ID, 7);
        assertTrue(a.acceptClick(7, 2, 10));
        assertFalse(b.acceptClick(7, 2, 10));
    }
}
