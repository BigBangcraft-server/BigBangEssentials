package com.pedrodalben.bigbangessentials.holograms.service;

import com.pedrodalben.bigbangessentials.holograms.action.ActionEngine;
import com.pedrodalben.bigbangessentials.holograms.action.InteractionHandler;
import com.pedrodalben.bigbangessentials.holograms.animation.AnimationConfig;
import com.pedrodalben.bigbangessentials.holograms.animation.AnimationEngine;
import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.holograms.config.HologramConfig;
import com.pedrodalben.bigbangessentials.holograms.config.HologramConfigStore;
import com.pedrodalben.bigbangessentials.holograms.event.*;
import com.pedrodalben.bigbangessentials.holograms.metrics.MetricsService;
import com.pedrodalben.bigbangessentials.holograms.metrics.TickProfiler;
import com.pedrodalben.bigbangessentials.holograms.migration.LegacyCrateHologramCleaner;
import com.pedrodalben.bigbangessentials.holograms.persistence.HologramPersistenceService;
import com.pedrodalben.bigbangessentials.holograms.placeholder.BuiltInPlaceholders;
import com.pedrodalben.bigbangessentials.holograms.placeholder.PlaceholderEngine;
import com.pedrodalben.bigbangessentials.holograms.render.RenderService;
import com.pedrodalben.bigbangessentials.holograms.viewer.ViewerService;
import com.pedrodalben.bigbangessentials.util.Platform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.UnaryOperator;

public final class BigBangHologramsManager implements HologramService {
    private static final Logger LOGGER = LoggerFactory.getLogger(BigBangHologramsManager.class);
    private static final BigBangHologramsManager INSTANCE = new BigBangHologramsManager();

    private final HologramRegistry registry;
    private final ViewerService viewerService;
    private final RenderService renderService;
    private final MetricsService metrics;
    private final PlaceholderEngine placeholderEngine;
    private final AnimationEngine animationEngine;
    private final ActionEngine actionEngine;
    private final InteractionHandler interactionHandler;
    private final HologramPersistenceService persistenceService;
    private final HologramConfigStore configStore;
    private final LegacyCrateHologramCleaner legacyCleaner;
    private final List<HologramLifecycleListener> lifecycleListeners;
    private final NavigableSet<ScheduledContentUpdate> scheduledUpdates;

    private HologramConfig config = HologramConfig.defaults();
    private TickProfiler profiler;
    private long tickCounter;
    private int viewerRoundRobinIndex;
    private boolean initialized;

    private BigBangHologramsManager() {
        this(new HologramPersistenceService());
    }

    BigBangHologramsManager(HologramPersistenceService persistenceService) {
        this.registry = new HologramRegistry();
        this.viewerService = new ViewerService();
        this.metrics = MetricsService.getInstance();
        this.placeholderEngine = new PlaceholderEngine();
        this.animationEngine = new AnimationEngine(AnimationConfig.defaults().minimumIntervalTicks());
        this.configStore = new HologramConfigStore();
        this.legacyCleaner = new LegacyCrateHologramCleaner();
        this.lifecycleListeners = new CopyOnWriteArrayList<>();
        this.scheduledUpdates = new TreeSet<>(Comparator.comparingLong(ScheduledContentUpdate::tick)
            .thenComparing(ScheduledContentUpdate::hologramId));

        this.renderService = new RenderService(registry, viewerService, metrics, placeholderEngine, animationEngine);
        this.actionEngine = new ActionEngine(this::switchPageForPlayer);

        this.interactionHandler = new InteractionHandler(actionEngine);
        this.persistenceService = persistenceService;

        registerPlaceholderResolver(new PlayerPlaceholderResolver());
        registerPlaceholderResolver(live);
        BuiltInPlaceholders.registerAll(placeholderEngine);
    }

    public static BigBangHologramsManager getInstance() {
        return INSTANCE;
    }

    public synchronized void initialize() {
        if (initialized) {
            return;
        }
        this.config = configStore.load();
        profiler = config.debugMetrics() ? new TickProfiler() : null;
        this.initialized = true;

        if (config.persistenceEnabled()) {
            for (HologramDefinition definition : persistenceService.loadAll()) {
                upsert(definition, false);
            }
            for (ServerPlayer player : onlinePlayers()) syncViewer(player);
        }

        if (config.cleanupEnabled() && config.cleanupOnServerStart()) {
            legacyCleaner.cleanupLoadedLevels();
        }

        LOGGER.info("BigBangHolograms initialized with {} hologram(s)", registry.size());
    }

