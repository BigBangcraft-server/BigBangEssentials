package com.pedrodalben.bigbangessentials.adminshop;

import com.mojang.brigadier.CommandDispatcher;
import com.pedrodalben.bigbangessentials.adminshop.catalog.AdminShopCatalogLoader;
import com.pedrodalben.bigbangessentials.adminshop.catalog.BasicMoneyShop;
import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.menu.MenuSystem;
import com.pedrodalben.bigbangessentials.menu.api.MenuService;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import net.minecraft.SharedConstants;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BasicMoneyShopTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void replacesLegacyOffersAndAppliesDailyCapsOnlyToFarmSales() {
        try (var profile = mockStatic(BasicMoneyShop.class, CALLS_REAL_METHODS);
             var settings = mockStatic(ConfigManager.class)) {
            profile.when(BasicMoneyShop::enabled).thenReturn(true);
            settings.when(ConfigManager::getEconomyCurrencyScale).thenReturn(2);
            settings.when(ConfigManager::getEconomyRoundingMode).thenReturn(RoundingMode.HALF_UP);
            var catalog = AdminShopCatalogLoader.load();
            assertNull(catalog.product("enchanting_1"));
            var config = AdminShopConfig.load();
            assertTrue(config.basicMoney);
            assertEquals(8, config.categoriesByStore("money").size());
            assertEquals(58, config.products("money").size());
            var ids = new HashSet<String>();
            assertFalse(AdminShopValidationReport.validate(config).hasErrors());
            assertEquals(42, config.products("money").stream().filter(p -> p.buyEnabled).count());
            assertEquals(21, config.products("money").stream().filter(p -> p.sellEnabled).count());
            assertEquals(14, config.products("money").stream().filter(p -> p.dailySellLimit > 0).count());
            var total = BigDecimal.ZERO;
            for (var p : config.products("money")) {
                assertEquals(-1, p.limit);
                assertTrue(ids.add(p.itemId));
                assertTrue(p.id.startsWith("bmc_"));
                assertFalse(p.isCommand());
                assertNull(p.item);
                assertNull(p.dynamic);
                assertEquals(p.buyEnabled, p.buyPrice != null);
                assertEquals(p.sellEnabled, p.sellPrice != null);
                if (p.buyEnabled) assertTrue(p.buyPrice.signum() > 0);
                if (p.buyEnabled && p.sellEnabled) assertTrue(p.buyPrice.compareTo(p.sellPrice) > 0);
                if (p.itemId.startsWith("minecraft:")) assertFalse(p.stack(1).isEmpty(), p.itemId);
                var quote = InventorySale.offer(p, 2048, 0, n -> true);
                if (!p.sellEnabled) assertNull(quote);
                else if (p.dailySellLimit < 0) {
                    assertEquals(2048, InventorySale.offer(p, 2048, 99999, n -> true).count());
                } else {
                    assertEquals(p.dailySellLimit, quote.count());
                    assertEquals(1, InventorySale.offer(p, 64, p.dailySellLimit - 1, n -> true).count());
                    assertNull(InventorySale.offer(p, 1, p.dailySellLimit, n -> true));
                    total = total.add(quote.total());
                }
            }
            assertEquals(new BigDecimal("1606.40"), total);
        }
    }

    @Test void legacyIdsFailInBothOperationsBeforeSettlement() throws Exception {
        try (var profile = mockStatic(BasicMoneyShop.class, CALLS_REAL_METHODS)) {
            profile.when(BasicMoneyShop::enabled).thenReturn(true);
            var manager = AdminShopManager.getInstance();
            var field = AdminShopManager.class.getDeclaredField("config");
            field.setAccessible(true);
            var previous = manager.config();
            try {
                field.set(manager, AdminShopConfig.load());
                assertTrue(manager.config().basicMoney);
                var player = mock(ServerPlayer.class);
                for (var id : List.of("music_1", "enchanting_1", "spawners_1", "spawneggs_1",
                        "others_1", "z_everythingelse_1", "ruinas_cobblemon_ultra_ball")) {
                    for (var op : AdminShopTransactionService.Operation.values()) {
                        var result = AdminShopTransactionService.getInstance().executeAsync(player, id, op, 64).join();
                        assertFalse(result.success());
                        assertTrue(result.message().contains("não encontrado"), result.message());
                    }
                }
            } finally { field.set(manager, previous); }
        }
    }

    @Test void aliasesReachSameShopAndReviewWithMoneyPermission() throws Exception {
        var source = mock(CommandSourceStack.class);
        var player = mock(ServerPlayer.class);
        var uuid = UUID.randomUUID();
        when(player.getUUID()).thenReturn(uuid);
        when(source.getPlayer()).thenReturn(player);
        when(source.getPlayerOrException()).thenReturn(player);
        var inventory = new Inventory(player);
        inventory.items.set(0, new ItemStack(Items.BONE, 8));
        inventory.items.set(1, new ItemStack(Items.OAK_FENCE, 3));
        inventory.items.set(2, new ItemStack(Items.ENCHANTED_BOOK));
        inventory.items.set(3, new ItemStack(Items.GLASS, 4));
        inventory.items.set(4, new ItemStack(Items.OAK_LOG, 2));
        when(player.getInventory()).thenReturn(inventory);
        var system = mock(MenuSystem.class);
        var menus = mock(MenuService.class, RETURNS_DEEP_STUBS);
        when(system.getMenuService()).thenReturn(menus);
        when(menus.getMenu("adminshop_review")).thenReturn(java.util.Optional.empty());
        var real = AdminShopManager.getInstance();
        var field = AdminShopManager.class.getDeclaredField("config");
        field.setAccessible(true);
        var previous = real.config();
        try (var profile = mockStatic(BasicMoneyShop.class, CALLS_REAL_METHODS);
             var permissions = mockStatic(PermissionAPI.class);
             var systems = mockStatic(MenuSystem.class);
             var settings = mockStatic(ConfigManager.class)) {
            systems.when(MenuSystem::getInstance).thenReturn(system);
            settings.when(ConfigManager::getEconomyCurrencyScale).thenReturn(2);
            settings.when(ConfigManager::getEconomyRoundingMode).thenReturn(RoundingMode.HALF_UP);
            profile.when(BasicMoneyShop::enabled).thenReturn(true);
            field.set(real, AdminShopConfig.load());
            real.state.sales.put(uuid + ":bmc_bone", DailySales.at(System.currentTimeMillis()).withUnits(765));
            var dispatcher = new CommandDispatcher<CommandSourceStack>();
            AdminShopCommand.register(dispatcher);
            assertThrows(com.mojang.brigadier.exceptions.CommandSyntaxException.class,
                    () -> dispatcher.execute("shopping", source));
            permissions.when(() -> PermissionAPI.hasPermission(uuid, "bigbangessentials.adminshop.money")).thenReturn(true);
            for (var alias : List.of("shop", "shopping", "sellall", "vender tudo"))
                assertEquals(1, dispatcher.execute(alias, source), alias);
            verify(menus, times(2)).openMenu(eq(player), eq("adminshop_root_menu"),
                    argThat(ctx -> "money".equals(ctx.values().get("store_id"))));
            verify(menus, times(2)).openMenuFromBack(eq(player), eq("adminshop_review"), eq("main"), eq(1),
                    argThat(ctx -> Integer.valueOf(3).equals(ctx.values().get("amount"))), any());
            assertEquals(3, inventory.items.get(1).getCount());
            assertEquals(1, inventory.items.get(2).getCount());
        } finally {
            real.state.sales.remove(uuid + ":bmc_bone");
            field.set(real, previous);
        }
    }

    @Test void serverRulesReplaceDefaultsWithoutReopeningLegacyProducts(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        var rules = dir.resolve("bigmon-daily-sales.json");
        try (var profile = mockStatic(BasicMoneyShop.class, CALLS_REAL_METHODS);
             var resources = mockStatic(ResourceUtil.class, CALLS_REAL_METHODS)) {
            profile.when(BasicMoneyShop::enabled).thenReturn(true);
            resources.when(() -> ResourceUtil.getConfigPath("bigmon-daily-sales.json")).thenReturn(rules);
            java.nio.file.Files.writeString(rules, "{\"bmc_bone\":13}");
            var config = AdminShopConfig.load();
            assertEquals(13, config.product("bmc_bone").dailySellLimit);
            assertEquals(-1, config.product("bmc_copper_ingot").dailySellLimit);
            java.nio.file.Files.writeString(rules, "{\"bmc_bone\":0}");
            var invalid = AdminShopConfig.load();
            assertTrue(invalid.products("money").isEmpty());
            assertNull(invalid.product("music_1"));
        }
    }
}
