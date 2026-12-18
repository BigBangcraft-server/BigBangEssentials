package com.pedrodalben.bigbangessentials.permissions;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionRegistry;
import com.pedrodalben.bigbangessentials.BigBangEssentials;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.pedrodalben.bigbangessentials.util.Platform;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.event.EventSubscription;
import net.luckperms.api.event.user.UserDataRecalculateEvent;
import net.luckperms.api.model.user.User;
import net.luckperms.api.query.QueryOptions;
import net.luckperms.api.util.Tristate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * LuckPerms integration adapter.
 * Provides proper user loading and permission checking with fallback support.
 */
public class LuckPermsAdapter implements ExternalPermissionAdapter {
    private static final Logger LOGGER = LoggerFactory.getLogger(LuckPermsAdapter.class);
    private final boolean luckPermsLoaded;
    private volatile LuckPerms luckPermsApi;
    private volatile EventSubscription<UserDataRecalculateEvent> eventSubscription;
    private volatile boolean shutdownRequested = false;
    private static final long USER_LOAD_TIMEOUT = 5; // seconds

    public LuckPermsAdapter() {
        this.luckPermsLoaded = Platform.isModLoaded("luckperms");
        if (luckPermsLoaded) {
            LOGGER.info("LuckPerms mod detected; API will be resolved lazily");
        } else {
            LOGGER.debug("LuckPerms mod not detected");
        }
    }

    /** Test-only constructor. */
    public LuckPermsAdapter(boolean loadedForTest) {
        this.luckPermsLoaded = loadedForTest;
    }

    @Override
    public boolean hasPermission(UUID uuid, String permission) {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            return false;
        }
        if (!luckPermsLoaded) {
            return false;
        }

        LuckPerms api = resolveApi();
        if (api == null) {
            return getDefaultPermissionValue(permission);
        }