    public synchronized void tick() {
        if (!initialized || !config.enabled()) {
            return;
        }
        TickProfiler sample = profiler;
        if (sample != null) sample.begin();
        try {
            tickCounter++;
            syncViewers();
            processScheduledUpdates();
            live.tick(tickCounter, config.maxLinesPerHologram(), config.maxCharactersPerLine(), h -> refreshViewers(h,false));
        } finally {
            if (sample != null) sample.end();
        }
    }

    public synchronized String timingSummary() {
        return profiler == null ? "Ative performance.debugMetrics em holograms.json para medir os ticks" : profiler.summary();
    }

    public synchronized void onPlayerDisconnect(ServerPlayer player) {
        ViewerService.ViewerSession session = viewerService.removeSession(player.getUUID());
        if (session == null) {
            return;
        }
        for (String hologramId : session.visibleIds()) {
            HologramRegistry.ManagedHologram hologram = registry.get(hologramId);
            if (hologram != null) {
                renderService.hideHologram(player, hologram.entityId());
                detach(hologram, player);
                lifecycleListeners.forEach(listener -> listener.onHidden(hologram.definition(), player));
            }
        }
    }

    public synchronized void onPlayerStateInvalidated(ServerPlayer player) {
        ViewerService.ViewerSession session = viewerService.getSession(player);
        for (String hologramId : new ArrayList<>(session.visibleIds())) {
            HologramRegistry.ManagedHologram hologram = registry.get(hologramId);
            if (hologram != null) {
                renderService.hideHologram(player, hologram.entityId());
                detach(hologram, player);
                lifecycleListeners.forEach(listener -> listener.onHidden(hologram.definition(), player));
                HologramEventBus.get().post(new HologramHideEvent(hologram.definition(), player));
            }
        }
        viewerService.invalidate(player);
    }

    public synchronized void syncPlayerNow(ServerPlayer player) {
        ensureInitialized();
        syncViewer(player);
    }

    public void fireOnShown(HologramDefinition definition, ServerPlayer player) {
        lifecycleListeners.forEach(listener -> listener.onShown(definition, player));
        HologramEventBus.get().post(new HologramShowEvent(definition, player));
    }

    public LegacyCrateHologramCleaner getLegacyCleaner() {
        return legacyCleaner;
    }

    public HologramRegistry getRegistry() {
        return registry;
    }

    public ViewerService getViewerService() {
        return viewerService;
    }

    public RenderService getRenderService() {
        return renderService;
    }

    public MetricsService getMetrics() {
        return metrics;
    }

    public PlaceholderEngine getPlaceholderEngine() {
        return placeholderEngine;
    }

    public AnimationEngine getAnimationEngine() {
        return animationEngine;
    }

    public ActionEngine getActionEngine() {
        return actionEngine;
    }

    public InteractionHandler getInteractionHandler() {
        return interactionHandler;
    }

    public synchronized int switchPageForPlayer(ServerPlayer player, String hologramId, int pageIndex) {
        HologramRegistry.ManagedHologram hologram = registry.get(hologramId);
        if (hologram == null) return -1;
        hologramId = hologram.definition().id();
        var session = viewerService.getSession(player);
        var rendered = session.fingerprints().get(hologramId);
        int current = rendered == null ? session.currentPages().getOrDefault(hologramId, hologram.activePage())
            : rendered.pageIndex();
        int count = hologram.definition().pages().size();
        int target = switch (pageIndex) {
            case -1 -> (current + 1) % count;
            case -2 -> Math.floorMod(current - 1, count);
            default -> Math.max(0, Math.min(pageIndex, count - 1));
        };
        int direction = pageIndex == -2 ? -1 : 1;
        target = renderService.allowedPage(hologram.definition(), player, target, direction);
        if (target < 0) {
            syncViewer(player);
            return -1;
        }
        session.currentPages().put(hologramId, target);
        if (session.visibleIds().contains(hologramId)) {
            renderService.updateHologram(player, hologram, tickCounter);
        }
        return target;
    }

