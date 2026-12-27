package com.pedrodalben.bigbangessentials.menu;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import com.pedrodalben.bigbangessentials.commands.teleportation.WarpCommands;
import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.menu.action.ActionContext;
import com.pedrodalben.bigbangessentials.menu.integration.teleportation.TeleportMenuConfig;
import com.pedrodalben.bigbangessentials.menu.integration.teleportation.action.TeleportToWarpMenuAction;
import com.pedrodalben.bigbangessentials.menu.integration.teleportation.provider.GlobalWarpsMenuDataProvider;
import com.pedrodalben.bigbangessentials.menu.model.ActionStatus;
import com.pedrodalben.bigbangessentials.menu.model.MenuClickType;
import com.pedrodalben.bigbangessentials.menu.pagination.MenuDataResult;
import com.pedrodalben.bigbangessentials.menu.pagination.PaginationRequest;
import com.pedrodalben.bigbangessentials.permissions.ExternalPermissionAdapter;
import com.pedrodalben.bigbangessentials.teleportation.TeleportLocation;
import com.pedrodalben.bigbangessentials.teleportation.Warp.WarpManager;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GlobalWarpsVisibilityTest {
    private WarpManager warps;
    private ServerPlayer player;
    private JsonObject config;
    private JsonElement originalTeleportation;

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @BeforeEach void setup() {
        warps = mock(WarpManager.class);
        WarpManager.setInstance(warps);
        player = mock(ServerPlayer.class);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(warps.getWarpNames()).thenReturn(List.of("restrito", "caixas", "barco", "apagado"));
        var location = mock(TeleportLocation.class);
        when(location.getWorldName()).thenReturn("minecraft:overworld");
        when(warps.getWarp(anyString())).thenReturn(location);
        when(warps.getWarp("apagado")).thenReturn(null);
        when(warps.hasWarp(anyString())).thenReturn(true);
        config = ConfigManager.getInstance().getConfig(ConfigManager.MAIN_CONFIG);
        originalTeleportation = config.get("teleportation");
        perWarpPermissions(true);
    }

    @AfterEach void cleanup() {
        if (originalTeleportation == null) config.remove("teleportation");
        else config.add("teleportation", originalTeleportation);
        PermissionAPI.setExternalAdapter(null);
        WarpManager.setInstance(null);
    }

    private void perWarpPermissions(boolean enabled) {
        var tp = originalTeleportation != null && originalTeleportation.isJsonObject()
                ? originalTeleportation.deepCopy().getAsJsonObject() : new JsonObject();
        var settings = tp.has("warpSettings") ? tp.getAsJsonObject("warpSettings") : new JsonObject();
        settings.addProperty("perWarpPermission", enabled);
        tp.add("warpSettings", settings);
        config.add("teleportation", tp);
    }

    private void permissions(String... granted) {
        var allowed = Set.of(granted);
        var adapter = mock(ExternalPermissionAdapter.class);
        when(adapter.hasPermission(any(UUID.class), anyString()))
                .thenAnswer(call -> allowed.contains(call.getArgument(1, String.class)));
        PermissionAPI.setExternalAdapter(adapter);
    }

    private MenuDataResult page(int number, int size) {
        return new GlobalWarpsMenuDataProvider().provide(player, null, new PaginationRequest(number, size))
                .toCompletableFuture().join();
    }

    @Test void chatListHidesRestrictedWarpsEvenWithBasicPermission() throws Exception {
        permissions("bigbangessentials.teleport.warp", "bigbangessentials.teleport.warp.list",
                "bigbangessentials.warps.barco");
        var source = mock(CommandSourceStack.class);
        when(source.getPlayer()).thenReturn(player);
        List<String> messages = new ArrayList<>();
        doAnswer(call -> {
            Supplier<Component> message = call.getArgument(0);
            messages.add(message.get().getString());
            return null;
        }).when(source).sendSuccess(any(), eq(false));

        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        WarpCommands.register(dispatcher);
        try (var menus = mockStatic(TeleportMenuConfig.class)) {
            menus.when(TeleportMenuConfig::isEnabled).thenReturn(false);
            assertEquals(1, dispatcher.execute("warps", source));
        }
        assertEquals(1, messages.size());
        assertTrue(messages.getFirst().contains("barco"));
        assertFalse(messages.getFirst().contains("restrito"));
    }

    @Test void filtersBeforePaginationAndCountsOnlyAccessibleExistingDestinations() {
        permissions("bigbangessentials.teleport.warp", "bigbangessentials.warps.barco", "bigbangessentials.warps.caixas");
        var first = page(1, 1);
        var second = page(2, 1);
        assertEquals(2, first.totalItems());
        assertEquals("barco", first.items().getFirst().get("warp_id"));
        assertEquals("caixas", second.items().getFirst().get("warp_id"));
        assertTrue(page(3, 1).items().isEmpty());
        assertEquals(2, page(3, 1).totalItems());
    }

    @Test void basicPermissionDoesNotBypassIndividualPermissions() {
        permissions("bigbangessentials.teleport.warp");
        assertEquals(0, page(1, 21).totalItems());
        assertTrue(page(1, 21).items().isEmpty());
    }

    @Test void individualPermissionWithoutBasicPermissionCannotExposeDestinations() {
        permissions("bigbangessentials.warps.barco");
        assertEquals(0, page(1, 21).totalItems());
    }

    @Test void wildcardShowsAllExistingDestinations() {
        permissions("bigbangessentials.warps.*");
        assertEquals(List.of("barco", "caixas", "restrito"),
                page(1, 21).items().stream().map(item -> item.get("warp_id")).toList());
        assertEquals(3, page(1, 21).totalItems());
    }

    @Test void disabledIndividualPermissionsPreserveBasicPermissionBehavior() {
        perWarpPermissions(false);
        permissions("bigbangessentials.warp");
        assertEquals(3, page(1, 21).totalItems());
    }

    @Test void noPlayerOrPermissionProducesEmptyMenu() {
        permissions();
        assertEquals(0, page(1, 21).totalItems());
        var result = new GlobalWarpsMenuDataProvider().provide(null, null, new PaginationRequest(1, 21))
                .toCompletableFuture().join();
        assertEquals(0, result.totalItems());
    }

    @Test void reopeningAfterRevocationHidesDestinationAndStaleClickCannotTeleport() {
        permissions("bigbangessentials.teleport.warp", "bigbangessentials.warps.barco");
        assertEquals("barco", page(1, 21).items().getFirst().get("warp_id"));
        permissions("bigbangessentials.teleport.warp");
        assertEquals(0, page(1, 21).totalItems());
        var context = new ActionContext(player, null, null, null, null, MenuClickType.LEFT, null,
                Map.of("warp-name", "barco"));
        var result = new TeleportToWarpMenuAction().executeWithRunner(context, player, Runnable::run)
                .toCompletableFuture().join();
        assertEquals(ActionStatus.FAILED, result.status());
        verify(warps, never()).teleportToWarp(any(), anyString());
    }
}
