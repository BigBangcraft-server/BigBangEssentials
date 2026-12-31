package com.pedrodalben.bigbangessentials.fabric;

import com.pedrodalben.bigbangessentials.BigBangEssentials;
import com.pedrodalben.bigbangessentials.economy.gems.shop.GemShopMenu;
import com.pedrodalben.bigbangessentials.fabric.bank.BankCommands;
import com.pedrodalben.bigbangessentials.fabric.bank.FabricBank;
import com.pedrodalben.bigbangessentials.fabric.impl.FabricPlatformProvider;
import com.pedrodalben.bigbangessentials.fabric.impl.FabricTextDisplayMetadataFactory;
import com.pedrodalben.bigbangessentials.holograms.render.TextDisplayMetadata;
import com.pedrodalben.bigbangessentials.util.Platform;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;

public class FabricModEntrypoint implements ModInitializer {

    @Override
    public void onInitialize() {
        // Initialize Platform bridge
        Platform.init(new FabricPlatformProvider());

        if (FabricLoader.getInstance().isModLoaded("bigminecraftaddons")) {
            var channel = ResourceLocation.fromNamespaceAndPath("bigminecraftaddons", "wings/state_v1");
            var fitting = ResourceLocation.fromNamespaceAndPath("bigminecraftaddons", "wardrobe/private_v2");
            GemShopMenu.installFittingSupport(player -> Boolean.getBoolean("bigminecraftaddons.wardrobe.preview")
                    && player.connection != null && player.connection.isAcceptingMessages()
                    && player.server.getCommands().getDispatcher().getRoot().getChild("bmcprovador") != null
                    && ServerPlayNetworking.canSend(player, fitting));
            var appearance = ResourceLocation.fromNamespaceAndPath("bigminecraftaddons", "wardrobe/appearance_v1");
            var observed = ResourceLocation.fromNamespaceAndPath("bigminecraftaddons", "effects/observed_v1");
            var personal = ResourceLocation.fromNamespaceAndPath("bigminecraftaddons", "effects/self_v1");
            GemShopMenu.installWardrobeSupport(player -> ServerPlayNetworking.canSend(player, appearance)
                    && ServerPlayNetworking.canSend(player, observed) && ServerPlayNetworking.canSend(player, personal));
            GemShopMenu.installPresentation(GemPresentation::adapt);
            GemShopMenu.installWingSupport(player -> player.connection != null
                    && player.connection.isAcceptingMessages() && ServerPlayNetworking.canSend(player, channel));
        }

        // Install Fabric hologram metadata factory (relies on @Accessor mixin)
        TextDisplayMetadata.install(new FabricTextDisplayMetadataFactory());

        // Initialize common systems
        com.pedrodalben.bigbangessentials.menu.neoforge.NeoForgeMenuRenderer
                .installPresentation(PhonePresentation::adapt);
        com.pedrodalben.bigbangessentials.crates.menu.AbstractCrateMenu
                .installPresentation(new EditorPresentation());
        BigBangEssentials.init();
        FabricBank.register();
        com.pedrodalben.bigbangessentials.fabric.regions.Regions.register();
        com.pedrodalben.bigbangessentials.fabric.regions.LeafDecay.register();
        com.pedrodalben.bigbangessentials.economy.gems.wings.WingTrial.register();
        com.pedrodalben.bigbangessentials.economy.gems.wings.BenefitFeed.register();
        com.pedrodalben.bigbangessentials.fabric.sidebar.PortoSidebar.register();

        // Register Fabric-specific events
        com.pedrodalben.bigbangessentials.fabric.listener.FabricEvents.register();

        // Register Server Lifecycle events
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            FabricPlatformProvider.setServer(server);
            BigBangEssentials.GameEvents.onServerStarting(server);
        });

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            BigBangEssentials.GameEvents.onServerStarted(server);
            FabricBank.start(server);
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            com.pedrodalben.bigbangessentials.teleportation.HomeWarmups.stop(server);
            FabricBank.stop(server);
            BigBangEssentials.GameEvents.onServerStopping(server);
            com.pedrodalben.bigbangessentials.teleportation.DirectTeleport.RandomTeleportManager.getInstance().onServerStop();
            com.pedrodalben.bigbangessentials.tablist.TablistEventHandler.onServerStop(server);
            FabricPlatformProvider.setServer(null);
        });

        // Register Command Registration event
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            BigBangEssentials.GameEvents.onRegisterCommands(dispatcher);
            if (environment.includeDedicated) BankCommands.register(dispatcher);
        });
        var vipPhase = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("bigbangessentials", "vip_after_mods");
        CommandRegistrationCallback.EVENT.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE, vipPhase);
        CommandRegistrationCallback.EVENT.register(vipPhase, (dispatcher, registryAccess, environment) -> {
            if (com.pedrodalben.bigbangessentials.util.Platform.isModLoaded("cobblemon"))
                com.pedrodalben.bigbangessentials.vip.VipPokemonCommands.register(dispatcher);
        });
    }
}