    @Override
    public synchronized Optional<HologramHandle> find(String id) {
        String normalized = HologramDefinition.normalizeId(id);
        return registry.contains(normalized)
            ? Optional.of(new HologramHandle(this, normalized))
            : Optional.empty();
    }

    @Override
    public synchronized Optional<HologramDefinition> findDefinition(String id) {
        String normalized = HologramDefinition.normalizeId(id);
        HologramRegistry.ManagedHologram hologram = registry.get(normalized);
        return hologram == null ? Optional.empty() : Optional.of(hologram.definition());
    }

    @Override
    public synchronized boolean exists(String id) {
        return registry.contains(HologramDefinition.normalizeId(id));
    }

    @Override
    public synchronized HologramHandle create(HologramDefinition definition) {
        String id = HologramDefinition.normalizeId(definition.id());
        if (registry.contains(id)) {
            throw new IllegalArgumentException("Hologram already exists: " + id);
        }
        return createOrUpdate(definition);
    }

    @Override
    public synchronized HologramHandle createOrUpdate(HologramDefinition definition) {
        ensureInitialized();
        ensureMainThread();
        return new HologramHandle(this, upsert(definition, true).definition().id());
    }

    @Override
    public synchronized Optional<HologramHandle> update(String id, UnaryOperator<HologramDefinitionBuilder> mutator) {
        String normalized = HologramDefinition.normalizeId(id);
        HologramRegistry.ManagedHologram existing = registry.get(normalized);
        if (existing == null) {
            return Optional.empty();
        }
        HologramDefinition mutated = mutator.apply(existing.definition().toBuilder()).build();
        return Optional.of(createOrUpdate(mutated));
    }

    @Override
    public synchronized boolean delete(String id) {
        ensureInitialized();
        ensureMainThread();
        String normalized = HologramDefinition.normalizeId(id);
        return removeDefinition(normalized, true);
    }

    private boolean removeDefinition(String normalized, boolean deleteFile) {
        live.remove(normalized);
        HologramRegistry.ManagedHologram removed = registry.remove(normalized);
        if (removed == null) {
            return false;
        }
        cancelUpdate(removed);
        for (ServerPlayer player : onlinePlayers()) {
            ViewerService.ViewerSession session = viewerService.getSession(player);
            session.currentPages().remove(normalized);
            if (session.visibleIds().contains(normalized)) {
                renderService.hideHologram(player, removed.entityId());
                session.forget(normalized, removed.entityId());
                lifecycleListeners.forEach(listener -> listener.onHidden(removed.definition(), player));
            }
            session.forcedShown().remove(normalized);
            session.forcedHidden().remove(normalized);
        }
        if (deleteFile && removed.definition().persistent()) persistenceService.delete(normalized);
        lifecycleListeners.forEach(listener -> listener.onDeleted(normalized));
        HologramEventBus.get().post(new HologramDeleteEvent(removed.definition()));
        LOGGER.debug("Deleted hologram {}", normalized);
        return true;
    }

    @Override
    public synchronized int deleteByOwner(String ownerId) {
        if (ownerId == null || ownerId.isBlank()) {
            return 0;
        }
        List<String> ids = new ArrayList<>();
        for (HologramRegistry.ManagedHologram hologram : registry.getAllManaged()) {
            if (ownerId.equalsIgnoreCase(hologram.definition().ownerId())) {
                ids.add(hologram.definition().id());
            }
        }
        for (String id : ids) {
            delete(id);
        }
        return ids.size();
    }

    @Override
    public synchronized void showTo(ServerPlayer player, String id) {
        String normalized = HologramDefinition.normalizeId(id);
        HologramRegistry.ManagedHologram hologram = registry.get(normalized);
        if (hologram == null) {
            throw new IllegalArgumentException("Unknown hologram: " + normalized);
        }
        ViewerService.ViewerSession session = viewerService.getSession(player);
        session.forcedHidden().remove(normalized);
        session.forcedShown().add(normalized);
        syncViewer(player);
    }

    @Override
    public synchronized void hideFrom(ServerPlayer player, String id) {
        String normalized = HologramDefinition.normalizeId(id);
        ViewerService.ViewerSession session = viewerService.getSession(player);
        session.forcedShown().remove(normalized);
        session.forcedHidden().add(normalized);
        HologramRegistry.ManagedHologram hologram = registry.get(normalized);
        if (hologram != null && session.visibleIds().contains(normalized)) {
            session.forget(normalized, hologram.entityId());
            renderService.hideHologram(player, hologram.entityId());
            detach(hologram, player);
            lifecycleListeners.forEach(listener -> listener.onHidden(hologram.definition(), player));
        }
    }

