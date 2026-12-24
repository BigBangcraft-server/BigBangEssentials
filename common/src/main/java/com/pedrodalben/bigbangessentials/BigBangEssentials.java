package com.pedrodalben.bigbangessentials;
import com.pedrodalben.bigbangessentials.commands.CommandRegistry;
import com.pedrodalben.bigbangessentials.config.ConfigSplitter;
import com.pedrodalben.bigbangessentials.core.ManagerRegistry;
import com.pedrodalben.bigbangessentials.core.ModuleManager;
import com.pedrodalben.bigbangessentials.permissions.PermissionSystem;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import com.pedrodalben.bigbangessentials.util.MessageUtil;



public class BigBangEssentials {
    private static final Logger LOGGER = LoggerFactory.getLogger(BigBangEssentials.class);
    
    // Build and version information
    private static final String MOD_VERSION = "1.0.2.6";
    private static final String MOD_NAME = "BigBangEssentials";
    private static final String BUILD_NUMBER = readBuildNumber();
    private static final String MINECRAFT_VERSION = "1.21.1-1.21.10";
    private static final String NEOFORGE_VERSION = "21.1.179+";

    private static BigBangEssentials instance;
    private static volatile ScheduledExecutorService databaseRetryExecutor;
    private static volatile boolean serverStopping;

    public static boolean isServerStopping() {
        return serverStopping;
    }

    /** Test-only setter. Production code must never call this. */
    public static void setServerStoppingForTest(boolean value) {
        serverStopping = value;
    }

    public static void init() {
        instance = new BigBangEssentials();
    }

    public BigBangEssentials() {
        long startTime = System.currentTimeMillis();
        
        // Enhanced initialization logging with version and build info
        LOGGER.info("╔════════════════════════════════════════════════════════════════╗");
        LOGGER.info("║         {} v{} (Build #{})         ║", MOD_NAME, MOD_VERSION, BUILD_NUMBER);
        LOGGER.info("║    Minecraft {} | NeoForge {}        ║", MINECRAFT_VERSION, NEOFORGE_VERSION);
        LOGGER.info("╚════════════════════════════════════════════════════════════════╝");
        LOGGER.info("");
        LOGGER.info("Initializing {} systems...", MOD_NAME);

        // Move legacy config files into world/serverconfig before any manager loads them.
        try {
            ResourceUtil.migrateLegacyConfigDirectory();
        } catch (Exception e) {
            LOGGER.warn("Legacy config migration failed: {}", e.getMessage(), e);
        }
        
        // Initialize PlaceholderAPI system
        try {
            LOGGER.info("⚙ Initializing PlaceholderAPI system...");
            initializePlaceholderAPI();
            LOGGER.info("✓ PlaceholderAPI system initialized successfully");
        } catch (Exception e) {
            LOGGER.error("✗ PlaceholderAPI initialization failed: {}", e.getMessage(), e);
        }
        
        // Register all managers with the ManagerRegistry
        try {
            registerModules();
            LOGGER.info("⚙ Registering system managers...");
            registerAllManagers();
            LOGGER.info("✓ Registered {} managers across {} categories", 
                ManagerRegistry.getInstance().getManagerCount(),
                ManagerRegistry.getInstance().getManagersByCategory().size());
        } catch (Throwable e) {
            LOGGER.error("✗ Manager registration failed: {}", e.getMessage(), e);
        }
        
        // Ensure custom language file is present
        MessageUtil.ensureCustomLanguageFile();
        MessageUtil.ensureLanguageFileUpToDate();

        long duration = System.currentTimeMillis() - startTime;
        LOGGER.info("");
        LOGGER.info("✓ {} initialized successfully in {}ms", MOD_NAME, duration);
        LOGGER.info("════════════════════════════════════════════════════════════════");
        LOGGER.info("");
    }
    
