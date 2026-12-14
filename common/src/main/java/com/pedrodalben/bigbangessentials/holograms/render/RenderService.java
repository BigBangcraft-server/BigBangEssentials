package com.pedrodalben.bigbangessentials.holograms.render;

import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.holograms.animation.AnimationEngine;
import com.pedrodalben.bigbangessentials.holograms.metrics.MetricsService;
import com.pedrodalben.bigbangessentials.holograms.placeholder.PlaceholderEngine;
import com.pedrodalben.bigbangessentials.holograms.service.HologramRegistry;
import com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager;
import com.pedrodalben.bigbangessentials.holograms.viewer.ViewerService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import org.slf4j.Logger;
import java.util.*;
import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import org.slf4j.LoggerFactory;

public final class RenderService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RenderService.class);
    private static final byte TEXT_FLAG_SHADOW = 0x01;
    private static final byte TEXT_FLAG_SEE_THROUGH = 0x02;

    private final HologramRegistry registry;
    private final ViewerService viewerService;
    private final MetricsService metrics;
    private final PlaceholderEngine placeholderEngine;
    private final AnimationEngine animationEngine;
    private volatile HologramRenderer renderer;
    private volatile RendererHealth rendererHealth = RendererHealth.HEALTHY;
    private volatile boolean rendererLoggedError;

    public RenderService(HologramRegistry registry, ViewerService viewerService, MetricsService metrics,
                         PlaceholderEngine placeholderEngine, AnimationEngine animationEngine) {
        this.registry = registry;
        this.viewerService = viewerService;
        this.metrics = metrics;
        this.placeholderEngine = placeholderEngine;
        this.animationEngine = animationEngine;
        this.renderer = resolveRenderer();
    }

    private HologramRenderer resolveRenderer() {
        try {
            HologramRenderer r = new ClientOnlyTextDisplayRenderer();
            this.rendererHealth = RendererHealth.HEALTHY;
            LOGGER.info("Hologram renderer initialized: ClientOnlyTextDisplayRenderer");
            return r;
        } catch (Exception e) {
            if (!rendererLoggedError) {
                rendererLoggedError = true;
                LOGGER.error("Failed to create hologram renderer, hologram visualization disabled", e);
            }
            this.rendererHealth = RendererHealth.DEGRADED;
            metrics.incrementRendererErrors();
            return NoopHologramRenderer.getInstance();
        }
    }

    public HologramRenderer renderer() {
        return renderer;
    }

    public RendererHealth rendererHealth() {
        return rendererHealth;
    }

    public void showHologram(ServerPlayer player, HologramRegistry.ManagedHologram hologram) {
        showHologram(player, hologram, 0);
    }

    public void showHologram(ServerPlayer player, HologramRegistry.ManagedHologram hologram, long tick) {
        updateHologram(player, hologram, tick);
        BigBangHologramsManager.getInstance().fireOnShown(hologram.definition(), player);
    }

    public void respawn(ServerPlayer player, HologramRegistry.ManagedHologram hologram, long tick) {
        hideHologram(player, hologram.entityId());
        updateHologram(player, hologram, tick);
    }

    private record View(UUID player, int root) {}
    private final Map<View, List<RenderSnapshot>> displays = new HashMap<>();

    public void clear() { displays.clear(); }

    public void updateHologram(ServerPlayer player, HologramRegistry.ManagedHologram hologram, long tick) {
        View key = new View(player.getUUID(), hologram.entityId());
        List<RenderSnapshot> old = displays.getOrDefault(key, List.of());
        int page = effectivePage(hologram, player);
        List<RenderSnapshot> next = layout(hologram, player, tick, page, old);
        var session = viewerService.existing(key.player());
        String id = hologram.definition().id();
        for (int i = 0; i < old.size(); i++) {
            if (i >= next.size() || !sameEntity(old.get(i), next.get(i))) {
                destroy(player, old.get(i).entityId());
            }
        }
        for (int i = 0; i < next.size(); i++) {
            var snapshot = next.get(i);
            if (session != null && snapshot.hit() != null) session.targets().put(snapshot.entityId(), snapshot.hit());
            if (i >= old.size() || !sameEntity(old.get(i), snapshot)) {
                renderer().show(player, snapshot);
                metrics.incrementSpawnPackets();
                if (session != null) session.entityIdToHologram().put(snapshot.entityId(), id);
            } else if (!snapshot.equals(old.get(i))) {
                renderer().update(player, old.get(i), snapshot);
                metrics.incrementUpdatePackets();
                metrics.incrementFingerprintCacheMisses();
            } else {
                metrics.incrementFingerprintCacheHits();
            }
        }
        if (next.isEmpty()) {
            displays.remove(key);
            if (session != null) session.fingerprints().remove(id);
        } else {
            displays.put(key, next);
            viewerService.setFingerprint(player, id, RenderFingerprint.compute(next.get(0), page));
        }
    }

    private static boolean sameEntity(RenderSnapshot a, RenderSnapshot b) {
        return a.entityId() == b.entityId() && a.entityType() == b.entityType() && a.location().equals(b.location())
            && a.offsetX() == b.offsetX() && a.offsetY() == b.offsetY() && a.offsetZ() == b.offsetZ();
    }

    private void destroy(ServerPlayer player, int entityId) {
        var session = viewerService.existing(player.getUUID());
        if (session != null) session.forgetEntity(entityId);
        renderer().hide(player, entityId);
        metrics.incrementDestroyPackets();
    }

    public void hideHologram(ServerPlayer player, int entityId) {
        var old = displays.remove(new View(player.getUUID(), entityId));
        if (old != null) for (var snapshot : old) destroy(player, snapshot.entityId());
    }

    public static boolean permitted(ServerPlayer player, String node) {
        return node.isBlank() || player.hasPermissions(2) || PermissionAPI.hasPermission(player.getUUID(), node);
    }

    public static boolean visibleLine(ServerPlayer player, HologramLine line) {
        String condition = line.extras().condition();
        if (!permitted(player, line.requiredPermission())) return false;
        if (condition.isBlank()) return true;
        if (condition.startsWith("score:")) {
            String[] parts = condition.split(":");
            if (parts.length != 3) return false;
            try {
                return com.pedrodalben.bigbangessentials.holograms.service.Scores.meets(player,parts[1],Integer.parseInt(parts[2]));
            } catch (NumberFormatException ex) { return false; }
        }
        if (condition.startsWith("!")) return !permitted(player, condition.substring(1));
        return permitted(player, condition);
    }

    public int allowedPage(HologramDefinition def, ServerPlayer player, int start, int direction) {
        int size = def.pages().size();
        for (int i = 0; i < size; i++) {
            int index = Math.floorMod(start + direction * i, size);
            var page = def.pages().get(index);
            if (!permitted(player, page.requiredPermission())) continue;
            for (var line : page.lines()) {
                if (visibleLine(player, line)) return index;
            }
        }
        return -1;
    }

    private List<RenderSnapshot> layout(HologramRegistry.ManagedHologram hologram, ServerPlayer player,
                                        long tick, int pageIndex, List<RenderSnapshot> old) {
        if (pageIndex < 0) return List.of();
        var def = hologram.definition();
        var page = def.pages().get(pageIndex);
        var lines = page.lines();
        if (pageIndex == 0 && !hologram.extraLines().isEmpty()) {
            lines = new ArrayList<>(lines);
            lines.addAll(hologram.extraLines());
        }
        if (lines == page.lines() && !page.needsLayout() && page.flags().isEmpty()) {
            return List.of(buildSnapshot(hologram, player, tick, pageIndex));
        }
        List<RenderSnapshot> result = new ArrayList<>();
        double height = 0;
        for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
            var line = lines.get(lineIndex);
            if (!visibleLine(player, line)) continue;
            int index = result.size();
            int entityId = index == 0 ? hologram.entityId()
                : index < old.size() ? old.get(index).entityId() : registry.allocateEntityId();
            UUID uuid = index == 0 ? hologram.entityUuid()
                : index < old.size() ? old.get(index).entityUuid() : UUID.randomUUID();
            var flags = EnumSet.noneOf(HologramFlag.class);
            flags.addAll(def.flags());
            flags.addAll(page.flags());
            flags.addAll(line.flags());
            boolean fixed = flags.contains(HologramFlag.STATIC_CONTENT);
            Component text = Component.empty();
            boolean object = line.contentType() != HologramContentType.TEXT;
            if (!object) {
                text = placeholderEngine.resolveLines(def, List.of(line), player,
                    !fixed && !flags.contains(HologramFlag.DISABLE_PLACEHOLDERS)).component();
                if (!fixed && !flags.contains(HologramFlag.DISABLE_ANIMATIONS) && animationEngine.hasAnimation(text.getString())) {
                    text = Component.literal(animationEngine.processAnimation(text.getString(), (int) tick, player.getUUID()));
                }
            }
            float scale = def.scale() * line.scale();
            if (line.contentType() == HologramContentType.SMALL_HEAD) scale *= 0.5F;
            var facing = line.contentType() == HologramContentType.BLOCK ? Display.BillboardConstraints.FIXED : def.billboard();
            if (line.facing() != null) {
                for (var mode : Display.BillboardConstraints.values()) {
                    if (mode.name().equalsIgnoreCase(line.facing())) facing = mode;
                }
            }
            // Object displays are centered on the slot. Text displays start at its baseline.
            double slot = line.height() * def.scale() * hologram.style(tick,false).y();
            double offsetY = def.offsetY() + line.offsetY() - height;
            if (object) offsetY -= slot / 2;
            else if (!result.isEmpty()) offsetY -= 0.25 * scale * hologram.style(tick,false).y();
            double center = line.contentType() == HologramContentType.BLOCK ? scale / 2.0 : 0;
            byte style = textFlags(def);
            if (flags.contains(HologramFlag.DISABLE_SHADOW)) style &= ~TEXT_FLAG_SHADOW;
            result.add(new RenderSnapshot(entityId, uuid, def.location(), def.offsetX() + line.offsetX() - center,
                offsetY - center, def.offsetZ() + line.offsetZ() - center,
                text, def.lineWidth(), def.textOpacity(), def.backgroundColor(), style, def.viewDistance(),
                facing, scale, object ? line : null, hologram.style(tick,object && !fixed && !flags.contains(HologramFlag.DISABLE_ANIMATIONS)), null));
            if (lineIndex < page.lines().size() && !flags.contains(HologramFlag.DISABLE_ACTIONS)
                && (!page.actions().isEmpty() || !line.extras().actions().isEmpty())) {
                var display = result.get(index);
                var target = HitTarget.forLine(display, pageIndex, lineIndex, line);
                int slotId = result.size();
                var previous = slotId < old.size() ? old.get(slotId) : null;
                boolean reuse = previous != null && target.equals(previous.hit());
                result.add(new RenderSnapshot(reuse ? previous.entityId() : registry.allocateEntityId(),
                    reuse ? previous.entityUuid() : UUID.randomUUID(), def.location(), def.offsetX()+line.offsetX(),
                    object ? offsetY-target.height()/2 : offsetY, def.offsetZ()+line.offsetZ(), Component.empty(),
                    0, (byte)0, 0, (byte)0, def.viewDistance(), facing, 1, null, DisplayStyle.DEFAULT, target));
            }
            height += slot;
        }
        return result;
    }

    public RenderSnapshot buildSnapshot(HologramRegistry.ManagedHologram hologram, ServerPlayer player, long animationTick) {
        List<RenderSnapshot> snapshots = layout(hologram, player, animationTick, effectivePage(hologram, player), List.of());
        if (snapshots.isEmpty()) throw new IllegalStateException("No visible hologram page");
        return snapshots.get(0);
    }

    public int effectivePage(HologramRegistry.ManagedHologram hologram, ServerPlayer player) {
        Integer override = viewerService.getCurrentPage(player, hologram.definition().id());
        int page = override == null ? hologram.activePage() : override;
        int start = Math.min(Math.max(page, 0), hologram.definition().pages().size() - 1);
        return allowedPage(hologram.definition(), player, start, 1);
    }

    private RenderSnapshot buildSnapshot(HologramRegistry.ManagedHologram hologram, ServerPlayer player,
                                         long animationTick, int page) {
        HologramDefinition def = hologram.definition();
        boolean disablePlaceholders = def.flags().contains(HologramFlag.DISABLE_PLACEHOLDERS) || def.flags().contains(HologramFlag.STATIC_CONTENT);
        boolean disableAnimations = def.flags().contains(HologramFlag.DISABLE_ANIMATIONS) || def.flags().contains(HologramFlag.STATIC_CONTENT);

        Component text;
        var cached = hologram.globalCache();
        int version = placeholderEngine.version();
        if (cached != null && cached.page() == page && cached.version() == version
            && cached.expiresAtTick() >= animationTick) {
            text = cached.component();
        } else {
            var resolved = placeholderEngine.resolve(def, page, player, !disablePlaceholders);
            text = resolved.component();
            String raw = disableAnimations ? "" : text.getString();
            boolean animated = raw.contains("<#ANIM:") && animationEngine.hasAnimation(raw);
            if (animated) {
                text = Component.literal(animationEngine.processAnimation(raw, (int) animationTick, player.getUUID()));
            }
            if (!resolved.playerScoped() && !animated) {
                long expires = hologram.hasAnyPlaceholders() && !disablePlaceholders ? animationTick : Long.MAX_VALUE;
                hologram.setGlobalCache(new HologramRegistry.ComponentCache(text, expires, page, version));
            }
        }

        return new RenderSnapshot(
            hologram.entityId(),
            hologram.entityUuid(),
            def.location(),
            def.offsetX(),
            def.offsetY(),
            def.offsetZ(),
            text,
            def.lineWidth(),
            def.textOpacity(),
            def.backgroundColor(),
            textFlags(def),
            def.viewDistance(),
            def.billboard(),
            def.scale(), null, hologram.style(animationTick,false), null
        );
    }

    private static byte textFlags(HologramDefinition definition) {
        byte flags = 0;
        if (definition.shadow() && !definition.flags().contains(HologramFlag.DISABLE_SHADOW)) {
            flags |= TEXT_FLAG_SHADOW;
        }
        if (definition.seeThrough()) {
            flags |= TEXT_FLAG_SEE_THROUGH;
        }
        return flags;
    }
}