    public synchronized void replaceAdministrative(List<HologramDefinition> defs, List<String> removed) throws java.io.IOException {
        ensureInitialized();
        ensureMainThread();
        if (!config.persistenceEnabled()) throw new IllegalStateException("Persistência desativada");
        persistenceService.restoreBatch(defs,removed);
        Set<String> changed = new HashSet<>();
        for (var def : defs) {
            upsert(def, false);
            changed.add(def.id());
        }
        for (String id : removed) removeDefinition(id,false);
        for (ServerPlayer player : onlinePlayers()) syncViewer(player, changed);
    }

    public synchronized void savePersistent() {
        ensureInitialized();
        ensureMainThread();
        persistenceService.saveAll(registry.getAll().stream().filter(HologramDefinition::persistent).toList());
    }

    @Override
    public synchronized void reload() {
        ensureInitialized();
        ensureMainThread();
        this.config = configStore.load();
        profiler = config.debugMetrics() ? new TickProfiler() : null;

        if (config.persistenceEnabled()) {
            persistenceService.flush();
        }

        List<HologramDefinition> persistent = config.persistenceEnabled() ? persistenceService.loadAll() : List.of();
        Set<String> desiredPersistentIds = new HashSet<>();
        for (HologramDefinition definition : persistent) {
            desiredPersistentIds.add(definition.id());
            upsert(definition, false);
        }
        List<String> toDelete = new ArrayList<>();
        for (HologramRegistry.ManagedHologram hologram : registry.getAllManaged()) {
            if (hologram.definition().persistent() && !desiredPersistentIds.contains(hologram.definition().id())) {
                toDelete.add(hologram.definition().id());
            }
        }
        for (String id : toDelete) {
            removeDefinition(id, false);
        }
        for (ServerPlayer player : onlinePlayers()) syncViewer(player, desiredPersistentIds);
        if (config.cleanupEnabled() && config.cleanupOnServerStart()) {
            legacyCleaner.cleanupLoadedLevels();
        }
    }

    @Override
    public synchronized void shutdown() {
        if (!initialized) {
            return;
        }
        persistenceService.shutdown();
        for (ServerPlayer player : onlinePlayers()) {
            onPlayerDisconnect(player);
        }
        renderService.clear();
        viewerService.clear();
        live.clear();
        registry.clear();
        scheduledUpdates.clear();
        initialized = false;
    }

    @Override
    public synchronized Collection<HologramDefinition> getDefinitions() {
        return registry.getAll();
    }

    @Override
    public synchronized HologramStats getStats() {
        int persistent = 0;
        int crates = 0;
        int viewerEntries = 0;
        for (HologramRegistry.ManagedHologram hologram : registry.getAllManaged()) {
            viewerEntries += hologram.viewers.size();
            if (hologram.definition().persistent()) {
                persistent++;
            }
            if (hologram.definition().id().startsWith("bigbangessentials:crate/")) {
                crates++;
            }
        }
        int sessionCount = viewerService.getSessionCount();
        return metrics.buildStats(registry.size(), persistent, crates, sessionCount, viewerEntries,
            sessionCount == 0 ? 0.0 : (double) viewerEntries / sessionCount, scheduledUpdates.size());
    }

    @Override
    public void registerPlaceholderResolver(HologramPlaceholderResolver resolver) {
        placeholderEngine.register(resolver);
    }

    @Override
    public void registerLifecycleListener(HologramLifecycleListener listener) {
        lifecycleListeners.add(listener);
    }

    public synchronized void enableHologram(String id) {
        HologramRegistry.ManagedHologram hologram = registry.get(HologramDefinition.normalizeId(id));
        if (hologram != null) {
            HologramDefinition enabled = hologram.definition().toBuilder().enabled(true).build();
            upsert(enabled, true);
            HologramEventBus.get().post(new HologramEnableEvent(enabled));
        }
    }

    public synchronized void disableHologram(String id) {
        HologramRegistry.ManagedHologram hologram = registry.get(HologramDefinition.normalizeId(id));
        if (hologram != null) {
            HologramDefinition disabled = hologram.definition().toBuilder().enabled(false).build();
            upsert(disabled, true);
            HologramEventBus.get().post(new HologramDisableEvent(disabled));
        }
    }