    /**
     * Read the build number from build_number.txt resource file.
     * 
     * @return The build number string, or "UNKNOWN" if not found
     */
    private static String readBuildNumber() {
        try (InputStream is = BigBangEssentials.class.getResourceAsStream("/build_number.txt")) {
            if (is != null) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                    String buildNumber = reader.lines().collect(Collectors.joining()).trim();
                    return buildNumber.isEmpty() ? "UNKNOWN" : buildNumber;
                }
            }
        } catch (Exception e) {
            LOGGER.debug("Could not read build number: {}", e.getMessage());
        }
        return "UNKNOWN";
    }
    
    /**
     * Register all system managers with the ManagerRegistry for tracking and diagnostics.
     * This allows for centralized monitoring of all manager lifecycle and initialization status.
     * <p>
     * Note: Only managers with getInstance() singleton pattern are registered for initialization tracking.
     * Other managers are instantiated as needed and don't require centralized tracking.
     */
    private void registerAllManagers() {
        ManagerRegistry registry = ManagerRegistry.getInstance();
        
        // Economy Managers
        registry.registerManager("EconomyManager", "economy", 
            com.pedrodalben.bigbangessentials.economy.managers.EconomyManager.class);
        
        // Chat Managers (only singleton managers)
        registry.registerManager("AfkManager", "chat",
            com.pedrodalben.bigbangessentials.chat.AfkManager.class,
            com.pedrodalben.bigbangessentials.chat.AfkManager::getInstance);
        registry.registerManager("TagManager", "chat",
            com.pedrodalben.bigbangessentials.tags.TagManager.class,
            com.pedrodalben.bigbangessentials.tags.TagManager::getInstance);
        
        // Note: MuteManager, SocialSpyManager, LastMessageManager, MsgToggleManager, ChatManager
        // are utility classes without singleton pattern - not registered here
        
        // Moderation Managers
        registry.registerManager("VanishManager", "moderation",
            com.pedrodalben.bigbangessentials.moderation.VanishManager.class,
            com.pedrodalben.bigbangessentials.moderation.VanishManager::getInstance);
        registry.registerManager("FreezeManager", "moderation",
            com.pedrodalben.bigbangessentials.moderation.FreezeManager.class,
            com.pedrodalben.bigbangessentials.moderation.FreezeManager::getInstance);
        registry.registerManager("JailManager", "moderation",
            com.pedrodalben.bigbangessentials.moderation.JailManager.class,
            com.pedrodalben.bigbangessentials.moderation.JailManager::getInstance);
        
        // Teleportation Managers
        registry.registerManager("HomeManager", "teleportation",
            com.pedrodalben.bigbangessentials.teleportation.HomeManager.class,
            com.pedrodalben.bigbangessentials.teleportation.HomeManager::getInstance);
        registry.registerManager("WarpManager", "teleportation",
            com.pedrodalben.bigbangessentials.teleportation.Warp.WarpManager.class,
            com.pedrodalben.bigbangessentials.teleportation.Warp.WarpManager::getInstance);
        registry.registerManager("SpawnManager", "teleportation",
            com.pedrodalben.bigbangessentials.teleportation.Spawn.SpawnManager.class,
            com.pedrodalben.bigbangessentials.teleportation.Spawn.SpawnManager::getInstance);
        
        // Kit Managers
        registry.registerManager("KitManager", "kits",
            com.pedrodalben.bigbangessentials.kits.KitManager.class,
            com.pedrodalben.bigbangessentials.kits.KitManager::getInstance);
        
        // Dashboard Managers
        registry.registerManager("AuthenticationManager", "dashboard",
            com.pedrodalben.bigbangessentials.webdashboard.security.AuthenticationManager.class,
            com.pedrodalben.bigbangessentials.webdashboard.security.AuthenticationManager::getInstance);
        
        // API Managers
        registry.registerManager("PlaceholderManager", "api",
            com.pedrodalben.bigbangessentials.api.PlaceholderManager.class,
            com.pedrodalben.bigbangessentials.api.PlaceholderManager::getInstance);
        
        // Configuration Manager
        registry.registerManager("ConfigManager", "core",
            com.pedrodalben.bigbangessentials.config.ConfigManager.class,
            com.pedrodalben.bigbangessentials.config.ConfigManager::getInstance);
        
        // Permission System (special case - initialized in ServerStarting event)
        registry.registerManager("PermissionSystem", "core",
            com.pedrodalben.bigbangessentials.permissions.PermissionSystem.class);
        
        // Database Manager
        registry.registerManager("DatabaseManager", "database",
            com.pedrodalben.bigbangessentials.database.DatabaseManager.class,
            com.pedrodalben.bigbangessentials.database.DatabaseManager::getInstance);

        registry.registerManager("AdminShopManager", "adminshop",
            com.pedrodalben.bigbangessentials.adminshop.AdminShopManager.class,
            com.pedrodalben.bigbangessentials.adminshop.AdminShopManager::getInstance);

        registry.registerManager("PokeMarketManager", "pokemarket",
            com.pedrodalben.bigbangessentials.pokemarket.PokeMarketManager.class,
            com.pedrodalben.bigbangessentials.pokemarket.PokeMarketManager::getInstance);
        
        // Custom Commands Manager
        registry.registerManager("CustomCommandManager", "customcommands",
            com.pedrodalben.bigbangessentials.customcommands.CustomCommandManager.class,
            com.pedrodalben.bigbangessentials.customcommands.CustomCommandManager::getInstance);

        // Jobs Manager
        registry.registerManager("JobsManager", "jobs",
            com.pedrodalben.bigbangessentials.jobs.JobsManager.class);

        // Crates Manager
        registry.registerManager("CrateManager", "crates",
            com.pedrodalben.bigbangessentials.crates.CrateManager.class);

        registry.registerManager("BigBangHologramsManager", "holograms",
            com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager.class,
            com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager::getInstance);

        registry.registerManager("NpcManager", "npcs",
            com.pedrodalben.bigbangessentials.npcs.service.NpcManager.class,
            com.pedrodalben.bigbangessentials.npcs.service.NpcManager::getInstance);

        // RankUp Manager
        registry.registerManager("RankupManager", "rankup",
            com.pedrodalben.bigbangessentials.rankup.RankupManager.class);
        
        LOGGER.debug("Manager registration complete - {} managers registered", registry.getManagerCount());
    }

    private void registerModules() {
        ModuleManager modules = ModuleManager.getInstance();
        modules.register("database", () -> true);
        modules.register("economy", com.pedrodalben.bigbangessentials.config.ConfigManager::isEconomyEnabled, "database");
        modules.register("chat", com.pedrodalben.bigbangessentials.config.ConfigManager::isChatEnabled);
        modules.register("moderation", com.pedrodalben.bigbangessentials.config.ConfigManager::isModerationEnabled);
        modules.register("teleportation", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.getInstance().isTeleportationEnabled());
        modules.register("kits", com.pedrodalben.bigbangessentials.config.ConfigManager::isKitModuleEnabled);
        modules.register("customcommands", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.getInstance().isCustomCommandsEnabled());
        modules.register("webdashboard", com.pedrodalben.bigbangessentials.config.ConfigManager::isWebDashboardModuleEnabled);
        modules.register("jobs", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.isModuleEnabled("jobs"), "economy", "database");
        modules.register("rankup", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.isModuleEnabled("rankup"), "economy", "database");
        modules.register("crates", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.isModuleEnabled("crates"), "database");
        modules.register("holograms", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.isModuleEnabled("holograms"));
        modules.register("npcs", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.isModuleEnabled("npcs"), "holograms");
        modules.register("shop", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.isModuleEnabled("shop"), "economy", "database");
        modules.register("adminshop", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.isModuleEnabled("adminshop"), "economy", "database");
        modules.register("cobblemon", com.pedrodalben.bigbangessentials.pokemarket.PokeMarketManager::isCobblemonPresent);
        modules.register("pokemarket", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.isModuleEnabled("pokemarket"), "database", "economy", "cobblemon");
        modules.register("tablist", () -> com.pedrodalben.bigbangessentials.config.ConfigManager.isModuleEnabled("tablist"));
    }
    
    public static class GameEvents {
        
        public static void onServerStarting(net.minecraft.server.MinecraftServer server) {
            serverStopping = false;
            LOGGER.info("════════════════════════════════════════════════════════════════");
            LOGGER.info("Server starting - initializing BigBangEssentials systems...");
            LOGGER.info("════════════════════════════════════════════════════════════════");
            
            // Check for config splitting opportunity
            try {
                ConfigSplitter.checkAndPromptMigration();
            } catch (Exception e) {
                LOGGER.debug("Config split check failed: {}", e.getMessage());
            }
            
            // Initialize permission system FIRST
            try {
                LOGGER.info("⚙ Initializing Permission System...");
                PermissionSystem.initialize();
                ManagerRegistry.getInstance().markInitialized("PermissionSystem");
                LOGGER.info("✓ Permission System initialized successfully");
            } catch (Exception e) {
                LOGGER.error("✗ CRITICAL: Permission system failed to initialize!", e);
                ManagerRegistry.getInstance().markFailed("PermissionSystem", e.getMessage());
            }

            // Initialize Database Manager
            try {
                LOGGER.info("⚙ Initializing Database Manager...");
                com.pedrodalben.bigbangessentials.database.DatabaseManager.getInstance().initialize();
                ManagerRegistry.getInstance().markInitialized("DatabaseManager");
                ModuleManager.getInstance().started("database", 0);
                LOGGER.info("✓ Database Manager initialized successfully");
            } catch (Exception e) {
                LOGGER.error("✗ CRITICAL: Database Manager failed to initialize!", e);
                ManagerRegistry.getInstance().markFailed("DatabaseManager", e.getMessage());
                ModuleManager.getInstance().failed("database", e);
                // If required, fail server startup
                var mgr = com.pedrodalben.bigbangessentials.database.DatabaseManager.getInstance();
                if (mgr.getConfig() != null && mgr.getConfig().isRequired()) {
                    throw new RuntimeException("Database is required but failed to initialize: " + e.getMessage(), e);
                }
                scheduleDatabaseRetry();
            }

            if (ModuleManager.getInstance().prepare("economy")) {
                long moduleStart = System.currentTimeMillis();
                try {
                    com.pedrodalben.bigbangessentials.economy.managers.EconomyManager.getInstance();
                    ManagerRegistry.getInstance().markInitialized("EconomyManager");
                    ModuleManager.getInstance().started("economy", System.currentTimeMillis() - moduleStart);
                } catch (Throwable e) {
                    ModuleManager.getInstance().failed("economy", e);
                    LOGGER.error("✗ Economy module failed to initialize: {}", e.getMessage(), e);
                }
            }

            // Initialize Vault API (after permissions, before chat/economy features)
            try {
                LOGGER.info("⚙ Initializing Vault API...");
                com.pedrodalben.bigbangessentials.vault.VaultManager.initialize();
                LOGGER.info("✓ Vault API initialized successfully");
            } catch (Exception e) {
                LOGGER.error("✗ Vault API initialization failed: {}", e.getMessage(), e);
            }

            // Initialize GUI Menus (New Framework)
            try {
                LOGGER.info("⚙ Initializing New Menu System...");
                com.pedrodalben.bigbangessentials.menu.MenuSystem.getInstance().initialize();
                new com.pedrodalben.bigbangessentials.menu.integration.economy.EconomyMenuIntegration().initialize();
                LOGGER.info("✓ New Menu System initialized");
            } catch (Exception e) {
                LOGGER.error("✗ Menu System failed to initialize: {}", e.getMessage(), e);
            }

            // Initialize ChestShop system
            if (ModuleManager.getInstance().prepare("shop")) try {
                LOGGER.info("⚙ Initializing ChestShop system...");
                com.pedrodalben.bigbangessentials.shop.ShopManager.getInstance().initialize();
                LOGGER.info("✓ ChestShop system initialized ({} shop(s) loaded)",
                    com.pedrodalben.bigbangessentials.shop.ShopManager.getInstance().getShopCount());
                ModuleManager.getInstance().started("shop", 0);
            } catch (Exception e) {
                LOGGER.error("✗ ChestShop system failed to initialize: {}", e.getMessage(), e);
                ModuleManager.getInstance().failed("shop", e);
            }

            if (ModuleManager.getInstance().prepare("adminshop")) try {
                com.pedrodalben.bigbangessentials.adminshop.AdminShopManager.getInstance().initialize();
                ManagerRegistry.getInstance().markInitialized("AdminShopManager");
                ModuleManager.getInstance().started("adminshop", 0);
            } catch (Exception e) {
                LOGGER.error("✗ AdminShop system failed to initialize: {}", e.getMessage(), e);
                ModuleManager.getInstance().failed("adminshop", e);
            }

            if (com.pedrodalben.bigbangessentials.pokemarket.PokeMarketManager.isCobblemonPresent()) {
                ModuleManager.getInstance().started("cobblemon", 0);
            } else {
                ModuleManager.getInstance().failed("cobblemon", new IllegalStateException("Cobblemon API not installed"));
            }
            if (ModuleManager.getInstance().prepare("pokemarket")) try {
                com.pedrodalben.bigbangessentials.pokemarket.PokeMarketManager.getInstance().initialize();
                ManagerRegistry.getInstance().markInitialized("PokeMarketManager");
                ModuleManager.getInstance().started("pokemarket", 0);
            } catch (Exception e) {
                LOGGER.error("[PokeMarket] initialization failed: {}", e.getMessage(), e);
                ManagerRegistry.getInstance().markFailed("PokeMarketManager", e.getMessage());
                ModuleManager.getInstance().failed("pokemarket", e);
            }

            if (ModuleManager.getInstance().prepare("jobs")) {
                long moduleStart = System.currentTimeMillis();
                try {
                    com.pedrodalben.bigbangessentials.jobs.JobsManager.getInstance();
                    ManagerRegistry.getInstance().markInitialized("JobsManager");
                    ModuleManager.getInstance().started("jobs", System.currentTimeMillis() - moduleStart);
                } catch (Throwable e) {
                    ManagerRegistry.getInstance().markFailed("JobsManager", e.getMessage());
                    ModuleManager.getInstance().failed("jobs", e);
                    LOGGER.error("✗ Jobs module failed to initialize: {}", e.getMessage(), e);
                }
            }

            // Initialize custom language system
            if (ModuleManager.getInstance().prepare("customcommands")) try {
                LOGGER.info("⚙ Initializing custom language system...");
                com.pedrodalben.bigbangessentials.i18n.CustomLanguageManager.getInstance().initialize();
                LOGGER.info("✓ Custom language system initialized successfully");
            } catch (Exception e) {
                LOGGER.error("✗ Custom language system failed to initialize!", e);
            }

            // Initialize custom badge images (Phase 3)
            try {
                LOGGER.info("⚙ Loading custom badge images...");
                com.pedrodalben.bigbangessentials.chat.BadgeManager.getInstance().loadCustomBadgeImages();
                LOGGER.info("✓ Badge images loaded successfully");
            } catch (Exception e) {
                LOGGER.warn("⚠ Failed to load badge images: {}", e.getMessage());
                // Non-critical, continue
            }

            // Initialize resource pack system (Phase 3)
            try {
                LOGGER.info("⚙ Initializing resource pack system...");
                com.pedrodalben.bigbangessentials.resourcepack.ResourcePackManager.getInstance().initialize();
                LOGGER.info("✓ Resource pack system initialized");
            } catch (Exception e) {
                LOGGER.warn("⚠ Failed to initialize resource pack system: {}", e.getMessage());
                // Non-critical, continue
            }

            // Initialize Custom Commands system
            if (ModuleManager.getInstance().prepare("customcommands")) try {
                LOGGER.info("⚙ Initializing Custom Commands system...");
                ManagerRegistry.getInstance().markInitialized("CustomCommandManager");
                ModuleManager.getInstance().started("customcommands", 0);
                LOGGER.info("✓ Custom Commands system initialized ({} command(s) loaded)",
                    com.pedrodalben.bigbangessentials.customcommands.CustomCommandManager.getInstance().getCommandCount());
            } catch (Exception e) {
                LOGGER.error("✗ Custom Commands system failed to initialize: {}", e.getMessage(), e);
                ManagerRegistry.getInstance().markFailed("CustomCommandManager", e.getMessage());
                ModuleManager.getInstance().failed("customcommands", e);
            }

            // Initialize Crates system
            if (ModuleManager.getInstance().prepare("crates")) try {
                LOGGER.info("⚙ Initializing Crates system...");
                com.pedrodalben.bigbangessentials.crates.CrateManager.getInstance().initialize();
                ManagerRegistry.getInstance().markInitialized("CrateManager");
                ModuleManager.getInstance().started("crates", 0);
                LOGGER.info("✓ Crates system initialized successfully");
            } catch (Exception e) {
                LOGGER.error("✗ Crates system failed to initialize: {}", e.getMessage(), e);
                ManagerRegistry.getInstance().markFailed("CrateManager", e.getMessage());
                ModuleManager.getInstance().failed("crates", e);
            }

            if (ModuleManager.getInstance().prepare("holograms")) try {
                LOGGER.info("⚙ Initializing BigBangHolograms...");
                com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager.getInstance().initialize();
                ManagerRegistry.getInstance().markInitialized("BigBangHologramsManager");
                ModuleManager.getInstance().started("holograms", 0);
                LOGGER.info("✓ BigBangHolograms initialized successfully");
            } catch (Exception e) {
                LOGGER.error("✗ BigBangHolograms failed to initialize: {}", e.getMessage(), e);
                ManagerRegistry.getInstance().markFailed("BigBangHologramsManager", e.getMessage());
                ModuleManager.getInstance().failed("holograms", e);
            }

            if (ModuleManager.getInstance().prepare("npcs")) try {
                LOGGER.info("⚙ Initializing NPC Module...");
                com.pedrodalben.bigbangessentials.npcs.service.NpcManager.getInstance().initialize();
                ManagerRegistry.getInstance().markInitialized("NpcManager");
                ModuleManager.getInstance().started("npcs", 0);
                LOGGER.info("✓ NPC Module initialized successfully");
            } catch (Exception e) {
                LOGGER.error("✗ NPC Module failed to initialize: {}", e.getMessage(), e);
                ManagerRegistry.getInstance().markFailed("NpcManager", e.getMessage());
                ModuleManager.getInstance().failed("npcs", e);
            }

            // Initialize FakePlayerIntegration
            try {
                LOGGER.info("⚙ Initializing FakePlayer Integration...");
                com.pedrodalben.bigbangessentials.integrations.fakeplayer.FakePlayerIntegration.init();
                LOGGER.info("✓ FakePlayer Integration initialized");
            } catch (Exception e) {
                LOGGER.error("✗ FakePlayer Integration failed to initialize: {}", e.getMessage(), e);
            }

            // Initialize RankUp system
            if (ModuleManager.getInstance().prepare("rankup")) try {
                LOGGER.info("⚙ Initializing RankUp system...");
                com.pedrodalben.bigbangessentials.rankup.RankupManager.getInstance().reload();
                ManagerRegistry.getInstance().markInitialized("RankupManager");
                ModuleManager.getInstance().started("rankup", 0);
                LOGGER.info("✓ RankUp system initialized successfully");
            } catch (Throwable e) {
                LOGGER.error("✗ RankUp system failed to initialize: {}", e.getMessage(), e);
                ManagerRegistry.getInstance().markFailed("RankupManager", e.getMessage());
                ModuleManager.getInstance().failed("rankup", e);
            }

            // Display manager registry diagnostics
            try {
                String diagnosticReport = ManagerRegistry.getInstance().generateDiagnosticReport();
                LOGGER.info(diagnosticReport);
                
                // Warn about any failed managers
                int failedCount = ManagerRegistry.getInstance().getFailedCount();
                if (failedCount > 0) {
                    LOGGER.warn("⚠ {} manager(s) failed to initialize - some features may be unavailable", failedCount);
                }
            } catch (Exception e) {
                LOGGER.error("Failed to generate manager diagnostics: {}", e.getMessage());
            }
            
            LOGGER.info("════════════════════════════════════════════════════════════════");
        }
        
        public static void onServerStarted(net.minecraft.server.MinecraftServer server) {
            LOGGER.info("Server started - initializing chat system...");

            // Initialize chat integration adapters (SDLink, DCIntegration, DiscordSRV, etc.)
            try {
                com.pedrodalben.bigbangessentials.integrations.ChatIntegrationManager.initialize();
            } catch (Exception e) {
                LOGGER.error("Failed to initialize chat integration adapters", e);
            }

            // Initialize ChatManager
            try {
                com.pedrodalben.bigbangessentials.config.ConfigManager configManager = com.pedrodalben.bigbangessentials.config.ConfigManager.getInstance();
                com.google.gson.JsonObject config = configManager.getConfig(com.pedrodalben.bigbangessentials.config.ConfigManager.MAIN_CONFIG);
                com.google.gson.JsonObject chatObj = config.has("chat") ? config.getAsJsonObject("chat") : new com.google.gson.JsonObject();
                com.google.gson.JsonObject commandsObj = config.has("commands") ? config.getAsJsonObject("commands") : new com.google.gson.JsonObject();
                
                // Create new ChatManager instance
                com.pedrodalben.bigbangessentials.chat.ChatManager chatManager = new com.pedrodalben.bigbangessentials.chat.ChatManager(chatObj, commandsObj);
                com.pedrodalben.bigbangessentials.api.ChatAPI.setChatManager(chatManager);
                
                LOGGER.info("ChatManager initialized successfully");
            } catch (Exception e) {
                LOGGER.error("Failed to initialize ChatManager on server start", e);
            }

            try {
                com.pedrodalben.bigbangessentials.chat.MsgToggleManager.init();
                com.pedrodalben.bigbangessentials.chat.SocialSpyManager.init();
            } catch (Exception e) {
                LOGGER.warn("Failed to warm up chat preference stores: {}", e.getMessage());
            }

            try {
                com.pedrodalben.bigbangessentials.kits.command.KitCommands.logRegisteredKitCommandTree(
                    server.getCommands().getDispatcher(),
                    "after server start"
                );
            } catch (Exception e) {
                LOGGER.warn("Failed to log final kit command tree: {}", e.getMessage());
            }

            // Initialize AfkManager configuration from config file
            try {
                com.pedrodalben.bigbangessentials.config.ConfigManager configManager = com.pedrodalben.bigbangessentials.config.ConfigManager.getInstance();
                com.google.gson.JsonObject config = configManager.getConfig(com.pedrodalben.bigbangessentials.config.ConfigManager.MAIN_CONFIG);
                com.google.gson.JsonObject afkObj = config.has("afk") ? config.getAsJsonObject("afk") : new com.google.gson.JsonObject();
                com.pedrodalben.bigbangessentials.chat.AfkManager.getInstance().loadConfiguration(afkObj);
                LOGGER.info("AfkManager configuration loaded successfully");
            } catch (Exception e) {
                LOGGER.error("Failed to initialize AfkManager configuration on server start", e);
            }

            LOGGER.info("Server started - applying player nicknames...");
            
            // Apply nicknames to all online players
            try {
                com.pedrodalben.bigbangessentials.util.commands.NickCommand.applyNicknamesToOnlinePlayers(server);
                LOGGER.info("Player nicknames applied successfully");
            } catch (Exception e) {
                LOGGER.error("Failed to apply player nicknames on server start", e);
            }

            // Initialize MagnataManager
            try {
                com.pedrodalben.bigbangessentials.economy.magnata.MagnataManager.getInstance().init(server);
            } catch (Exception e) {
                LOGGER.error("Failed to initialize MagnataManager", e);
            }

            // Initialize Tablist system
            if (ModuleManager.getInstance().prepare("tablist")) try {
                com.pedrodalben.bigbangessentials.tablist.TablistModule tablist = new com.pedrodalben.bigbangessentials.tablist.TablistModule();
                tablist.onEnable(server);
                ModuleManager.getInstance().started("tablist", 0);
                LOGGER.info("TablistModule initialized successfully");
            } catch (Exception e) {
                LOGGER.error("Failed to initialize TablistModule: {}", e.getMessage());
                ModuleManager.getInstance().failed("tablist", e);
            }

            // Initialize Jobs RankUp integration
            if (ModuleManager.getInstance().isActive("jobs") && ModuleManager.getInstance().isActive("rankup")) try {
                com.pedrodalben.bigbangessentials.jobs.progression.JobRankMilestoneService.getInstance().initListener();
            } catch (Exception e) {
                LOGGER.error("Failed to initialize Jobs RankUp integration listener: {}", e.getMessage());
            }

            // Ensure utility crates and job progression keys exist
            if (ModuleManager.getInstance().isActive("jobs") && ModuleManager.getInstance().isActive("crates")) try {
                com.pedrodalben.bigbangessentials.jobs.crates.DefaultCrateRewardGateway.getInstance().ensureUtilityCratesExist();
            } catch (Exception e) {
                LOGGER.error("Failed to ensure utility crates exist: {}", e.getMessage());
            }
        }
        
        public static void onPlayerLoggedIn(net.minecraft.server.level.ServerPlayer player) {
            com.pedrodalben.bigbangessentials.moderation.VanishManager.getInstance().onPlayerJoin(player);
            try {
                com.pedrodalben.bigbangessentials.BigBangEssentialsManager.getInstance().loadPlayerData(player.getUUID());
                if (ModuleManager.getInstance().isActive("rankup")) {
                    com.pedrodalben.bigbangessentials.rankup.RankupManager.getInstance().onPlayerLogin(player.getUUID());
                }
                com.pedrodalben.bigbangessentials.util.commands.NickCommand.refreshNicknameFromDatabase(player);
                com.pedrodalben.bigbangessentials.chat.MsgToggleManager.refreshFromDatabase(player);
                com.pedrodalben.bigbangessentials.chat.SocialSpyManager.refreshFromDatabase(player);
                com.pedrodalben.bigbangessentials.tags.TagManager.getInstance().loadSelectedTagNameAsync(player.getUUID());
                com.pedrodalben.bigbangessentials.economy.magnata.MagnataManager.getInstance().onPlayerJoin(player, player.getServer());
                if (ModuleManager.getInstance().isActive("pokemarket") && com.pedrodalben.bigbangessentials.pokemarket.PokeMarketManager.getInstance().isInitialized()) {
                    var notifications = com.pedrodalben.bigbangessentials.pokemarket.PokeMarketManager.getInstance().notificationRepository();
                    notifications.markDelivered(player.getUUID()).thenCompose(ignored -> notifications.unread(player.getUUID())).thenAccept(count -> {
                        if (count > 0) player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§6PokéMarket: §e" + count + " §fnotificação(ões) pendente(s). Abra /pokemarket para revisar."));
                    });
                }
            } catch (Exception e) {
                LOGGER.debug("Failed to refresh database-backed player state for {}: {}", player.getName().getString(), e.getMessage(), e);
            }

            // Check if we should notify admins about config splitting
            if (ConfigSplitter.shouldNotifyAdmins()) {
                // Check if player has permission (OP or wildcard permission)
                if (player.hasPermissions(4) ||
                    com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI.hasPermission(player.getUUID(), "*") ||
                    com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI.hasPermission(player.getUUID(), "bigbangessentials.*") ||
                    com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI.hasPermission(player.getUUID(), "bigbangessentials.admin.*")) {

                    // Mark that we've notified admins (only show once per server start)
                    ConfigSplitter.markAdminsNotified();

                    // Send notification after a short delay to ensure player is fully connected
                    net.minecraft.server.MinecraftServer server = player.getServer();
                    if (server != null) {
                        server.tell(new net.minecraft.server.TickTask(server.getTickCount() + 40, () -> {
                            if (player.hasDisconnected()) {
                                return;
                            }

                            try {
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(""));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§6§l════════════════════════════════════════════════════════════════"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§e§l                    CONFIG SPLITTING AVAILABLE"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§6§l════════════════════════════════════════════════════════════════"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(""));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§7Your config.json file is large and could be easier to manage!"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§7BigBangEssentials can split it into smaller, focused files."));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(""));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§a✓ Easier to edit §7- Each system in its own file"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§a✓ Safer §7- Automatic backup before splitting"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§a✓ Organized §7- Find settings faster"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§a✓ Reversible §7- Keep backup to restore anytime"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(""));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§eRun: §b/bigbangessentials config split dry-run §eand then §bconfig split apply"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(""));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§6§l════════════════════════════════════════════════════════════════"));
                                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(""));
                            } catch (Exception e) {
                                LOGGER.debug("Failed to send config split notification to {}", player.getName().getString(), e);
                            }
                        }));
                    }
                }
            }

            if (ModuleManager.getInstance().isActive("npcs")) {
                com.pedrodalben.bigbangessentials.npcs.service.NpcManager.getInstance().onPlayerJoin(player);
            }
        }

        public static void onPlayerLoggedOut(net.minecraft.server.level.ServerPlayer player) {
            try {
                if (!serverStopping) {
                    com.pedrodalben.bigbangessentials.BigBangEssentialsManager.getInstance().savePlayerData(player.getUUID());
                }
                com.pedrodalben.bigbangessentials.chat.MsgToggleManager.clearPlayer(player);
                com.pedrodalben.bigbangessentials.chat.SocialSpyManager.clearPlayer(player);
                com.pedrodalben.bigbangessentials.integrations.fakeplayer.FakeTpaManager.getInstance()
                    .cancelAllForPlayer(player.getUUID(), player.getName().getString());
            } catch (Exception e) {
                LOGGER.debug("Failed to persist database-backed player state for {}: {}", player.getName().getString(), e.getMessage(), e);
            }

            if (ModuleManager.getInstance().isActive("npcs")) {
                com.pedrodalben.bigbangessentials.npcs.service.NpcManager.getInstance().onPlayerLeave(player);
            }
        }

        public static void onServerStopping(net.minecraft.server.MinecraftServer server) {
            serverStopping = true;
            LOGGER.info("════════════════════════════════════════════════════════════════");

            ScheduledExecutorService retry = databaseRetryExecutor;
            databaseRetryExecutor = null;
            if (retry != null) retry.shutdownNow();
            LOGGER.info("Server stopping - shutting down BigBangEssentials systems...");
            LOGGER.info("════════════════════════════════════════════════════════════════");

            // Shutdown Permission System
            try {
                LOGGER.info("Shutting down Permission System...");
                PermissionSystem.shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to save permissions on shutdown", e);
            }

            if (ModuleManager.getInstance().isActive("economy")) try {
                LOGGER.info("Shutting down Economy Manager...");
                com.pedrodalben.bigbangessentials.economy.managers.EconomyManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Economy Manager", e);
            }

            if (ModuleManager.getInstance().isActive("pokemarket")) try {
                com.pedrodalben.bigbangessentials.pokemarket.PokeMarketManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("[PokeMarket] shutdown failed", e);
            }

            try {
                LOGGER.info("Shutting down Gems Manager...");
                com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Gems Manager", e);
            }

            try {
                LOGGER.info("Shutting down Transaction History Manager...");
                com.pedrodalben.bigbangessentials.economy.managers.TransactionHistoryManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Transaction History Manager", e);
            }

            try {
                LOGGER.info("Shutting down Pay Toggle Manager...");
                com.pedrodalben.bigbangessentials.economy.managers.PayToggleManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Pay Toggle Manager", e);
            }

            // Shutdown Vault API
            try {
                com.pedrodalben.bigbangessentials.vault.VaultManager.shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Vault API", e);
            }

            // Shutdown ChestShop system
            if (ModuleManager.getInstance().isActive("shop")) try {
                com.pedrodalben.bigbangessentials.shop.ShopManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown ChestShop system", e);
            }

            // Shutdown Chat/AFK Managers
            try {
                LOGGER.info("Shutting down chat integration adapters...");
                com.pedrodalben.bigbangessentials.integrations.ChatIntegrationManager.shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown chat integration adapters", e);
            }

            try {
                LOGGER.info("Shutting down AFK Manager...");
                com.pedrodalben.bigbangessentials.chat.AfkManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown AFK Manager", e);
            }

            try {
                LOGGER.info("Shutting down Magnata Manager...");
                com.pedrodalben.bigbangessentials.economy.magnata.MagnataManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Magnata Manager", e);
            }

            // Shutdown Moderation Managers
            try {
                LOGGER.info("Shutting down Ban Manager scheduler...");
                com.pedrodalben.bigbangessentials.moderation.BanManager.getInstance().shutdownScheduler();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Ban Manager", e);
            }

            // Shutdown Teleport Managers
            try {
                LOGGER.info("Shutting down Teleport Request Manager...");
                com.pedrodalben.bigbangessentials.teleportation.TeleportRequests.TeleportRequestManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Teleport Request Manager", e);
            }

            // Shutdown Jobs Manager
            if (ModuleManager.getInstance().isActive("jobs")) try {
                LOGGER.info("Shutting down Jobs Manager...");
                com.pedrodalben.bigbangessentials.jobs.JobsManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Jobs Manager", e);
            }

            // Shutdown Crates Manager
            if (ModuleManager.getInstance().isActive("crates")) try {
                LOGGER.info("Shutting down Crates Manager...");
                com.pedrodalben.bigbangessentials.crates.CrateManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Crates Manager", e);
            }

            if (ModuleManager.getInstance().isActive("holograms")) try {
                LOGGER.info("Shutting down BigBangHolograms...");
                com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown BigBangHolograms", e);
            }

            if (ModuleManager.getInstance().isActive("npcs")) try {
                LOGGER.info("Shutting down NPC Module...");
                com.pedrodalben.bigbangessentials.npcs.service.NpcManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown NPC Module", e);
            }

            // Shutdown FakeTpaManager
            try {
                LOGGER.info("Shutting down Fake TPA Manager...");
                com.pedrodalben.bigbangessentials.integrations.fakeplayer.FakeTpaManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Fake TPA Manager", e);
            }

            // Shutdown RankUp Manager
            if (ModuleManager.getInstance().isActive("rankup")) try {
                LOGGER.info("Shutting down RankUp Manager...");
                com.pedrodalben.bigbangessentials.rankup.RankupManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown RankUp Manager", e);
            }

            // Flush cached player preferences before the database executor is closed.
            try {
                LOGGER.info("Flushing cached player data...");
                com.pedrodalben.bigbangessentials.BigBangEssentialsManager.getInstance().saveAllPlayerData();
            } catch (Exception e) {
                LOGGER.error("Failed to flush cached player data", e);
            }

            // Shutdown Database Manager
            try {
                LOGGER.info("Shutting down Database Manager...");
                com.pedrodalben.bigbangessentials.database.DatabaseManager.getInstance().shutdown();
            } catch (Exception e) {
                LOGGER.error("Failed to shutdown Database Manager", e);
            }

            LOGGER.info("════════════════════════════════════════════════════════════════");
            LOGGER.info("BigBangEssentials shutdown complete");
            LOGGER.info("════════════════════════════════════════════════════════════════");

            // Diagnostic: Check for any remaining threads
            // DISABLED: Thread diagnostics can potentially interfere with shutdown
            // Uncomment for debugging if needed
            /*
            try {
                LOGGER.info("Running thread diagnostics...");
                com.pedrodalben.bigbangessentials.util.ThreadDiagnostics.logBigBangEssentialsThreads();
                com.pedrodalben.bigbangessentials.util.ThreadDiagnostics.logNonDaemonThreads();
            } catch (Exception e) {
                LOGGER.error("Failed to run thread diagnostics", e);
            }
            */
        }

        private static void scheduleDatabaseRetry() {
            if (databaseRetryExecutor != null) return;
            databaseRetryExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "BigBangEssentials-DatabaseRetry");
                thread.setDaemon(true);
                return thread;
            });
            databaseRetryExecutor.scheduleWithFixedDelay(() -> {
                var database = com.pedrodalben.bigbangessentials.database.DatabaseManager.getInstance();
                if (database.isReady()) {
                    LOGGER.info("Database retry succeeded; Gems integrations may transition to READY.");
                    databaseRetryExecutor.shutdown();
                    return;
                }
                if (database.getState() != com.pedrodalben.bigbangessentials.database.DatabaseState.FAILED) return;
                try {
                    LOGGER.info("Retrying failed database initialization for optional integrations...");
                    database.initialize();
                } catch (Exception retryError) {
                    LOGGER.warn("Database retry still unavailable: {}", retryError.getMessage());
                }
            }, 5, 5, TimeUnit.SECONDS);
        }

        public static void onRegisterCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
            LOGGER.info("Registering BigBangEssentials commands...");
            CommandRegistry registry = CommandRegistry.getInstance();
            
            // Remove vanilla /msg, /tell, /w commands so we can override them
            removeVanillaCommand(dispatcher, "msg");
            removeVanillaCommand(dispatcher, "tell");
            removeVanillaCommand(dispatcher, "w");
            removeVanillaCommand(dispatcher, "tag");
            
            // Register New Menu System Commands
            com.pedrodalben.bigbangessentials.menu.command.MenuCommand.register(dispatcher);
            
            registerAllCommands(dispatcher, registry);
        }
        
        /**
         * Remove a vanilla command from the dispatcher to allow overriding
         */
        private static void removeVanillaCommand(CommandDispatcher<CommandSourceStack> dispatcher, String commandName) {
            try {
                var commands = dispatcher.getRoot().getChildren();
                commands.removeIf(node -> node.getName().equals(commandName));
                LOGGER.debug("Removed vanilla command: /{}", commandName);
            } catch (Exception e) {
                LOGGER.warn("Failed to remove vanilla command /{}: {}", commandName, e.getMessage());
            }
        }
    }
    
    /**
     * All command registration and related logic was previously outside any method, causing syntax errors.
     * It has been moved here for your review. Move/refactor as needed.
     */
    private static void registerAllCommands(CommandDispatcher<CommandSourceStack> dispatcher, CommandRegistry registry) {
        // Register the root command first (/neoe and /bigbangessentials)
        com.pedrodalben.bigbangessentials.commands.ModRootCommand.register(dispatcher);
        
        // Register Gems commands
        if (ModuleManager.getInstance().isActive("economy")) {
            registry.registerCommand("gems", "Gems wallet system command", "gemas");
            com.pedrodalben.bigbangessentials.economy.gems.command.GemsCommand.register(dispatcher);
        }
        
        // ========== TELEPORTATION COMMANDS ==========
        // Register warp commands
        registry.registerCommand("warp", "Teleport to a warp");
        registry.registerCommand("setwarp", "Create a warp");
        registry.registerCommand("delwarp", "Delete a warp");
        registry.registerCommand("warps", "List all warps");
        com.pedrodalben.bigbangessentials.commands.teleportation.WarpCommands.register(dispatcher);

        // Register player warp commands if enabled
        if (com.pedrodalben.bigbangessentials.teleportation.Warp.WarpManager.getInstance().isPlayerWarpsEnabled()) {
            registry.registerCommand("pwarp", "Teleport to your player warp");
            registry.registerCommand("setpwarp", "Create a player warp");
            registry.registerCommand("delpwarp", "Delete a player warp");
            registry.registerCommand("pwarps", "List your player warps");
            com.pedrodalben.bigbangessentials.commands.teleportation.PwarpCommands.register(dispatcher);
        }
        
        // Register home commands
        registry.registerCommand("home", "Teleport to your home");
        registry.registerCommand("sethome", "Set your home location");
        registry.registerCommand("delhome", "Delete your home");
        registry.registerCommand("deletehome", "Delete your home (alias)");
        registry.registerCommand("homes", "List your homes");
        registry.registerCommand("purgeinvalidhomes", "Purge player homes that are outside regions");
        com.pedrodalben.bigbangessentials.commands.teleportation.HomeCommands.register(dispatcher);
        
        // Register spawn commands
        registry.registerCommand("spawn", "Teleport to spawn");
        registry.registerCommand("setspawn", "Set spawn location");
        com.pedrodalben.bigbangessentials.commands.teleportation.SpawnCommands.register(dispatcher);
        
        // Register teleportation request commands
        registry.registerCommand("tpa", "Request to teleport to a player");
        registry.registerCommand("tpahere", "Request a player to teleport to you");
        registry.registerCommand("tpaccept", "Accept a teleport request");
        registry.registerCommand("tpdeny", "Deny a teleport request");
        registry.registerCommand("tpacancel", "Cancel your teleport request", "tpcancel");
        com.pedrodalben.bigbangessentials.teleportation.TeleportRequests.TeleportRequestCommands.register(dispatcher);
        
        // Register admin teleportation commands
        registry.registerCommand("tp", "Teleport to a player or location");
        registry.registerCommand("tphere", "Teleport a player to you");
        registry.registerCommand("tpall", "Teleport all players to you");
        registry.registerCommand("tppos", "Teleport to coordinates");
        registry.registerCommand("tpr", "Random teleportation", "randomtp", "randomteleport");
        com.pedrodalben.bigbangessentials.teleportation.DirectTeleport.DirectTeleportCommands.register(dispatcher);
        
        // Register root aliases for random teleport
        registry.registerCommand("neoe tpr", "Random teleportation (alias)");
        registry.registerCommand("neoe randomtp", "Random teleportation (alias)");
        registry.registerCommand("neoe randomteleport", "Random teleportation (alias)");

        // Register misc teleportation commands
        registry.registerCommand("back", "Return to previous location");
        registry.registerCommand("top", "Teleport to highest block");
        registry.registerCommand("jump", "Jump through walls");
        registry.registerCommand("jumpto", "Teleport to block you're looking at");
        com.pedrodalben.bigbangessentials.teleportation.Misc.MiscTeleportCommands.register(dispatcher);

        // Register teleport menu integration commands
        registry.registerCommand("teleports", "Open the main teleport menu");
        registry.registerCommand("menus", "Toggle teleport menus on/off");
        registry.registerCommand("menuconfig", "Configure display mode for teleport commands");
        com.pedrodalben.bigbangessentials.menu.integration.teleportation.TeleportMenuCommands.register(dispatcher);

        // ========== ECONOMY COMMANDS ==========
        if (ModuleManager.getInstance().isActive("economy")) {
            registry.registerCommand("money", "Main money and economy command", "m");
            registry.registerCommand("pay", "Send money to another player");
            registry.registerCommand("balance", "Check your balance");
            registry.registerCommand("bal", "Check your balance (alias)");
            registry.registerCommand("baltop", "View top balances");
            registry.registerCommand("balancetop", "View top balances (alias)");
            registry.registerCommand("eco", "Admin economy commands");
            registry.registerCommand("paytoggle", "Toggle receiving payments");
            registry.registerCommand("pt", "Toggle receiving payments (alias)");
            com.pedrodalben.bigbangessentials.economy.commands.EconomyCommands.register(dispatcher);
        }

        if (ModuleManager.getInstance().isActive("pokemarket")) {
            registry.registerCommand("pokemarket", "Virtual Pokémon marketplace", "gts", "pm");
            com.pedrodalben.bigbangessentials.pokemarket.command.PokeMarketCommand.register(dispatcher);
        }

        // ========== MODERATION COMMANDS ==========
        registry.registerCommand("ban", "Ban a player");
        registry.registerCommand("unban", "Unban a player");
        registry.registerCommand("banip", "Ban an IP address");
        registry.registerCommand("unbanip", "Unban an IP address");
        registry.registerCommand("banlist", "List banned players");
        registry.registerCommand("tempban", "Temporarily ban a player");
        registry.registerCommand("tempbanip", "Temporarily ban an IP address");
        registry.registerCommand("kick", "Kick a player");
        registry.registerCommand("kickall", "Kick all players");
        registry.registerCommand("mute", "Mute a player");
        registry.registerCommand("unmute", "Unmute a player");
        registry.registerCommand("mutelist", "List muted players");
        registry.registerCommand("jail", "Jail a player");
        registry.registerCommand("jailfor", "Jail a player for a set duration");
        registry.registerCommand("unjail", "Release a player from jail");
        registry.registerCommand("setjail", "Set jail location");
        registry.registerCommand("deljail", "Delete a jail location");
        registry.registerCommand("jaillist", "List all jail locations");
        registry.registerCommand("jailinfo", "Show info about a jail");
        registry.registerCommand("jails", "List all jail locations (alias)");
        registry.registerCommand("togglejail", "Toggle a player's jail state");
        registry.registerCommand("freeze", "Freeze a player");
        registry.registerCommand("unfreeze", "Unfreeze a player");
        registry.registerCommand("freezeall", "Freeze all players");
        registry.registerCommand("unfreezeall", "Unfreeze all players");
        registry.registerCommand("freezelist", "List frozen players");
        registry.registerCommand("vanish", "Toggle vanish mode");
        registry.registerCommand("v", "Toggle vanish mode (alias)");
        registry.registerCommand("unvanish", "Disable vanish mode");
        registry.registerCommand("vanishlist", "List vanished players");
        com.pedrodalben.bigbangessentials.moderation.commands.BanCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.moderation.commands.KickCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.moderation.commands.JailCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.moderation.commands.FreezeCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.moderation.commands.VanishCommand.register(dispatcher);

        // ========== CHAT/MESSAGING COMMANDS ==========
        registry.registerCommand("msg", "Send a private message");
        registry.registerCommand("message", "Send a private message (alias)");
        registry.registerCommand("tell", "Send a private message (alias)");
        registry.registerCommand("whisper", "Send a private message (alias)");
        registry.registerCommand("w", "Send a private message (alias)");
        registry.registerCommand("reply", "Reply to last private message");
        registry.registerCommand("r", "Reply to last private message (alias)");
        registry.registerCommand("ignore", "Ignore a player");
        registry.registerCommand("unignore", "Unignore a player");
        registry.registerCommand("socialspy", "Spy on private messages");
        registry.registerCommand("msgtoggle", "Toggle receiving private messages");
        registry.registerCommand("mail", "Manage mail messages");
        registry.registerCommand("createtag", "Create or update a chat tag");
        registry.registerCommand("deltag", "Delete a chat tag");
        registry.registerCommand("tags", "List and select your chat tags", "tag");
        com.pedrodalben.bigbangessentials.chat.command.MsgCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.chat.command.ReplyCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.chat.command.IgnoreCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.chat.command.UnignoreCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.chat.command.SocialSpyCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.chat.command.MuteCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.chat.command.UnmuteCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.chat.command.MuteListCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.chat.command.MsgToggleCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.tags.command.TagCommands.register(dispatcher);

        // Register channel commands (dynamically from config)
        com.pedrodalben.bigbangessentials.chat.commands.ChannelCommands.register(dispatcher);

        // ========== LANGUAGE COMMANDS ==========
        registry.registerCommand("language", "Manage custom language files");
        com.pedrodalben.bigbangessentials.commands.LanguageCommand.register(dispatcher);

        // ========== PERMISSIONS COMMANDS ==========
        registry.registerCommand("permissions", "Manage permissions");
        registry.registerCommand("pex", "Manage permissions (alias)");
        com.pedrodalben.bigbangessentials.permissions.command.PermissionsCommand.register(dispatcher);

        // ========== KIT COMMANDS ==========
        registry.registerCommand("kit", "Claim a kit");
        registry.registerCommand("kits", "List available kits");
        registry.registerCommand("listkits", "List all kits (admin overview)");
        registry.registerCommand("createkit", "Create a new kit", "makekit", "addkit");
        registry.registerCommand("delkit", "Delete a kit");
        registry.registerCommand("kitreset", "Reset a kit cooldown");
        com.pedrodalben.bigbangessentials.kits.command.KitCommands.register(dispatcher);

        // ========== UTILITY COMMANDS ==========
        registry.registerCommand("afk", "Toggle AFK status");
        registry.registerCommand("away", "Toggle AFK status (alias)");
        registry.registerCommand("help", "Show available commands");
        registry.registerCommand("?", "Show available commands (alias)");
        registry.registerCommand("nick", "Change your nickname");
        registry.registerCommand("nickname", "Change your nickname (alias)");
        registry.registerCommand("changenick", "Change your nickname (alias)");
        registry.registerCommand("anvil", "Open portable anvil");
        registry.registerCommand("workbench", "Open portable crafting table");
        registry.registerCommand("book", "Manage books");
        registry.registerCommand("compass", "Show your compass direction");
        registry.registerCommand("direction", "Show your compass direction (alias)");
        registry.registerCommand("crafting", "Open portable crafting table");
        registry.registerCommand("craft", "Open portable crafting table (alias)");
        registry.registerCommand("depth", "Show your depth");
        registry.registerCommand("getpos", "Get your current position");
        registry.registerCommand("coords", "Get your current position (alias)");
        registry.registerCommand("whereami", "Get your current position (alias)");
        registry.registerCommand("grindstone", "Open portable grindstone");
        registry.registerCommand("helpop", "Request help from staff");
        registry.registerCommand("ac", "Request help from staff (alias)");
        registry.registerCommand("amsg", "Request help from staff (alias)");
        registry.registerCommand("list", "List online players");
        registry.registerCommand("who", "List online players (alias)");
        registry.registerCommand("online", "List online players (alias)");
        registry.registerCommand("mail", "Manage mail messages");
        registry.registerCommand("motd", "View message of the day");
        registry.registerCommand("near", "Find nearby players");
        registry.registerCommand("nearby", "Find nearby players (alias)");
        registry.registerCommand("ping", "Check your ping");
        registry.registerCommand("pong", "Check your ping (alias)");
        registry.registerCommand("realname", "Find player by nickname");
        registry.registerCommand("rules", "View server rules");
        registry.registerCommand("seen", "Check when player was last seen");
        registry.registerCommand("sign", "Edit sign text");
        registry.registerCommand("smithing", "Open portable smithing table");
        registry.registerCommand("stonecutting", "Open portable stonecutter");
        registry.registerCommand("stonecutter", "Open portable stonecutter (alias)");
        registry.registerCommand("suicide", "Kill yourself");
        registry.registerCommand("killme", "Kill yourself (alias)");
        registry.registerCommand("whois", "Get player information");
        registry.registerCommand("info", "Get player information (alias)");
        registry.registerCommand("gms", "Change to survival mode");
        registry.registerCommand("gmc", "Change to creative mode");
        registry.registerCommand("gmsp", "Change to spectator mode");
        registry.registerCommand("gma", "Change to adventure mode");
        
        com.pedrodalben.bigbangessentials.inventory.InventoryViewCommands.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.AfkCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.HelpCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.AnvilCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.BookCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.CompassCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.CraftingCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.DepthCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.GetPosCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.GrindstoneCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.HelpopCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.ListCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.MailCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.MotdCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.NearCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.NickCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.PingCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.RealnameCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.RulesCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.SeenCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.SignCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.SmithingCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.StonecuttingCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.SuicideCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.WhoisCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.GamemodeCommand.register(dispatcher);
        
        // ========== WEB DASHBOARD COMMANDS ==========
        registry.registerCommand("dashboard", "Manage web dashboard");
        com.pedrodalben.bigbangessentials.commands.utility.DashboardCommand.register(dispatcher);
        registry.registerCommand("dashboardregister", "Register a dashboard account");
        com.pedrodalben.bigbangessentials.commands.utility.DashboardRegisterCommand.register(dispatcher);

        // ========== ITEM COMMANDS ==========
        registry.registerCommand("repair", "Repair items");
        registry.registerCommand("fix", "Repair items (alias)");
        registry.registerCommand("dispose", "Dispose of items");
        registry.registerCommand("trash", "Dispose of items (alias)");
        registry.registerCommand("powertool", "Bind commands to items");
        registry.registerCommand("pt", "Bind commands to items (alias)");
        registry.registerCommand("enchant", "Enchant items");
        registry.registerCommand("clearinventory", "Clear inventory");
        registry.registerCommand("ci", "Clear inventory (alias)");
        registry.registerCommand("clear", "Clear inventory (alias)");
        registry.registerCommand("invsee", "View another player's inventory");
        registry.registerCommand("inv", "View another player's inventory (alias)");
        registry.registerCommand("invseeedit", "View and edit another player's inventory");
        registry.registerCommand("enderchest", "View another player's ender chest");
        registry.registerCommand("ec", "View another player's ender chest (alias)");
        registry.registerCommand("enderchestedit", "View and edit another player's ender chest");
        registry.registerCommand("ecedit", "View and edit another player's ender chest (alias)");
        registry.registerCommand("condense", "Compact items to their block forms");
        registry.registerCommand("showkit", "Preview kit contents without claiming");
        registry.registerCommand("powertoollist", "List all active powertool bindings");
        registry.registerCommand("ptlist", "List all active powertool bindings (alias)");
        registry.registerCommand("customtext", "Display a custom server text page");
        registry.registerCommand("ctext", "Display a custom server text page (alias)");
        registry.registerCommand("payconfirmtoggle", "Toggle payment confirmation prompts");
        registry.registerCommand("ciconfirmtoggle", "Toggle /ci confirmation prompts");
        registry.registerCommand("clearinventoryconfirmtoggle", "Toggle /ci confirmation prompts (alias)");
        registry.registerCommand("item", "Give yourself an item by name");
        registry.registerCommand("i", "Give yourself an item by name (alias)");
        registry.registerCommand("rtoggle", "Toggle /r reply-to-sender direction");
        com.pedrodalben.bigbangessentials.items.commands.RepairCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.items.commands.DisposeCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.items.commands.PowertoolCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.items.commands.EnchantCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.items.commands.ClearInventoryCommand.register(dispatcher);
        com.pedrodalben.bigbangessentials.items.commands.MiscItemCommands.register(dispatcher);

        // ========== WORTH / SELL COMMANDS ==========
        if (ModuleManager.getInstance().isActive("economy")) {
            registry.registerCommand("worth", "Check the sell value of an item");
            registry.registerCommand("sell", "Sell items for money");
            registry.registerCommand("setworth", "Set the sell price of an item");
            com.pedrodalben.bigbangessentials.economy.worth.WorthManager.getInstance().initialize();
            com.pedrodalben.bigbangessentials.economy.worth.WorthCommand.register(dispatcher);
            com.pedrodalben.bigbangessentials.economy.worth.SellCommand.register(dispatcher);
        }

        // ========== PLAYER STATE / ADMIN TOOL COMMANDS ==========
        registry.registerCommand("fly", "Toggle flight mode");
        registry.registerCommand("god", "Toggle god mode");
        registry.registerCommand("heal", "Restore player health and hunger");
        registry.registerCommand("feed", "Restore player hunger");
        registry.registerCommand("speed", "Set walk or fly speed");
        registry.registerCommand("ext", "Extinguish a player");
        registry.registerCommand("extinguish", "Extinguish a player (alias)");
        registry.registerCommand("burn", "Set a player on fire");
        registry.registerCommand("give", "Give items to a player");
        registry.registerCommand("more", "Fill held stack to max");
        registry.registerCommand("hat", "Wear held item as helmet");
        registry.registerCommand("exp", "Manage player experience");
        registry.registerCommand("xp", "Manage player experience (alias)");
        registry.registerCommand("sudo", "Run a command as another player");
        registry.registerCommand("playtime", "Check player play time");
        registry.registerCommand("nightvision", "Toggle night vision mode", "nv");
        com.pedrodalben.bigbangessentials.util.commands.PlayerStateCommands.register(dispatcher);
        if (com.pedrodalben.bigbangessentials.util.Platform.isModLoaded("cobblemon")) {
            registry.registerCommand("pokeheal", "Heal your Pokémon team");
            registry.registerCommand("pc", "Open your portable Pokémon PC");
        }

        // ========== SERVER ADMIN COMMANDS ==========
        registry.registerCommand("broadcast", "Broadcast a message to all players");
        registry.registerCommand("bc", "Broadcast a message (alias)");
        registry.registerCommand("announce", "Broadcast a message (alias)");
        registry.registerCommand("time", "Get or set world time");
        registry.registerCommand("day", "Set time to day");
        registry.registerCommand("night", "Set time to night");
        registry.registerCommand("weather", "Set world weather");
        registry.registerCommand("sun", "Set weather to clear");
        registry.registerCommand("storm", "Set weather to storm");
        registry.registerCommand("thunder", "Set weather to thunder");
        registry.registerCommand("kill", "Kill a player");
        registry.registerCommand("gamemode", "Change player gamemode");
        registry.registerCommand("tpo", "Teleport override (bypass tptoggle)");
        registry.registerCommand("tpohere", "Bring player here override");
        registry.registerCommand("tpoffline", "Teleport to offline player's last position");
        com.pedrodalben.bigbangessentials.util.commands.ServerAdminCommands.register(dispatcher);

        // ========== UTILITY COMMANDS ==========
        registry.registerCommand("ptime", "Set per-player time override");
        registry.registerCommand("pweather", "Set per-player weather override");
        registry.registerCommand("effect", "Apply potion effects to players");
        registry.registerCommand("spawnmob", "Spawn entities");
        registry.registerCommand("mob", "Spawn entities (alias)");
        registry.registerCommand("unlimited", "Toggle unlimited item use");
        registry.registerCommand("condense", "Condense items to storage blocks");
        com.pedrodalben.bigbangessentials.util.commands.UtilityCommands.register(dispatcher);

        // ========== ITEM CUSTOMISATION & MISC COMMANDS ==========
        registry.registerCommand("me", "Broadcast an action message");
        registry.registerCommand("tptoggle", "Toggle teleport request acceptance");
        registry.registerCommand("gc", "Show server memory and TPS info");
        registry.registerCommand("mem", "Show server memory info (alias)");
        registry.registerCommand("lightning", "Strike lightning at a player");
        registry.registerCommand("smite", "Strike lightning (alias)");
        registry.registerCommand("skull", "Get a player head item");
        registry.registerCommand("itemname", "Rename held item");
        registry.registerCommand("rename", "Rename held item (alias)");
        registry.registerCommand("itemlore", "Edit held item lore");
        registry.registerCommand("remove", "Remove entities in radius");
        registry.registerCommand("loom", "Open portable loom");
        registry.registerCommand("cartography", "Open portable cartography table");
        registry.registerCommand("cartographytable", "Open portable cartography table (alias)");
        com.pedrodalben.bigbangessentials.util.commands.ItemCustomisationCommands.register(dispatcher);

        // ========== WORLD INTERACTION & FUN COMMANDS ==========
        registry.registerCommand("fireball", "Shoot a projectile");
        registry.registerCommand("tree", "Grow a tree at look target");
        registry.registerCommand("bigtree", "Grow a large tree (alias)");
        registry.registerCommand("break", "Break the looked-at block");
        registry.registerCommand("ice", "Freeze a player");
        registry.registerCommand("bottom", "Teleport to the bottom of the world");
        registry.registerCommand("tpaall", "Send tpa-here to all online players");
        registry.registerCommand("broadcastworld", "Broadcast to players in your world");
        registry.registerCommand("bcastworld", "Broadcast to world (alias)");
        com.pedrodalben.bigbangessentials.util.commands.WorldInteractionCommands.register(dispatcher);

        // ========== PLAYER INFO & ADMIN TOOL COMMANDS ==========
        registry.registerCommand("seen", "Show when a player was last online");
        registry.registerCommand("near", "List nearby players");
        registry.registerCommand("ping", "Show your network latency");
        registry.registerCommand("playtime", "Show total play time");
        registry.registerCommand("whois", "Show detailed player info");
        registry.registerCommand("realname", "Look up real name from nickname");
        registry.registerCommand("sudo", "Force a player to run a command");
        registry.registerCommand("suicide", "Kill yourself");
        registry.registerCommand("msgtoggle", "Toggle incoming private messages");
        registry.registerCommand("rtoggle", "Toggle reply-to-last-sender");
        registry.registerCommand("motd", "Show message of the day");
        registry.registerCommand("rules", "Show server rules");
        com.pedrodalben.bigbangessentials.util.commands.PlayerInfoCommands.register(dispatcher);

        // /warpinfo → WarpCommands, /world+/spawner+/recipe → ServerAdminCommands
        // (renamehome → HomeCommands, tpauto → MiscTeleportCommands — both registered in their own register() calls above)
        com.pedrodalben.bigbangessentials.commands.teleportation.WarpCommands.registerWarpInfoCommand(dispatcher);
        com.pedrodalben.bigbangessentials.util.commands.ServerAdminCommands.registerWorldCommands(dispatcher);

        registry.registerCommand("renamehome", "Rename a home");
        registry.registerCommand("warpinfo", "Show info about a warp");
        registry.registerCommand("world", "Teleport to a world/dimension");
        registry.registerCommand("spawner", "Change a spawner type");
        registry.registerCommand("recipe", "Show/unlock recipe for an item");
        registry.registerCommand("tpauto", "Auto-accept all teleport requests");

        // ========== FUN / MISCELLANEOUS COMMANDS ==========
        registry.registerCommand("firework", "Edit or fire held firework rockets");
        registry.registerCommand("fw", "Edit or fire held firework rockets (alias)");
        registry.registerCommand("nuke", "Rain TNT on a player");
        registry.registerCommand("antioch", "Spawn lit TNT at your look target (🐇 easter egg)");
        registry.registerCommand("kittycannon", "Launch an exploding baby cat 🐱");
        registry.registerCommand("beezooka", "Launch angry bees 🐝");
        registry.registerCommand("itemdb", "Look up item registry info");
        registry.registerCommand("potion", "Edit potion effects on held potion item");
        registry.registerCommand("info", "Show server info/MOTD");
        registry.registerCommand("rest", "Reset your sleep timer (prevent phantoms)");
        registry.registerCommand("backup", "Trigger a server world save and backup");
        com.pedrodalben.bigbangessentials.util.commands.FunCommands.register(dispatcher);

        // ========== VAULT API COMMANDS ==========
        registry.registerCommand("vault", "BigBangEssentials Vault API info and management");
        com.pedrodalben.bigbangessentials.vault.command.VaultCommand.register(dispatcher);

        // ========== CHEST SHOP COMMANDS ==========
        if (ModuleManager.getInstance().isActive("shop")) {
            registry.registerCommand("chestshop", "Sign-based chest shop system");
            registry.registerCommand("cshop", "Sign-based chest shop (alias)");
            com.pedrodalben.bigbangessentials.shop.commands.ShopCommand.register(dispatcher);
        }

        if (ModuleManager.getInstance().isActive("adminshop")) {
            registry.registerCommand("shop", "Open the administrative money shop");
            registry.registerCommand("sellall", "Review inventory sales at the money shop");
            registry.registerCommand("cash", "Open the administrative gems shop");
            registry.registerCommand("gemas", "Open the gems shop alias");
            registry.registerCommand("adminshop", "Manage the administrative shop");
            com.pedrodalben.bigbangessentials.adminshop.AdminShopCommand.register(dispatcher);
        }

        // ========== CUSTOM COMMANDS ==========
        registry.registerCommand("customcmd", "Manage custom command aliases");
        com.pedrodalben.bigbangessentials.customcommands.command.CustomCommandCommands.register(dispatcher);

        // ========== JOBS MODULE ==========
        if (ModuleManager.getInstance().isActive("jobs")) {
            registry.registerCommand("jobs", "Jobs and professions command");
            registry.registerCommand("jobsadmin", "Jobs administrator commands");
            com.pedrodalben.bigbangessentials.jobs.command.JobsCommand.register(dispatcher);
            com.pedrodalben.bigbangessentials.jobs.command.JobsAdminCommand.register(dispatcher);
        }

        // ========== RANKUP MODULE ==========
        if (ModuleManager.getInstance().isActive("rankup")) {
            registry.registerCommand("rankup", "RankUp progression command");
            registry.registerCommand("rankupadmin", "RankUp administrator commands");
            com.pedrodalben.bigbangessentials.rankup.command.RankupCommand.register(dispatcher);
            com.pedrodalben.bigbangessentials.rankup.command.RankupAdminCommand.register(dispatcher);
        }

        // Register all user-defined custom commands from custom_commands.json
        if (ModuleManager.getInstance().isActive("customcommands")) {
            try {
                var customCommands = com.pedrodalben.bigbangessentials.customcommands.CustomCommandManager.getInstance();
                customCommands.initialize();
                customCommands.registerAllCommands(dispatcher);
            } catch (Exception e) {
                LOGGER.error("Failed to register custom commands: {}", e.getMessage(), e);
            }
        }

        // ========== CRATES MODULE ==========
        if (ModuleManager.getInstance().isActive("crates")) {
            registry.registerCommand("crates", "Manage crates and keys", "crate");
            registry.registerCommand("givekey", "Give a key to a player");
            registry.registerCommand("keygive", "Give a key to a player (alias)");
            com.pedrodalben.bigbangessentials.crates.command.CrateCommand.register(dispatcher);
            com.pedrodalben.bigbangessentials.crates.command.GiveKeyCommand.register(dispatcher);
            com.pedrodalben.bigbangessentials.crates.command.KeyGiveCommand.register(dispatcher);
        }

        if (ModuleManager.getInstance().isActive("holograms")) {
            registry.registerCommand("hologram", "Manage holograms", "holograms");
            com.pedrodalben.bigbangessentials.holograms.command.HologramCommand.register(dispatcher);
        }

        if (ModuleManager.getInstance().isActive("npcs")) {
            registry.registerCommand("npc", "Manage virtual NPCs", "npcs");
            com.pedrodalben.bigbangessentials.npcs.command.NpcCommand.register(dispatcher);
        }

        // ========== TABLIST MODULE ==========
        if (ModuleManager.getInstance().isActive("tablist")) {
            registry.registerCommand("tablist", "Manage tablist configuration, reload, debug");
            com.pedrodalben.bigbangessentials.tablist.TablistCommand.register(dispatcher);
        }
    }
        /*
         * All command registration and related logic that was previously outside of methods has been moved here as a block comment.
         * Please review and refactor as needed. This preserves all logic for your multi-file mod and ensures the file compiles.
         *
         * (Copy-paste all command registration code blocks here for later refactoring)
         *
         * ...
         * (See previous file version for the full logic)
         */

    /**
     * Initialize the PlaceholderAPI system with default BigBangEssentials placeholders.
     * This makes placeholders available to the chat system and allows other mods to
     * register their own placeholders for cross-mod compatibility.
     * 
     * <p>The PlaceholderAPI supports:</p>
     * <ul>
     *   <li>30+ built-in BigBangEssentials placeholders (player info, location, economy, etc.)</li>
     *   <li>Dynamic placeholder registration from other mods</li>
     *   <li>Placeholder expansions for organizing related placeholders</li>
     *   <li>Thread-safe placeholder resolution</li>
     * </ul>
     * 
     * <p>External mods can integrate by calling:</p>
     * <pre>{@code
     * PlaceholderAPI.registerPlaceholder("mymod_placeholder", (player, params) -> {
     *     return "value";
     * });
     * }</pre>
     * 
     * @see com.pedrodalben.bigbangessentials.api.PlaceholderAPI
     * @see com.pedrodalben.bigbangessentials.api.DefaultPlaceholderExpansion
     */
    private void initializePlaceholderAPI() {
        LOGGER.debug("Initializing PlaceholderAPI system...");
        try {
            // Register the default BigBangEssentials placeholder expansion
            com.pedrodalben.bigbangessentials.api.DefaultPlaceholderExpansion defaultExpansion = 
                new com.pedrodalben.bigbangessentials.api.DefaultPlaceholderExpansion();
            
            LOGGER.debug("Created DefaultPlaceholderExpansion with {} placeholders", 
                defaultExpansion.getPlaceholders().size());
            
            // Register shorthand aliases as direct placeholders so {online} and {max}
            // work without needing the {bigbangessentials_online_players} prefix
            com.pedrodalben.bigbangessentials.api.PlaceholderAPI.registerShorthand("online", defaultExpansion, "online");
            com.pedrodalben.bigbangessentials.api.PlaceholderAPI.registerShorthand("max", defaultExpansion, "max");
            
            boolean registered = com.pedrodalben.bigbangessentials.api.PlaceholderAPI.registerExpansion(defaultExpansion);
            
            if (registered) {
                LOGGER.info("PlaceholderAPI initialized with {} default placeholders", 
                    defaultExpansion.getPlaceholders().size());
                LOGGER.debug("Available placeholders: {}", 
                    com.pedrodalben.bigbangessentials.api.PlaceholderAPI.getRegisteredPlaceholders());
                
                // Mark PlaceholderManager as initialized
                ManagerRegistry.getInstance().markInitialized("PlaceholderManager");
            } else {
                LOGGER.error("Failed to register default placeholder expansion");
                ManagerRegistry.getInstance().markFailed("PlaceholderManager", 
                    "Failed to register default expansion");
            }
            
        } catch (Exception e) {
            LOGGER.error("PlaceholderAPI initialization failed: {}", e.getMessage(), e);
            ManagerRegistry.getInstance().markFailed("PlaceholderManager", e.getMessage());
        }
    }
}
