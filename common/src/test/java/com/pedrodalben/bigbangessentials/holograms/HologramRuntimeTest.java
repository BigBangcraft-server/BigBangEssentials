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

    @Test
    void pageActionsWrapFromDefaultWithoutDroppingOtherDisplays() {
        var manager = BigBangHologramsManager.getInstance();
        var player = mock(ServerPlayer.class);
        var level = mock(net.minecraft.server.level.ServerLevel.class);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.level()).thenReturn(level);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(player.chunkPosition()).thenReturn(new net.minecraft.world.level.ChunkPos(0, 0));
        try {
            manager.initialize();
            manager.createOrUpdate(definition().page(HologramPage.ofLines(List.of("second"))).defaultPage(1).build());
            var session = manager.getViewerService().getSession(player);
            session.visibleIds().add("test:other");
            assertEquals(0, manager.switchPageForPlayer(player, ID, -1));
            assertEquals(1, manager.switchPageForPlayer(player, ID, -2));
            assertTrue(session.visibleIds().contains("test:other"));
        } finally {
            manager.shutdown();
        }
    }

    @Test
    void idleLoadKeepsFiveThousandDynamicHologramsOffTheQueue() {
        var manager = BigBangHologramsManager.getInstance();
        try {
            manager.initialize();
            int pending = manager.getStats().pendingContentUpdates();
            for (int i = 0; i < 5000; i++) {
                manager.createOrUpdate(HologramDefinition.builder("test:idle/" + i)
                    .location(new HologramLocation(Level.OVERWORLD, i, 60, i))
                    .lines(List.of("{player}")).build());
            }
            assertEquals(pending, manager.getStats().pendingContentUpdates());
            var profiler = new com.pedrodalben.bigbangessentials.holograms.metrics.TickProfiler();
            for (int i = 0; i < 1500; i++) {
                profiler.begin();
                manager.tick();
                profiler.end();
            }
            System.out.println("Idle workload: " + profiler.summary());
            assertEquals(pending, manager.getStats().pendingContentUpdates());
        } finally {
            manager.shutdown();
        }
    }

    private ServerPlayer viewer() {
        var player = mock(ServerPlayer.class);
        var level = mock(net.minecraft.server.level.ServerLevel.class);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.level()).thenReturn(level);
        when(player.serverLevel()).thenReturn(level);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(player.chunkPosition()).thenReturn(new net.minecraft.world.level.ChunkPos(0, 0));
        player.connection = mock(net.minecraft.server.network.ServerGamePacketListenerImpl.class);
        return player;
    }

    @Test
    void keepsLegacyPagesAndRoundTripsLayoutActionsAndPermissions() {
        var legacy = com.google.gson.JsonParser.parseString("[['hello','#ITEM:diamond','#BLOCK:stone','#HEAD:Alex']]").getAsJsonArray();
        var lines = PageCodec.read(legacy).get(0).lines();
        assertEquals(HologramContentType.ITEM, lines.get(1).contentType());
        assertEquals(HologramContentType.BLOCK, lines.get(2).contentType());
        assertEquals(HologramContentType.HEAD, lines.get(3).contentType());
        var line = lines.get(1).withHeight(1.2).withOffset(1, 2, 3).withScale(0.6f)
            .withFacing("fixed").withRequiredPermission("vip.line").withFlagAdded(HologramFlag.DISABLE_SHADOW);
        var action = new HologramAction(HologramActionTrigger.RIGHT_CLICK, HologramActionType.MESSAGE, "ok");
        var page = new HologramPage(List.of(line), List.of(action), 47, "vip.page", Set.of());
        var read = PageCodec.read(PageCodec.write(List.of(page))).get(0);
        assertEquals(47, read.durationTicks());
        assertEquals("vip.page", read.requiredPermission());
        assertEquals("ok", read.actions().get(0).payload());
        var restored = read.lines().get(0);
        assertEquals("#ITEM:diamond", restored.persistentValue());
        assertEquals(2, restored.offsetY());
        assertEquals("vip.line", restored.requiredPermission());
        assertEquals(0.6f, restored.scale());
        assertTrue(restored.flags().contains(HologramFlag.DISABLE_SHADOW));
    }

    @Test
    void mixedPageTracksEachEntityAndRemovesObsoleteLines() {
        var manager = BigBangHologramsManager.getInstance();
        var player = viewer();
        try (var metadata = mockStatic(TextDisplayMetadata.class)) {
            manager.initialize();
            var def = definition().lines(List.of("Title", "#ITEM:diamond", "#BLOCK:stone", "#HEAD:Alex"))
                .page(HologramPage.ofLines(List.of("simple", "text"))).build();
            manager.createOrUpdate(def);
            manager.showTo(player, ID);
            var session = manager.getViewerService().getSession(player);
            assertEquals(4, session.entityIdToHologram().size());
            var lines = def.pages().get(0).lines();
            assertEquals(net.minecraft.world.item.Items.DIAMOND, ObjectDisplayContent.item(lines.get(1)).getItem());
            assertEquals(net.minecraft.world.level.block.Blocks.STONE, ObjectDisplayContent.block(lines.get(2)).getBlock());
            assertEquals(net.minecraft.world.item.Items.PLAYER_HEAD, ObjectDisplayContent.item(lines.get(3)).getItem());
            manager.switchPageForPlayer(player, ID, 1);
            assertEquals(1, session.entityIdToHologram().size());
            manager.hideFrom(player, ID);
            assertTrue(session.entityIdToHologram().isEmpty());
        } finally {
            manager.onPlayerDisconnect(player);
            manager.shutdown();
        }
    }

    @Test
    void skipsRestrictedPagesAndNeverSharesRestrictedLines() {
        var manager = BigBangHologramsManager.getInstance();
        var player = viewer();
        try (var metadata = mockStatic(TextDisplayMetadata.class);
             var permissions = mockStatic(com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI.class)) {
            manager.initialize();
            var privatePage = new HologramPage(List.of(HologramLine.text("secret")), List.of(), 5, "vip", Set.of());
            var publicPage = new HologramPage(List.of(HologramLine.text("public"),
                HologramLine.text("hidden").withRequiredPermission("vip")));
            manager.createOrUpdate(definition().pages(List.of(privatePage, publicPage)).build());
            manager.showTo(player, ID);
            var session = manager.getViewerService().getSession(player);
            assertEquals(1, session.fingerprints().get(ID).pageIndex());
            assertEquals(1, session.entityIdToHologram().size());
            when(player.hasPermissions(2)).thenReturn(true);
            manager.syncPlayerNow(player);
            assertEquals(0, session.fingerprints().get(ID).pageIndex());
            manager.switchPageForPlayer(player, ID, 1);
            assertEquals(2, session.entityIdToHologram().size());
            when(player.hasPermissions(2)).thenReturn(false);
            manager.syncPlayerNow(player);
            assertEquals(1, session.entityIdToHologram().size());
        } finally {
            manager.onPlayerDisconnect(player);
            manager.shutdown();
        }
    }

    @Test
    void repeatedEditsKeepOneDeadlineAndPageRotationDoesNotDelayText() {
        var manager = BigBangHologramsManager.getInstance();
        var player = viewer();
        try (var metadata = mockStatic(TextDisplayMetadata.class)) {
            manager.initialize();
            int baseline = manager.getStats().pendingContentUpdates();
            var second = new HologramPage(List.of(HologramLine.text("next")), List.of(), 17, "", Set.of());
            var def = definition().page(second).pageSwitchIntervalTicks(30).refreshIntervalTicks(40).build();
            manager.createOrUpdate(def);
            assertEquals(baseline, manager.getStats().pendingContentUpdates());
            manager.showTo(player, ID);
            for (int i = 0; i < 100; i++) manager.createOrUpdate(def);
            assertEquals(baseline + 1, manager.getStats().pendingContentUpdates());
            var hologram = manager.getRegistry().get(ID);
            long first = hologram.nextUpdateTick();
            for (int i = 0; i < 30; i++) manager.tick();
            assertEquals(1, hologram.activePage());
            assertEquals(first + 10, hologram.nextUpdateTick());
            manager.hideFrom(player, ID);
            assertEquals(baseline, manager.getStats().pendingContentUpdates());
            for (int i = 0; i < 487; i++) manager.tick();
            manager.showTo(player, ID);
            assertEquals(0, hologram.activePage());
            assertEquals(first + 517, hologram.nextUpdateTick());
            manager.onPlayerDisconnect(player);
            assertEquals(baseline, manager.getStats().pendingContentUpdates());
            manager.delete(ID);
        } finally {
            manager.onPlayerDisconnect(player);
            manager.shutdown();
        }
    }

    @Test
    void onlyActionableLinesGetTargetsAndClicksRespectDistanceAndCooldown() {
        var manager = BigBangHologramsManager.getInstance();
        var player = viewer();
        when(player.isAlive()).thenReturn(true);
        var click = HologramActionTrigger.RIGHT_CLICK;
        var action = new HologramAction(click,HologramActionType.MESSAGE,"ok");
        var line = HologramLine.text("Click").withExtras(new HologramLine.Extras(List.of(action),"",""));
        var page = new HologramPage(List.of(HologramLine.text("Header"),line),List.of(),0,"",Set.of());
        try (var metadata = mockStatic(TextDisplayMetadata.class)) {
            manager.initialize();
            manager.createOrUpdate(definition().pages(List.of(page)).build());
            manager.showTo(player, ID);
            var session = manager.getViewerService().getSession(player);
            assertEquals(3,session.entityIdToHologram().size());
            assertEquals(1,session.targets().size());
            int id = session.targets().keySet().iterator().next();
            var target = session.targets().get(id);
            assertEquals(1,target.line());
            var handler = manager.getInteractionHandler();
            when(player.distanceToSqr(target.x(),target.y(),target.z())).thenReturn(37d,1d);
            assertFalse(handler.handleClick(player,id,click));
            assertFalse(handler.handleClick(player,id,HologramActionTrigger.LEFT_CLICK));
            assertTrue(handler.handleClick(player,id,click));
            assertFalse(handler.handleClick(player,id,click));
            manager.hideFrom(player,ID);
            assertTrue(session.targets().isEmpty());
            assertFalse(handler.handleClick(player,id,click));
        } finally {
            manager.onPlayerDisconnect(player);
            manager.shutdown();
        }
    }
}