    private HologramRegistry.ManagedHologram upsert(HologramDefinition requested, boolean persist) {
        HologramDefinition sanitized = sanitize(requested);
        PlaceholderEngine.PlaceholderSummary placeholderSummary = placeholderEngine.inspect(sanitized);
        var previous = registry.get(sanitized.id());
        boolean isNew = previous == null;
        if (previous != null) cancelUpdate(previous);
        HologramRegistry.ManagedHologram hologram = registry.add(sanitized, placeholderSummary.hasPlaceholders(), placeholderSummary.playerScoped());
        if (previous != null && java.util.Objects.equals(previous.definition().metadata().get("source.file"),sanitized.metadata().get("source.file"))
            && java.util.Objects.equals(previous.definition().metadata().get("source.ranking"),sanitized.metadata().get("source.ranking"))) {
            int limit = config.maxLinesPerHologram() - sanitized.pages().get(0).lines().size();
            hologram.extraLines = previous.extraLines.stream().limit(limit).toList();
        }
        live.register(hologram);
        hologram.clock = sanitized.pages().stream().flatMap(p -> p.lines().stream())
            .anyMatch(l -> l.text() != null && (l.text().contains("{countdown}") || l.text().contains("{event:")));
        if (!sanitized.flags().contains(HologramFlag.DISABLE_ANIMATIONS)) {
            hologram.animated = sanitized.pages().stream().flatMap(page -> page.lines().stream())
                .anyMatch(line -> animationEngine.hasAnimation(line.text()));
            hologram.objectAnimation = sanitized.metadata().containsKey("visual.animation")
                && !sanitized.metadata().get("visual.animation").startsWith("off")
                && sanitized.pages().stream().flatMap(page -> page.lines().stream())
                    .anyMatch(line -> line.contentType() != HologramContentType.TEXT);
        }
        scheduleIfDynamic(hologram);
        if (persist && sanitized.persistent()) {
            persistenceService.save(sanitized);
        }
        // Loading is reconciled once after the full batch is registered.
        if (persist) {
            if (previous != null && !previous.restricted && !hologram.restricted && sameAudience(previous.definition(), sanitized)) {
                refreshViewers(hologram, false);
            } else {
                reconcileVisibility(hologram, previous);
            }
        }
        if (isNew) {
            lifecycleListeners.forEach(listener -> listener.onCreated(sanitized));
            HologramEventBus.get().post(new HologramCreateEvent(sanitized));
            LOGGER.debug("Created hologram {}", sanitized.id());
        } else {
            lifecycleListeners.forEach(listener -> listener.onUpdated(sanitized));
            LOGGER.debug("Updated hologram {}", sanitized.id());
        }
        return hologram;
    }

    private static boolean samePosition(HologramDefinition a, HologramDefinition b) {
        return a.location().equals(b.location()) && a.offsetX() == b.offsetX()
            && a.offsetY() == b.offsetY() && a.offsetZ() == b.offsetZ();
    }

    private static boolean sameAudience(HologramDefinition a, HologramDefinition b) {
        return samePosition(a, b) && a.enabled() == b.enabled()
            && a.visibilityPolicy() == b.visibilityPolicy() && a.displayDistance() == b.displayDistance()
            && a.viewDistance() == b.viewDistance() && a.hideInSpectator() == b.hideInSpectator()
            && a.requiredPermission().equals(b.requiredPermission()) && a.flags().equals(b.flags());
    }

    private final LiveContent live = new LiveContent(this);

    void follow(HologramRegistry.ManagedHologram old, HologramLocation location, boolean absent) {
        var def = old.definition();
        if (registry.get(def.id()) != old) return;
        upsert(def.toBuilder().location(location).build(), false);
        var current = registry.get(def.id());
        current.npcUnavailable = absent;
        reconcileVisibility(current, old);
    }

