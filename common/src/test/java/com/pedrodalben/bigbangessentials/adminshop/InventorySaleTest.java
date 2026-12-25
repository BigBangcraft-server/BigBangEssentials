package com.pedrodalben.bigbangessentials.adminshop;

import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.menu.pagination.PaginationRequest;
import com.pedrodalben.bigbangessentials.menu.session.MenuContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import java.math.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class InventorySaleTest {
    private final AdminShopConfig.Product p = new AdminShopConfig.Product();
    InventorySaleTest() {
        p.id = "blocks_1";
        p.itemId = "minecraft:stone";
        p.sellPrice = new BigDecimal("0.11");
    }

    @Test void gymGateHasOneCompatibleInjectionPoint() throws ReflectiveOperationException {
        var type = AdminShopTransactionService.class;
        assertEquals(1, Arrays.stream(type.getDeclaredMethods())
                .filter(m -> m.getName().equals("runSingleTransactionPipeline")).count());
        var method = type.getDeclaredMethod("runSingleTransactionPipeline", net.minecraft.server.level.ServerPlayer.class,
                String.class, AdminShopTransactionService.Operation.class, int.class);
        assertFalse(java.lang.reflect.Modifier.isStatic(method.getModifiers()));
        assertEquals(java.util.concurrent.CompletableFuture.class, method.getReturnType());
    }

    @Test void quotesStaySeparateButShareTheProductQueue() throws ReflectiveOperationException {
        var type = AdminShopTransactionService.class;
        var root = AdminShopTransactionService.getInstance();
        var constructor = type.getDeclaredConstructor(type, InventorySale.Line.class);
        constructor.setAccessible(true);
        var queue = type.getDeclaredField("productQueues");
        var quote = type.getDeclaredField("quote");
        queue.setAccessible(true);
        quote.setAccessible(true);
        var first = new InventorySale.Line("stone", "minecraft:stone", "Stone", 70, 70, 64,
                BigDecimal.ONE, 2, RoundingMode.HALF_UP);
        var second = first.after(64);
        var a = constructor.newInstance(root, first);
        var b = constructor.newInstance(root, second);
        assertSame(queue.get(root), queue.get(a));
        assertSame(queue.get(root), queue.get(b));
        assertNull(quote.get(root));
        assertSame(first, quote.get(a));
        assertSame(second, quote.get(b));
    }

    @Test void excludesIneligibleProducts() {
        p.sellEnabled = false;
        assertNull(InventorySale.offer(p, 3, 0, n -> true));
        p.sellEnabled = true;
        p.command = "give";
        assertNull(InventorySale.offer(p, 3, 0, n -> true));
        p.command = null;
        p.item = new com.google.gson.JsonObject();
        assertNull(InventorySale.offer(p, 3, 0, n -> true));
        p.item = null;
        p.permission = "private";
        assertNull(InventorySale.offer(p, 3, 0, n -> false));
        p.sellPrice = BigDecimal.ZERO;
        assertNull(InventorySale.offer(p, 3, 0, n -> true));
    }

    @Test void capAndRecheckPriceAndQuantity() {
        try (var config = Mockito.mockStatic(ConfigManager.class)) {
            config.when(ConfigManager::getEconomyCurrencyScale).thenReturn(2);
            config.when(ConfigManager::getEconomyRoundingMode).thenReturn(RoundingMode.HALF_UP);
            p.limit = 90;
            var quote = InventorySale.offer(p, 100, 10, n -> true);
            assertEquals(80, quote.count());
            assertEquals(new BigDecimal("8.80"), quote.total());
            assertEquals(quote.after(64), InventorySale.offer(p, 36, 74, n -> true));
            assertNotEquals(quote, InventorySale.offer(p, 99, 10, n -> true));
            assertNull(InventorySale.offer(p, 100, 90, n -> true));
            p.sellPrice = BigDecimal.ONE;
            assertNotEquals(quote, InventorySale.offer(p, 100, 10, n -> true));
        }
    }

    @Test void deselectionIsByProductAndCannotAddUnknownItems() {
        var lines = new ArrayList<InventorySale.Line>();
        int[] counts = {64, 11, 12, 2};
        String[] prices = {"6.40", "0.15", "0.53", "0.60"};
        for (int i = 0; i < counts.length; i++)
            lines.add(new InventorySale.Line("p" + i, "item" + i, "Name", counts[i], counts[i], 64,
                    new BigDecimal(prices[i]), 2, RoundingMode.HALF_UP));
        var full = new InventorySale(lines);
        assertEquals(89, full.count());
        assertEquals(new BigDecimal("418.81"), full.total());
        var partial = full.toggle(full, "p0");
        assertEquals(25, partial.count());
        assertEquals(new BigDecimal("9.21"), partial.total());
        assertEquals(partial, full.toggle(partial, "unknown"));
        assertEquals(full, full.toggle(partial, "p0"));
        assertEquals(11, full.toggle(new InventorySale(List.of()), "p1").count());
    }

    @Test void pagesAreDisjointAndSnapshotIsImmutable() throws Exception {
        var lines = new ArrayList<InventorySale.Line>();
        for (int i=0;i<36;i++) lines.add(new InventorySale.Line("p"+i,"item","Name",1,1,64,BigDecimal.ONE,2,RoundingMode.HALF_UP));
        InventorySale quote = new InventorySale(lines);
        lines.clear();
        assertEquals(36, quote.count());
        var context = new MenuContext(UUID.randomUUID(),"pt_BR",Map.of("quote",quote), Map.of(),"test","test",UUID.randomUUID());
        var provider = new InventorySaleMenu();
        var page = provider.provide(null,context,new PaginationRequest(2,28)).toCompletableFuture().get();
        assertEquals(8,page.items().size());
        assertEquals("p28",((Map<?,?>)page.items().getFirst()).get("product"));
        assertEquals(36,page.totalItems());
    }

    @Test void roundingIsPerTransactionAndFrozenAtReview() {
        var line = new InventorySale.Line("p","item","Name",65,65,64,new BigDecimal("0.125"),2,RoundingMode.HALF_UP);
        assertEquals(new BigDecimal("8.13"),line.total());
        assertEquals(line.amount(64).add(line.after(64).total()),line.total());
        assertNotEquals(line, new InventorySale.Line("p","item","Name",65,65,64,line.unit(),2,RoundingMode.DOWN));
    }

    @Test void upgradePreservesBalanceTitleAndOnlyBacksUpOnce(@TempDir Path dir) throws Exception {
        String path = "/default-config/bigbangessentials/menus/adminshop_root_menu.yml";
        try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(in);
            String template = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            String legacy = template.substring(0,template.indexOf("      inventory:")) + template.substring(template.indexOf("      close:"));
            legacy = legacy.replace("{context:store_title}", "Saldo: {bigbangessentials_balance} coins • {context:store_title}");
            Path target = Files.writeString(dir.resolve("root.yml"),legacy);
            AdminShopMenu.upgradeRoot(target);
            AdminShopMenu.upgradeRoot(target);
            assertTrue(Files.readString(target).contains("Vender tudo"));
            assertTrue(Files.readString(target).contains("Saldo: {bigbangessentials_balance}"));
            try (var files = Files.list(dir)) {
                var backups = files.filter(file -> !file.equals(target)).toList();
                assertEquals(1,backups.size());
                assertEquals(legacy, Files.readString(backups.getFirst()));
            }
        }
    }

    @Test void preservesCustomMenus(@TempDir Path dir) throws Exception {
        Path target = Files.writeString(dir.resolve("root.yml"),"custom");
        AdminShopMenu.upgradeRoot(target);
        assertEquals("custom",Files.readString(target));
    }
}
