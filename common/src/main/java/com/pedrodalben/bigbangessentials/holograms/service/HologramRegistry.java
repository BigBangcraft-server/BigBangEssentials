package com.pedrodalben.bigbangessentials.holograms.service;

import com.pedrodalben.bigbangessentials.holograms.api.HologramDefinition;
import com.pedrodalben.bigbangessentials.holograms.visibility.ChunkSpatialIndex;
import com.pedrodalben.bigbangessentials.holograms.api.HologramVisibilityPolicy;
import com.pedrodalben.bigbangessentials.holograms.api.HologramLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.pedrodalben.bigbangessentials.holograms.api.HologramLine;
import com.pedrodalben.bigbangessentials.holograms.render.DisplayStyle;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class HologramRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(HologramRegistry.class);

    private final Map<String, ManagedHologram> holograms = new LinkedHashMap<>();
    private final ChunkSpatialIndex spatialIndex = new ChunkSpatialIndex();
    private final Map<ResourceLocation, Set<String>> globals = new HashMap<>();
    private final AtomicInteger nextEntityId = new AtomicInteger(1_500_000_000);

    public ManagedHologram add(HologramDefinition definition) {
        return add(definition, false, false);
    }

    public ManagedHologram add(HologramDefinition definition, boolean hasAnyPlaceholders, boolean playerScopedPlaceholders) {
        String id = HologramDefinition.normalizeId(definition.id());
        ManagedHologram existing = holograms.get(id);
        int entityId = existing != null ? existing.entityId : nextEntityId.getAndIncrement();
        UUID entityUuid = existing != null ? existing.entityUuid
            : UUID.nameUUIDFromBytes(("bigbang-hologram:" + id).getBytes(StandardCharsets.UTF_8));
        ManagedHologram hologram = new ManagedHologram(entityId, entityUuid, definition, hasAnyPlaceholders, playerScopedPlaceholders);
        holograms.put(id, hologram);
        if (existing != null) {
            removeGlobal(existing.definition);
            hologram.viewers.addAll(existing.viewers);
        }
        HologramLocation loc = definition.location();
        spatialIndex.add(id, new HologramLocation(loc.dimension(), loc.x() + definition.offsetX(),
            loc.y() + definition.offsetY(), loc.z() + definition.offsetZ()));
        if (definition.visibilityPolicy() == HologramVisibilityPolicy.GLOBAL) {
            globals.computeIfAbsent(loc.dimensionId(), ignored -> new HashSet<>()).add(id);
        }
        LOGGER.debug("Registered hologram {}", id);
        return hologram;
    }

    public ManagedHologram remove(String id) {
        String normalized = HologramDefinition.normalizeId(id);
        ManagedHologram removed = holograms.remove(normalized);
        if (removed != null) {
            removeGlobal(removed.definition);
            spatialIndex.remove(normalized);
            LOGGER.debug("Unregistered hologram {}", normalized);
        }
        return removed;
    }

    public ManagedHologram get(String id) {
        return holograms.get(HologramDefinition.normalizeId(id));
    }

    public boolean contains(String id) {
        return holograms.containsKey(HologramDefinition.normalizeId(id));
    }

    public Collection<HologramDefinition> getAll() {
        List<HologramDefinition> definitions = new ArrayList<>();
        for (ManagedHologram hologram : holograms.values()) {
            definitions.add(hologram.definition);
        }
        return definitions;
    }

    public Collection<ManagedHologram> getAllManaged() {
        return Collections.unmodifiableCollection(holograms.values());
    }

    public void clear() {
        holograms.clear();
        spatialIndex.clear();
        globals.clear();
        LOGGER.debug("Cleared all holograms from registry");
    }

    public int size() {
        return holograms.size();
    }

    public Set<String> queryNearby(ResourceLocation dimension, double x, double z, int radius) {
        return spatialIndex.query(dimension, x, z, radius);
    }

    private void removeGlobal(HologramDefinition def) {
        ResourceLocation dimension = def.location().dimensionId();
        Set<String> ids = globals.get(dimension);
        if (ids != null && ids.remove(def.id()) && ids.isEmpty()) globals.remove(dimension);
    }

    public Set<String> candidates(ResourceLocation dimension, double x, double z, int radius) {
        Set<String> ids = queryNearby(dimension, x, z, radius);
        ids.addAll(globals.getOrDefault(dimension, Set.of()));
        return ids;
    }

    ManagedHologram byCanonicalId(String id) {
        return holograms.get(id);
    }

    public int allocateEntityId() {
        return nextEntityId.getAndIncrement();
    }

    public record ComponentCache(Component component, long expiresAtTick, int page, int version) {}

    public static final class ManagedHologram {
        private final int entityId;
        private final UUID entityUuid;
        private final HologramDefinition definition;
        private final boolean hasAnyPlaceholders;
        private final boolean playerScopedPlaceholders;
        final Set<UUID> viewers = new HashSet<>();
        boolean animated;
        private final DisplayStyle baseStyle;
        private long styleTick = Long.MIN_VALUE;
        private DisplayStyle animatedStyle;

        public DisplayStyle style(long tick, boolean animate) {
            if (!animate || !objectAnimation) return baseStyle;
            if (animatedStyle == null || styleTick != tick) {
                animatedStyle = DisplayStyle.of(definition, tick, true);
                styleTick = tick;
            }
            return animatedStyle;
        }

        boolean objectAnimation;
        boolean npcUnavailable;
        boolean clock;
        List<HologramLine> extraLines = List.of();
        public List<HologramLine> extraLines() { return extraLines; }
        final boolean restricted;
        long nextPageTick = Long.MAX_VALUE;
        long nextContentTick = Long.MAX_VALUE;
        private int activePage;
        private long nextUpdateTick = Long.MAX_VALUE;
        private ComponentCache globalCache;

        public ManagedHologram(int entityId, UUID entityUuid, HologramDefinition definition,
                               boolean hasAnyPlaceholders, boolean playerScopedPlaceholders) {
            this.entityId = entityId;
            this.entityUuid = entityUuid;
            this.definition = definition;
            this.baseStyle = DisplayStyle.of(definition,0,false);
            this.restricted = definition.pages().stream().anyMatch(page -> !page.requiredPermission().isBlank()
                || page.lines().stream().anyMatch(line -> !line.requiredPermission().isBlank() || !line.extras().condition().isBlank()));
            this.activePage = Math.min(definition.defaultPage(), definition.pages().size() - 1);
            this.hasAnyPlaceholders = hasAnyPlaceholders;
            this.playerScopedPlaceholders = playerScopedPlaceholders;
        }

        public int entityId() {
            return entityId;
        }

        public UUID entityUuid() {
            return entityUuid;
        }

        public HologramDefinition definition() {
            return definition;
        }

        public boolean hasAnyPlaceholders() {
            return hasAnyPlaceholders;
        }

        public boolean playerScopedPlaceholders() {
            return playerScopedPlaceholders;
        }

        private int duration(int page) {
            int override = definition.pages().get(page).durationTicks();
            return override > 0 ? override : definition.pageSwitchIntervalTicks();
        }

        // Skip complete cycles when a viewer returns after a long absence.
        void advancePages(long now) {
            int size = definition.pages().size();
            if (definition.pageSwitchIntervalTicks() <= 0 || size < 2) return;
            if (nextPageTick == Long.MAX_VALUE) nextPageTick = now + duration(activePage);
            if (nextPageTick > now) return;
            if (now > nextPageTick) {
                long cycle = 0;
                for (int i = 0; i < size; i++) cycle += duration(i);
                nextPageTick += ((now - nextPageTick) / cycle) * cycle;
            }
            while (nextPageTick <= now) {
                activePage = (activePage + 1) % size;
                nextPageTick += duration(activePage);
            }
        }

        public int activePage() {
            return activePage;
        }

        public void setActivePage(int activePage) {
            this.activePage = activePage;
        }

        public long nextUpdateTick() {
            return nextUpdateTick;
        }

        public void setNextUpdateTick(long nextUpdateTick) {
            this.nextUpdateTick = nextUpdateTick;
        }

        public ComponentCache globalCache() {
            return globalCache;
        }

        public void setGlobalCache(ComponentCache globalCache) {
            this.globalCache = globalCache;
        }

    }
}