    private void reconcileVisibility(HologramRegistry.ManagedHologram hologram, HologramRegistry.ManagedHologram previous) {
        HologramDefinition def = hologram.definition();
        boolean moved = previous != null && !samePosition(previous.definition(), def);
        for (ServerPlayer player : onlinePlayers()) {
            ViewerService.ViewerSession session = viewerService.getSession(player);
            boolean visible = session.visibleIds().contains(def.id());
            if (!visible && !shouldRenderTo(player, session, hologram, distanceSq(hologram, player))) continue;
            syncViewer(player);
            if (visible && session.visibleIds().contains(def.id())) {
                // Metadata packets cannot move a virtual entity.
                if (moved) renderService.respawn(player, hologram, tickCounter);
                else renderService.updateHologram(player, hologram, tickCounter);
            }
        }
    }

    private void cancelUpdate(HologramRegistry.ManagedHologram hologram) {
        scheduledUpdates.remove(new ScheduledContentUpdate(hologram.definition().id(), hologram.nextUpdateTick()));
    }

    private void detach(HologramRegistry.ManagedHologram hologram, ServerPlayer player) {
        if (hologram.viewers.remove(player.getUUID()) && hologram.viewers.isEmpty()) {
            cancelUpdate(hologram);
            hologram.setNextUpdateTick(Long.MAX_VALUE);
            hologram.nextContentTick = Long.MAX_VALUE;
            hologram.setGlobalCache(null);
        }
    }

    private void scheduleIfDynamic(HologramRegistry.ManagedHologram hologram) {
        HologramDefinition def = hologram.definition();
        if (!def.enabled() || def.flags().contains(HologramFlag.DISABLE_UPDATING)) return;
        hologram.advancePages(tickCounter);
        if (hologram.viewers.isEmpty()) return;
        if (hologram.nextContentTick == Long.MAX_VALUE || hologram.nextContentTick <= tickCounter) {
            boolean dynamic = def.updatePolicy() == HologramUpdatePolicy.DYNAMIC
                || hologram.hasAnyPlaceholders() && !def.flags().contains(HologramFlag.DISABLE_PLACEHOLDERS)
                || hologram.animated || hologram.objectAnimation;
            if (dynamic && !def.flags().contains(HologramFlag.STATIC_CONTENT)) {
                hologram.nextContentTick = tickCounter + (hologram.objectAnimation ? 2 : hologram.clock ? 20 : Math.max(1,
                    Math.max(config.dynamicUpdateMinIntervalTicks(), def.refreshIntervalTicks())));
            }
        }
        long next = Math.min(hologram.nextPageTick, hologram.nextContentTick);
        hologram.setNextUpdateTick(next);
        if (next != Long.MAX_VALUE) scheduledUpdates.add(new ScheduledContentUpdate(def.id(), next));
    }