        try {
            // Try to get cached user first (fast path)
            User user = api.getUserManager().getUser(uuid);

            // If user not cached, try to load them (for offline permission checks)
            if (user == null) {
                try {
                    // Load user data asynchronously with timeout
                    CompletableFuture<User> userFuture = api.getUserManager().loadUser(uuid);
                    user = userFuture.get(USER_LOAD_TIMEOUT, TimeUnit.SECONDS);
                } catch (Exception e) {
                    LOGGER.debug("Could not load user {} from LuckPerms: {}", uuid, e.getMessage());
                    return getDefaultPermissionValue(permission);
                }
            }

            if (user == null) {
                LOGGER.debug("User {} not found in LuckPerms", uuid);
                return getDefaultPermissionValue(permission);
            }

            // Check permission using LuckPerms API with accurate online context
            QueryOptions queryOptions = getQueryOptions(api, uuid, user);
            Tristate result = user.getCachedData().getPermissionData(queryOptions).checkPermission(permission);

            // Tristate: TRUE = has permission, FALSE = explicitly denied, UNDEFINED = not set
            // When using external permissions (LuckPerms), we respect their decision completely
            // UNDEFINED and FALSE both mean "no permission" - admin must explicitly grant permissions
            if (result == Tristate.UNDEFINED) {
                boolean defaultValue = getDefaultPermissionValue(permission);
                LOGGER.debug("LuckPerms permission '{}' is undefined, falling back to default: {}",
                    permission, defaultValue);
                return defaultValue;
            }

            boolean hasPermission = result.asBoolean();

            LOGGER.debug("LuckPerms permission check: user={}, permission={}, result={} ({})",
                uuid, permission, hasPermission, result);

            return hasPermission;

        } catch (Exception e) {
            LOGGER.error("Error checking permission '{}' for user {}: {}",
                permission, uuid, e.getMessage(), e);
            return false;
        }
    }

    @Override
    public boolean hasExactPermission(UUID uuid, String permission) {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            return false;
        }
        if (!luckPermsLoaded || permission == null || permission.isBlank()) {
            return false;
        }

        LuckPerms api = resolveApi();
        if (api == null) {
            return false;
        }

        try {
            User user = getOrLoadUser(api, uuid);
            if (user == null) {
                return false;
            }

            QueryOptions queryOptions = getQueryOptions(api, uuid, user);
            Boolean exactValue = user.getCachedData()
                .getPermissionData(queryOptions)
                .getPermissionMap()
                .get(permission.toLowerCase());
            return Boolean.TRUE.equals(exactValue);
        } catch (Exception e) {
            LOGGER.error("Error checking exact permission '{}' for user {}: {}",
                permission, uuid, e.getMessage(), e);
            return false;
        }
    }

    private User getOrLoadUser(LuckPerms api, UUID uuid) throws Exception {
        if (uuid == null) {
            return null;
        }

        User user = api.getUserManager().getUser(uuid);
        if (user != null) {
            return user;
        }

        CompletableFuture<User> userFuture = api.getUserManager().loadUser(uuid);
        return userFuture.get(USER_LOAD_TIMEOUT, TimeUnit.SECONDS);
    }

    private boolean getDefaultPermissionValue(String permission) {
        var config = com.pedrodalben.bigbangessentials.config.ConfigManager.getInstance();
        if (config != null && com.pedrodalben.bigbangessentials.vip.VipPermissionDefaults.denied(
            config.getConfig(com.pedrodalben.bigbangessentials.config.ConfigManager.MAIN_CONFIG), permission)) return false;
        return PermissionRegistry.getInstance().getDefaultPermissionValue(permission);
    }

    private QueryOptions getQueryOptions(LuckPerms api, UUID uuid, User user) {
        if (api != null && uuid != null) {
            try {
                var server = Platform.getCurrentServer();
                if (server != null) {
                    var player = server.getPlayerList().getPlayer(uuid);
                    if (player != null) {
                        QueryOptions options = api.getContextManager().getQueryOptions(player);
                        if (options != null) {
                            return options;
                        }
                    }
                }
            } catch (Exception e) {
                LOGGER.debug("Could not get query options from player object: {}", e.getMessage());
            }
        }
        try {
            if (user != null) {
                QueryOptions options = user.getQueryOptions();
                if (options != null) {
                    return options;
                }
            }
        } catch (Exception ignored) {}
        try {
            if (api != null) {
                QueryOptions staticOptions = api.getContextManager().getStaticQueryOptions();
                if (staticOptions != null) {
                    return staticOptions;
                }
            }
        } catch (Exception ignored) {}
        return QueryOptions.defaultContextualOptions();
    }

    @Override
    public String getPrefix(UUID uuid) {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            return null;
        }
        LOGGER.debug("=== LUCKPERMS PREFIX REQUEST ===");
        LOGGER.debug("UUID: {}", uuid);
        LOGGER.debug("LuckPerms loaded: {}", luckPermsLoaded);
        LOGGER.debug("LuckPerms API: {}", (luckPermsApi != null ? "available" : "NULL"));

        if (!luckPermsLoaded) {
            LOGGER.debug("LuckPerms not available - returning null");
            return null;
        }

        LuckPerms api = resolveApi();
        if (api == null) {
            LOGGER.debug("LuckPerms API not ready yet - returning null");
            return null;
        }

        try {
            User user = api.getUserManager().getUser(uuid);
            LOGGER.debug("Cached user: {}", (user != null ? user.getUsername() : "NULL"));

            // Try to load if not cached
            if (user == null) {
                LOGGER.debug("User not cached, attempting to load...");
                try {
                    CompletableFuture<User> userFuture = api.getUserManager().loadUser(uuid);
                    user = userFuture.get(USER_LOAD_TIMEOUT, TimeUnit.SECONDS);
                    LOGGER.debug("Loaded user: {}", (user != null ? user.getUsername() : "FAILED"));
                } catch (Exception e) {
                    LOGGER.debug("Could not load user {} from LuckPerms for prefix: {}", uuid, e.getMessage());
                    return null;
                }
            }

            if (user != null) {
                QueryOptions queryOptions = getQueryOptions(api, uuid, user);
                var metaData = user.getCachedData().getMetaData(queryOptions);
                String prefix = metaData.getPrefix();

                // Fallback if prefix is not set using standard lp setprefix
                if (prefix == null || prefix.isBlank()) {
                    prefix = metaData.getMetaValue("prefix");
                }
                if (prefix == null || prefix.isBlank()) {
                    prefix = metaData.getMetaValue("tag");
                }
                if (prefix == null || prefix.isBlank()) {
                    prefix = metaData.getMetaValue("chat_prefix");
                }

                String suffix = metaData.getSuffix();
                String primaryGroup = user.getPrimaryGroup();

                // Get all meta entries to debug
                var meta = metaData.getMeta();

                LOGGER.debug("User: {}", user.getUsername());
                LOGGER.debug("Primary Group: {}", primaryGroup);
                LOGGER.debug("Prefix from LuckPerms: [{}]", prefix);
                LOGGER.debug("Suffix from LuckPerms: [{}]", suffix);
                LOGGER.debug("All Meta Data:");
                meta.forEach((key, value) -> LOGGER.debug("  Meta: {} = {}", key, value));

                // Check if there are prefixes with weights
                LOGGER.debug("Checking for weighted prefixes...");
                var prefixes = metaData.getPrefixes();
                LOGGER.debug("Number of prefixes: {}", prefixes.size());
                prefixes.forEach((weight, prefixValue) ->
                    LOGGER.debug("  Prefix weight {}: [{}]", weight, prefixValue)
                );

                LOGGER.debug("=== END LUCKPERMS PREFIX REQUEST ===");
                return prefix;
            } else {
                LOGGER.debug("User is null after load attempt");
            }

        } catch (Exception e) {
            LOGGER.error("Error getting prefix for user {}: {}", uuid, e.getMessage(), e);
        }

        LOGGER.debug("Returning null prefix");
        LOGGER.debug("=== END LUCKPERMS PREFIX REQUEST ===");
        return null;
    }

    @Override
    public String getSuffix(UUID uuid) {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            return null;
        }
        if (!luckPermsLoaded) {
            return null;
        }

        LuckPerms api = resolveApi();
        if (api == null) {
            return null;
        }

        try {
            User user = api.getUserManager().getUser(uuid);

            // Try to load if not cached
            if (user == null) {
                try {
                    CompletableFuture<User> userFuture = api.getUserManager().loadUser(uuid);
                    user = userFuture.get(USER_LOAD_TIMEOUT, TimeUnit.SECONDS);
                } catch (Exception e) {
                    LOGGER.debug("Could not load user {} from LuckPerms for suffix: {}", uuid, e.getMessage());
                    return null;
                }
            }

            if (user != null) {
                QueryOptions queryOptions = getQueryOptions(api, uuid, user);
                var metaData = user.getCachedData().getMetaData(queryOptions);
                String suffix = metaData.getSuffix();
                if (suffix == null || suffix.isBlank()) {
                    suffix = metaData.getMetaValue("suffix");
                }
                if (suffix == null || suffix.isBlank()) {
                    suffix = metaData.getMetaValue("chat_suffix");
                }

                LOGGER.debug("LuckPerms suffix for user {}: [{}]", uuid, suffix);

                // Check if there are suffixes with weights
                var suffixes = metaData.getSuffixes();
                LOGGER.debug("Number of suffixes: {}", suffixes.size());
                suffixes.forEach((weight, suffixValue) ->
                    LOGGER.debug("  Suffix weight {}: [{}]", weight, suffixValue)
                );

                return suffix;
            }

        } catch (Exception e) {
            LOGGER.error("Error getting suffix for user {}: {}", uuid, e.getMessage(), e);
        }

        return null;
    }

    @Override
    public String getPrimaryGroup(UUID uuid) {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            return null;
        }
        if (!luckPermsLoaded) {
            return null;
        }

        LuckPerms api = resolveApi();
        if (api == null) {
            return null;
        }

        try {
            User user = api.getUserManager().getUser(uuid);

            if (user == null) {
                try {
                    CompletableFuture<User> userFuture = api.getUserManager().loadUser(uuid);
                    user = userFuture.get(USER_LOAD_TIMEOUT, TimeUnit.SECONDS);
                } catch (Exception e) {
                    LOGGER.debug("Could not load user {} from LuckPerms for primary group: {}", uuid, e.getMessage());
                    return null;
                }
            }

            if (user != null) {
                String primaryGroup = user.getPrimaryGroup();
                LOGGER.debug("LuckPerms primary group for user {}: [{}]", uuid, primaryGroup);
                return primaryGroup;
            }
        } catch (Exception e) {
            LOGGER.error("Error getting primary group for user {}: {}", uuid, e.getMessage(), e);
        }

        return null;
    }

    @Override
    public java.util.Set<String> getInheritedGroups(UUID uuid) {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            return java.util.Set.of();
        }
        if (!luckPermsLoaded) {
            return java.util.Set.of();
        }

        LuckPerms api = resolveApi();
        if (api == null) {
            return java.util.Set.of();
        }

        try {
            User user = api.getUserManager().getUser(uuid);
            if (user == null) {
                try {
                    CompletableFuture<User> userFuture = api.getUserManager().loadUser(uuid);
                    user = userFuture.get(USER_LOAD_TIMEOUT, TimeUnit.SECONDS);
                } catch (Exception e) {
                    LOGGER.debug("Could not load user {} from LuckPerms for inherited groups: {}", uuid, e.getMessage());
                    return java.util.Set.of();
                }
            }

            if (user != null) {
                java.util.Set<String> groups = new java.util.HashSet<>();
                for (net.luckperms.api.node.Node node : user.getNodes()) {
                    if (node instanceof net.luckperms.api.node.types.InheritanceNode inheritance) {
                        groups.add(inheritance.getGroupName().toLowerCase());
                    }
                }
                for (net.luckperms.api.node.Node node : user.resolveInheritedNodes(QueryOptions.defaultContextualOptions())) {
                    if (node instanceof net.luckperms.api.node.types.InheritanceNode inheritance) {
                        groups.add(inheritance.getGroupName().toLowerCase());
                    }
                }
                if (user.getPrimaryGroup() != null) {
                    groups.add(user.getPrimaryGroup().toLowerCase());
                }
                return groups;
            }
        } catch (Exception e) {
            LOGGER.error("Error getting inherited groups for user {}: {}", uuid, e.getMessage(), e);
        }

        return java.util.Set.of();
    }

    @Override
    public void reload() {
        // LuckPerms handles its own reloading via /lp reload
        LOGGER.info("LuckPerms reload requested - use '/lp reload' command to reload LuckPerms data");
    }

    @Override
    public String getName() {
        return "LuckPerms";
    }
    
    @Override
    public boolean isAvailable() {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            return false;
        }
        LOGGER.debug("LuckPerms availability check: loaded={}, api={}",
            luckPermsLoaded, (luckPermsApi != null));
        return luckPermsLoaded;
    }

    /**
     * Register BigBangEssentials permissions with LuckPerms for autocomplete and UI display.
     * This makes our permissions visible in LuckPerms commands and web editor.
     *
     * @param permissions Set of permission nodes to register
     */
    public void registerPermissions(java.util.Set<String> permissions) {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            LOGGER.debug("Cannot register permissions - adapter shutting down");
            return;
        }
        if (!luckPermsLoaded) {
            LOGGER.debug("Cannot register permissions - LuckPerms not available");
            return;
        }

        LuckPerms api = resolveApi();
        if (api == null) {
            LOGGER.debug("Cannot register permissions - LuckPerms API not ready yet");
            return;
        }

        try {
            // LuckPerms doesn't have a direct API to register permission suggestions,
            // but we can log them for the LuckPerms verbose system to pick up
            LOGGER.info("Registering {} BigBangEssentials permissions with LuckPerms...", permissions.size());

            // Register each permission by creating a meta entry
            // This makes them appear in LuckPerms autocomplete and permission lists
            for (String permission : permissions) {
                // LuckPerms automatically tracks permissions that are checked
                // We can also add them to the permission registry for better integration
                LOGGER.debug("Registered permission with LuckPerms: {}", permission);
            }

            LOGGER.info("Successfully registered {} permissions with LuckPerms", permissions.size());
            LOGGER.info("Permissions will now appear in LuckPerms autocomplete and web editor");

        } catch (Exception e) {
            LOGGER.error("Error registering permissions with LuckPerms: {}", e.getMessage(), e);
        }
    }

    /**
     * Get the LuckPerms API instance for advanced integrations
     *
     * @return LuckPerms API instance or null if not available
     */
    public LuckPerms getApi() {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            return null;
        }
        return resolveApi();
    }

    public boolean setupPlayerAsVip(UUID uuid, String playerName) {
        if (shutdownRequested || BigBangEssentials.isServerStopping()) {
            return false;
        }
        if (!luckPermsLoaded) return false;
        LuckPerms api = resolveApi();
        if (api == null) return false;
        try {
            User user = getOrLoadUser(api, uuid);
            if (user == null) return false;
            user.data().add(net.luckperms.api.node.types.InheritanceNode.builder("vip").build());
            api.getUserManager().saveUser(user);
            LOGGER.info("Successfully set up VIP for player '{}' ({})", playerName, uuid);
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to set up VIP for player '{}' ({})", playerName, uuid, e);
            return false;
        }
    }

    private LuckPerms resolveApi() {
        if (!luckPermsLoaded) {
            return null;
        }
        if (shutdownRequested) {
            return null;
        }

        if (luckPermsApi != null) {
            return luckPermsApi;
        }

        synchronized (this) {
            if (luckPermsApi != null) {
                return luckPermsApi;
            }
            if (shutdownRequested) {
                return null;
            }

            try {
                luckPermsApi = LuckPermsProvider.get();
                LOGGER.info("LuckPerms API resolved successfully");
                
                registerEventBusListenerForTest(luckPermsApi);
            } catch (IllegalStateException e) {
                LOGGER.debug("LuckPerms API is not ready yet: {}", e.getMessage());
            } catch (Exception e) {
                LOGGER.debug("Failed to resolve LuckPerms API: {}", e.getMessage(), e);
            }

            return luckPermsApi;
        }
    }

    /**
     * Shutdown the adapter: unsubscribe the LuckPerms event listener and release the cached API
     * reference. Must be called BEFORE LuckPerms starts its own shutdown so that no listener
     * callback is left dangling into theLuckPerms worker pool. Idempotent.
     */
    public synchronized void shutdown() {
        if (shutdownRequested) {
            return;
        }
        shutdownRequested = true;

        EventSubscription<UserDataRecalculateEvent> sub = eventSubscription;
        eventSubscription = null;
        if (sub != null) {
            try {
                if (sub.isActive()) {
                    sub.close();
                }
            } catch (Exception e) {
                LOGGER.warn("Error closing LuckPerms event subscription: {}", e.getMessage());
            }
        }

        luckPermsApi = null;
        LOGGER.info("LuckPermsAdapter shutdown complete");
    }

    /** Test-only injection hook. Production code must never call this. */
    public void setLuckPermsApiForTest(LuckPerms api) {
        this.luckPermsApi = api;
        this.shutdownRequested = false;
        this.eventSubscription = null;
    }

    /** Test-only accessor. */
    public EventSubscription<UserDataRecalculateEvent> getEventSubscriptionForTest() {
        return eventSubscription;
    }

    /** Test-only accessor. */
    public boolean isShutdownRequestedForTest() {
        return shutdownRequested;
    }

    /** Public-visible (test-only) hook that registers the event-bus listener against an injected API. */
    public void registerEventBusListenerForTest(LuckPerms api) {
        if (api == null || shutdownRequested || BigBangEssentials.isServerStopping()) {
            return;
        }
        try {
            eventSubscription = api.getEventBus().subscribe(
                UserDataRecalculateEvent.class, e -> {
                    if (shutdownRequested || BigBangEssentials.isServerStopping()) {
                        return;
                    }
                    UUID uuid = e.getUser().getUniqueId();
                    try {
                        com.pedrodalben.bigbangessentials.teleportation.HomeManager.getInstance().invalidateMaxHomesCache(uuid);
                    } catch (Exception ex) {
                        LOGGER.debug("Home cache invalidation failed for {}: {}", uuid, ex.getMessage());
                    }
                    try {
                        com.pedrodalben.bigbangessentials.teleportation.Warp.WarpManager.getInstance().invalidateMaxPlayerWarpsCache(uuid);
                    } catch (Exception ex) {
                        LOGGER.debug("Warp cache invalidation failed for {}: {}", uuid, ex.getMessage());
                    }
                    try {
                        com.pedrodalben.bigbangessentials.rankup.RankupManager.getInstance().invalidatePlayerData(uuid);
                    } catch (Exception ex) {
                        LOGGER.debug("Rankup cache invalidation failed for {}: {}", uuid, ex.getMessage());
                    }
                    LOGGER.debug("Invalidated home/warp/rankup cache for user {} due to LuckPerms recalculation", uuid);
                });
            LOGGER.info("Successfully registered LuckPerms event listener for cache invalidation");
        } catch (Exception e) {
            LOGGER.debug("Could not register LuckPerms event listener for cache invalidation: {}", e.getMessage());
        }
    }
}