    private void syncViewers() {
        MinecraftServer server = Platform.getCurrentServer();
        if (server == null || tickCounter % Math.max(1, config.viewerSyncIntervalTicks()) != 0) {
            return;
        }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            return;
        }
        int budget = Math.min(players.size(), Math.max(1, config.maxViewerSyncsPerTick()));
        for (int i = 0; i < budget; i++) {
            ServerPlayer player = players.get((viewerRoundRobinIndex + i) % players.size());
            syncViewer(player);
        }
        viewerRoundRobinIndex = (viewerRoundRobinIndex + budget) % players.size();
    }

    private void syncViewer(ServerPlayer player) {
        syncViewer(player, Set.of());
    }

    private void syncViewer(ServerPlayer player, Set<String> changed) {
        ViewerService.ViewerSession session = viewerService.getSession(player);
        int displayRadius = config.maxViewDistance();

        Set<String> candidates = registry.candidates(player.serverLevel().dimension().location(),
            player.getX(), player.getZ(), displayRadius);
        int limit = Math.max(1, config.maxHologramsPerPlayer());
        PriorityQueue<Candidate> nearest = new PriorityQueue<>(Candidate.ORDER.reversed());
        Set<String> shouldSee = new HashSet<>();
        candidates.addAll(session.forcedShown());
        for (String id : candidates) {
            var hologram = registry.byCanonicalId(id);
            if (hologram == null) continue;
            double distance = distanceSq(hologram, player);
            if (!shouldRenderTo(player, session, hologram, distance)) continue;
            if (session.forcedShown().contains(id)) {
                shouldSee.add(id);
                continue;
            }
            Candidate candidate = new Candidate(id, distance);
            if (nearest.size() < limit) {
                nearest.add(candidate);
            } else if (Candidate.ORDER.compare(candidate, nearest.peek()) < 0) {
                nearest.poll();
                nearest.add(candidate);
            }
        }
        for (Candidate candidate : nearest) shouldSee.add(candidate.id());

        for (String id : new ArrayList<>(session.visibleIds())) {
            if (!shouldSee.contains(id)) {
                HologramRegistry.ManagedHologram hologram = registry.get(id);
                if (hologram != null) {
                    renderService.hideHologram(player, hologram.entityId());
                    detach(hologram, player);
                    session.forget(id, hologram.entityId());
                    lifecycleListeners.forEach(listener -> listener.onHidden(hologram.definition(), player));
                }
            }
        }

        for (String id : shouldSee) {
            HologramRegistry.ManagedHologram hologram = registry.get(id);
            if (hologram == null) continue;
            if (session.visibleIds().contains(id)) {
                if (changed.contains(id) || hologram.restricted) {
                    renderService.updateHologram(player, hologram, tickCounter);
                }
                continue;
            }
            viewerService.addVisible(player, id, hologram.entityId());
            hologram.viewers.add(player.getUUID());
            if (hologram.viewers.size() == 1) scheduleIfDynamic(hologram);
            renderService.showHologram(player, hologram, tickCounter);
        }
    }

    private record Candidate(String id, double distance) {
        static final Comparator<Candidate> ORDER = Comparator.comparingDouble(Candidate::distance).thenComparing(Candidate::id);
    }

    private boolean shouldRenderTo(ServerPlayer player, ViewerService.ViewerSession session,
                                   HologramRegistry.ManagedHologram hologram, double distance) {
        HologramDefinition def = hologram.definition();

        if (hologram.npcUnavailable || !config.enabled() || !def.enabled()) {
            return false;
        }
        if (session.forcedHidden().contains(def.id())) {
            return false;
        }
        if (!player.serverLevel().dimension().equals(def.location().dimension())) {
            return false;
        }
        if ((def.hideInSpectator() || def.flags().contains(HologramFlag.IGNORE_SPECTATORS)) && player.isSpectator()) {
            return false;
        }
        if (hologram.restricted && renderService.effectivePage(hologram, player) < 0) return false;
        if (!session.forcedShown().contains(def.id())) {
            if (def.flags().contains(HologramFlag.MANUAL_VISIBILITY)
                || def.visibilityPolicy() == HologramVisibilityPolicy.MANUAL) return false;
            int radius = def.displayDistance() > 0 ? def.displayDistance() : def.viewDistance();
            if (def.visibilityPolicy() == HologramVisibilityPolicy.NEARBY_PLAYERS
                && distance > (double) radius * radius) return false;
        }
        return def.requiredPermission().isBlank() || player.hasPermissions(2)
            || com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI.hasPermission(player.getUUID(), def.requiredPermission());
    }

    private void processScheduledUpdates() {
        int budget = Math.max(1, config.maxContentUpdatesPerTick());
        int processed = 0;
        while (!scheduledUpdates.isEmpty() && processed < budget) {
            ScheduledContentUpdate scheduled = scheduledUpdates.first();
            if (scheduled.tick() > tickCounter) {
                break;
            }
            scheduledUpdates.pollFirst();
            HologramRegistry.ManagedHologram hologram = registry.byCanonicalId(scheduled.hologramId());
            if (hologram == null || hologram.nextUpdateTick() != scheduled.tick()) {
                continue;
            }
            long started = System.nanoTime();
            scheduleIfDynamic(hologram);
            processed++;
            if (!hologram.viewers.isEmpty()) {
                refreshViewers(hologram, true);
                metrics.addUpdateNanos(System.nanoTime() - started);
            }
        }
    }

    private void refreshViewers(HologramRegistry.ManagedHologram hologram, boolean scheduled) {
        MinecraftServer server = Platform.getCurrentServer();
        if (server == null || hologram.viewers.isEmpty()) return;
        HologramDefinition def = hologram.definition();
        int radius = def.updateDistance() > 0 ? def.updateDistance() : def.displayDistance();
        for (UUID uuid : List.copyOf(hologram.viewers)) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null || !viewerService.isVisible(player, def.id())) continue;
            double distance = distanceSq(hologram, player);
            if (scheduled && distance > (double) radius * radius) continue;
            if (!shouldRenderTo(player, viewerService.getSession(player), hologram, distance)) continue;
            renderService.updateHologram(player, hologram, tickCounter);
        }
    }

    private static void validateActions(List<HologramAction> actions) {
        for (var action : actions) {
            if (action == null || action.type() == null || action.trigger() == null || action.payload() == null)
                throw new IllegalArgumentException("Ação inválida");
        }
    }

    public synchronized HologramDefinition sanitize(HologramDefinition definition) {
        var loc = definition.location();
        if (!Double.isFinite(loc.x()) || !Double.isFinite(loc.y()) || !Double.isFinite(loc.z())
            || !Double.isFinite(definition.offsetX()) || !Double.isFinite(definition.offsetY())
            || !Double.isFinite(definition.offsetZ()) || !Float.isFinite(definition.scale()))
            throw new IllegalArgumentException("Coordenadas ou escala inválidas");
        var meta = definition.metadata();
        if (meta.containsKey("source.npc"))
            com.pedrodalben.bigbangessentials.npcs.api.NpcDefinition.normalizeId(meta.get("source.npc"));
        if (meta.containsKey("source.ranking") && !meta.get("source.ranking").matches("[a-z0-9_-]+|(?:score|jobs):[a-zA-Z0-9_.-]+"))
            throw new IllegalArgumentException("Ranking inválido");
        com.pedrodalben.bigbangessentials.holograms.render.DisplayStyle.of(definition, 0, true);
        List<HologramPage> sanitizedPages = new ArrayList<>();
        for (HologramPage page : definition.pages()) {
            if (page.lines().size() > config.maxLinesPerHologram()) {
                throw new IllegalArgumentException("Hologram exceeds max lines: " + definition.id());
            }
            for (HologramLine line : page.lines()) {
                if (!Double.isFinite(line.offsetX()) || !Double.isFinite(line.offsetY()) || !Double.isFinite(line.offsetZ())
                    || !Double.isFinite(line.height()) || !Float.isFinite(line.scale()) || line.extras().itemData().length() > 65536)
                    throw new IllegalArgumentException("Linha inválida");
                if (!line.isComponent() && line.text() != null && line.text().length() > config.maxCharactersPerLine()) {
                    throw new IllegalArgumentException("Hologram line exceeds max characters: " + definition.id());
                }
            }
            validateActions(page.actions());
            for (var line : page.lines()) validateActions(line.extras().actions());
            sanitizedPages.add(page);
        }

        return definition.toBuilder()
            .pages(sanitizedPages)
            .viewDistance(Math.min(definition.viewDistance(), config.maxViewDistance()))
            .refreshIntervalTicks(definition.refreshIntervalTicks() <= 0
                ? 0
                : Math.max(definition.refreshIntervalTicks(), config.dynamicUpdateMinIntervalTicks()))
            .shadow(definition.shadow())
            .seeThrough(definition.seeThrough())
            .billboard(definition.billboard() == null ? config.billboard() : definition.billboard())
            .build();
    }

    private void ensureInitialized() {
        if (!initialized) {
            initialize();
        }
    }

    private void ensureMainThread() {
        MinecraftServer server = Platform.getCurrentServer();
        if (server != null && !server.isSameThread()) {
            throw new IllegalStateException("Hologram mutations must run on the server thread");
        }
    }

    private List<ServerPlayer> onlinePlayers() {
        MinecraftServer server = Platform.getCurrentServer();
        return server == null || server.getPlayerList() == null
            ? List.of()
            : server.getPlayerList().getPlayers();
    }

    private static double distanceSq(HologramRegistry.ManagedHologram hologram, ServerPlayer player) {
        HologramDefinition def = hologram.definition();
        return player.distanceToSqr(
            def.location().x() + def.offsetX(),
            def.location().y() + def.offsetY(),
            def.location().z() + def.offsetZ()
        );
    }

    private record ScheduledContentUpdate(String hologramId, long tick) {
    }

    private static final class PlayerPlaceholderResolver implements HologramPlaceholderResolver {
        @Override
        public boolean supports(String placeholder) {
            return "player".equalsIgnoreCase(placeholder);
        }

        @Override
        public boolean isPlayerScoped() {
            return true;
        }

        @Override
        public String resolve(String placeholder, HologramDefinition definition, ServerPlayer viewer) {
            return viewer == null ? "{player}" : viewer.getName().getString();
        }
    }
}
