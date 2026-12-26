package com.pedrodalben.bigbangessentials.economy.gems;

import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.economy.gems.api.*;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import com.pedrodalben.bigbangessentials.economy.gems.persistence.*;
import com.pedrodalben.bigbangessentials.economy.gems.shop.*;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.mockito.Mockito;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@Isolated
class GemShopTest {
    private static final String SALES = "bigbangessentials.gems.sales";
    private String previous;
    @org.junit.jupiter.api.BeforeEach void enableSandbox() {
        previous = System.setProperty(SALES, "true");
    }
    @org.junit.jupiter.api.AfterEach void restoreSales() {
        if (previous == null) System.clearProperty(SALES);
        else System.setProperty(SALES, previous);
    }

    @TempDir Path temp;
    private final UUID player = UUID.randomUUID();
    private final GemCatalog catalog = GemCatalog.defaults();
    private final GemCatalog.Product wing = catalog.products().getFirst();

    @BeforeEach void legacyMode() {
        var db = DatabaseManager.getInstance();
        if (!db.isReady() && db.getConfig() != null) db.getConfig().enabled = false;
    }

    @Test void inGameShopCanOpenWithoutExternalCredits() {
        var manager = new GemsManager(temp.toFile());
        String previousShop = System.getProperty("bigbangessentials.gems.shop");
        try {
            System.clearProperty(SALES);
            System.setProperty("bigbangessentials.gems.shop", "true");
            assertTrue(GemsApi.salesEnabled());
            assertFalse(GemsApi.externalSalesEnabled());
            assertEquals(GemOperationFailure.DISABLED, manager.credit(new GemCreditRequest(player, 50,
                "webstore", "sandbox_offer", null, "test:no-web", "closed", Map.of())).failure());
            assertTrue(GemShop.event(manager, player, 50, "shop-only:1").success());
            assertTrue(GemShop.purchase(manager, player, catalog, wing).success());
            assertEquals(Set.of("wing_01"), manager.entitlements(player));
            assertEquals(0, manager.getBalanceView(player).totalBalance());
        } finally {
            if (previousShop == null) System.clearProperty("bigbangessentials.gems.shop");
            else System.setProperty("bigbangessentials.gems.shop", previousShop);
            manager.shutdown();
        }
    }

    @Test void closingSalesRetainsReceiptsAndBlocksNewOrders() {
        var manager = new GemsManager(temp.toFile());
        try {
            assertTrue(GemShop.event(manager, player, 100, "lab:1").success());
            assertTrue(GemShop.purchase(manager, player, catalog, wing).success());
            System.clearProperty(SALES);
            assertFalse(GemsApi.salesEnabled());
            assertEquals(GemOperationFailure.DISABLED,
                GemShop.purchase(manager, player, catalog, catalog.products().get(1)).failure());
            assertEquals(GemOperationFailure.DISABLED, manager.credit(new GemCreditRequest(player, 50,
                "webstore", "sandbox_offer", null, "test:closed", "closed", Map.of())).failure());
            assertEquals(50, manager.getBalanceView(player).availableBalance());
            assertEquals(Set.of("wing_01"), manager.entitlements(player));
        } finally { manager.shutdown(); }
    }

    @Test void catalogAndStaleQuote() throws Exception {
        var file = temp.resolve("catalog.json");
        assertEquals(catalog, GemCatalog.read(file, icon -> true));
        assertEquals(15, catalog.products().size());
        assertTrue(catalog.products().stream().allMatch(p -> p.price() == 50 && GemsApi.isWing(p.id())));
        assertThrows(IllegalArgumentException.class, () -> GemCatalog.read(file, icon -> false));
        var json = Files.readString(file);
        for (String invalid : List.of("{}", "{", json.replace("wing_02", "wing_01"),
                json.replace("wing_01", "wing_16"), json.replace("50", "0"), json.replace("50", "0.5"))) {
            Files.writeString(file, invalid);
            assertThrows(RuntimeException.class, () -> GemCatalog.read(file, icon -> true));
            assertEquals(invalid, Files.readString(file));
        }
        Files.writeString(file, json.replace("50", "51"));
        var updated = GemCatalog.read(file, icon -> true);
        GemsManager manager = Mockito.mock(GemsManager.class);
        Mockito.when(manager.shopAvailable()).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> GemShop.purchase(manager, player, updated, wing));
    }

    private void race(GemsManager manager) throws Exception {
        assertFalse(GemShop.purchase(manager, player, catalog, wing).success());
        assertEquals(Set.of(), manager.entitlements(player));
        var credit = GemShop.event(manager, player, 100, "festa:1");
        assertTrue(credit.success(), credit::toString);
        assertEquals(credit.transactionId(), GemShop.event(manager, player, 100, "festa:1").transactionId());
        assertFalse(GemShop.event(manager, UUID.randomUUID(), 100, "festa:1").success());
        assertFalse(GemShop.event(manager, player, 99, "festa:1").success());
        assertFalse(GemShop.event(manager, player, -1, "invalid").success());
        assertFalse(GemShop.event(manager, player, Long.MAX_VALUE, "overflow").success());
        try (var pool = Executors.newFixedThreadPool(6)) {
            var calls = IntStream.range(0, 20).mapToObj(i ->
                pool.submit(() -> GemShop.purchase(manager, player, catalog, wing))).toList();
            Set<UUID> receipts = new HashSet<>();
            for (var call : calls) {
                var result = call.get(15, TimeUnit.SECONDS);
                assertTrue(result.success(), result::toString);
                receipts.add(result.transactionId());
            }
            assertEquals(1, receipts.size());
        }
        assertEquals(50, manager.getBalanceView(player).availableBalance());
        assertEquals(Set.of("wing_01"), manager.entitlements(player));
        assertTrue(manager.entitlements(UUID.randomUUID()).isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> manager.entitlements(player).clear());
    }

    @Test void jsonRestartAndDuplicate() throws Exception {
        var manager = new GemsManager(temp.toFile());
        try { race(manager); } finally { manager.shutdown(); }
        var restart = new GemsManager(temp.toFile());
        try {
            assertEquals(Set.of("wing_01"), restart.entitlements(player));
            assertTrue(GemShop.purchase(restart, player, catalog, wing).success());
            assertEquals(50, restart.getBalanceView(player).totalBalance());
        } finally { restart.shutdown(); }
    }

    @Test void heldBalanceAndApi() {
        var manager = new GemsManager(temp.toFile());
        try (var service = Mockito.mockStatic(GemsManager.class)) {
            service.when(GemsManager::getInstance).thenReturn(manager);
            assertTrue(GemShop.event(manager, player, 100, "final:1").success());
            assertTrue(manager.reserve(new GemReservationRequest(player, 51, "test", "held", "hold",
                null, java.time.Duration.ofMinutes(5), Map.of())).success());
            assertFalse(GemShop.purchase(manager, player, catalog, wing).success());
            assertFalse(GemsApi.ownsWing(player, "wing_01"));
            assertTrue(GemShop.event(manager, player, 1, "final:2").success());
            assertTrue(GemShop.purchase(manager, player, catalog, wing).success());
            assertEquals(0, manager.getBalanceView(player).availableBalance());
            assertEquals(1, GemsApi.version());
            assertTrue(GemsApi.ownsWing(player, "wing_01"));
            assertFalse(GemsApi.ownsWing(player, "wing_16"));
            assertEquals(Set.of("wing_01"), GemsApi.wings(player));
            assertFalse(GemsApi.ownsWing(UUID.randomUUID(), "wing_01"));
        } finally { manager.shutdown(); }
    }

    @Test void crashAfterDebitBeforeAudit() {
        var manager = new GemsManager(temp.toFile());
        try {
            GemsPersistence.activeFailpoint = GemsPersistenceFailpoint.BEFORE_WRITE_TEMP;
            assertFalse(GemShop.event(manager, player, 50, "retry").success());
            GemsPersistence.activeFailpoint = null;
            assertTrue(GemShop.event(manager, player, 50, "retry").success());
            GemsPersistence.activeFailpoint = GemsPersistenceFailpoint.BEFORE_APPEND_LEDGER;
            assertFalse(GemShop.purchase(manager, player, catalog, wing).success());
        } finally {
            GemsPersistence.activeFailpoint = null;
            manager.shutdown();
        }
        var restart = new GemsManager(temp.toFile());
        try {
            assertEquals(Set.of("wing_01"), restart.entitlements(player));
            assertTrue(GemShop.purchase(restart, player, catalog, wing).success());
            assertEquals(0, restart.getBalanceView(player).totalBalance());
            assertEquals(2, restart.getHistory(player, 1, 10).size());
        } finally { restart.shutdown(); }
    }

    @Test void sandboxLostAckAndRestart() throws Exception {
        String json = Files.readString(Path.of("src/test/resources/gems/sandbox-line.json"));
        var line = new com.google.gson.Gson().fromJson(json, GemDelivery.Line.class);
        class Store implements GemDelivery.SandboxStore {
            GemDelivery.Line verified;
            GemDelivery.Receipt receipt;
            String reason;
            public GemDelivery.Line verifiedLine(UUID id) { return verified; }
            public void acknowledge(GemDelivery.Receipt value) {
                if (receipt == null) {
                    receipt = value;
                    throw new IllegalStateException("lost ACK");
                }
                assertEquals(receipt, value);
            }
            public void hold(UUID id, String code) { reason = code; }
        }
        var store = new Store();
        var mapping = Map.of("sandbox_fixture", 7L);
        var manager = new GemsManager(temp.toFile());
        try {
            var delivery = new GemDelivery(manager, store, mapping);
            delivery.deliver(line.lineId());
            assertEquals("unverified_line", store.reason);
            assertEquals(0, manager.getBalanceView(line.recipient()).totalBalance());
            store.verified = line;
            assertThrows(IllegalStateException.class, () -> delivery.deliver(line.lineId()));
            assertEquals(7, manager.getBalanceView(line.recipient()).totalBalance());
        } finally { manager.shutdown(); }
        var restart = new GemsManager(temp.toFile());
        try {
            var delivery = new GemDelivery(restart, store, mapping);
            delivery.deliver(line.lineId());
            assertEquals(7, restart.getBalanceView(line.recipient()).totalBalance());
            assertEquals(1, restart.getHistory(line.recipient(), 1, 10).size());
            store.verified = new GemDelivery.Line(line.lineId(), player, line.sku(), line.server(), 1);
            delivery.deliver(line.lineId());
            assertEquals("IDEMPOTENCY_CONFLICT", store.reason);
            assertEquals(0, restart.getBalanceView(player).totalBalance());
        } finally { restart.shutdown(); }
    }

    private void twoConfirmations(GemsManager manager, UUID buyer) throws Exception {
        var gate = new CyclicBarrier(2);
        var keys = List.of("confirm:one", "confirm:two");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var requests = keys.stream().map(key -> executor.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return GemShop.purchase(manager, buyer, catalog, wing, key);
            })).toList();
            var a = requests.get(0).get(15, TimeUnit.SECONDS);
            var b = requests.get(1).get(15, TimeUnit.SECONDS);
            assertNotEquals(a.success(), b.success());
            assertEquals(GemOperationFailure.IDEMPOTENCY_CONFLICT, (a.success() ? b : a).failure());
        }
        verifyReceipt(manager, buyer);
    }

    private void verifyReceipt(GemsManager manager, UUID buyer) {
        var ledger = manager.getHistory(buyer, 1, 10);
        var debits = ledger.stream().filter(t -> t.balanceBefore() > t.balanceAfter()).toList();
        assertEquals(1, debits.size());
        var debit = debits.getFirst();
        assertEquals("wing_01", debit.purpose());
        assertEquals(50, debit.amount());
        assertEquals(50, debit.balanceBefore());
        assertEquals(0, debit.balanceAfter());
        assertTrue(Set.of("confirm:one", "confirm:two").contains(debit.externalReference()));
        var retry = GemShop.purchase(manager, buyer, catalog, wing, debit.externalReference());
        assertTrue(retry.success(), retry::toString);
        assertEquals(debit.transactionId(), retry.transactionId());
        assertEquals(Set.of("wing_01"), manager.entitlements(buyer));
        assertEquals(0, manager.getBalanceView(buyer).totalBalance());
        assertEquals(0, manager.getBalanceView(buyer).heldBalance());
        assertTrue(manager.getActiveReservations(buyer).isEmpty());
        assertEquals(2, manager.getHistory(buyer, 1, 10).size());
    }

    @Test void exactBalanceDifferentConfirmationsAfterCrash() throws Exception {
        for (var crash : List.of(GemsPersistenceFailpoint.BEFORE_ATOMIC_MOVE,
                                  GemsPersistenceFailpoint.AFTER_ATOMIC_MOVE)) {
            Path dir = temp.resolve(crash.name());
            Path restart = Files.createDirectories(dir.resolve("restart"));
            var manager = new GemsManager(dir.toFile());
            try {
                assertTrue(GemShop.event(manager, player, 50, "seed").success());
                GemsPersistence.activeFailpoint = crash;
                assertFalse(GemShop.purchase(manager, player, catalog, wing, "confirm:one").success());
                // Snapshot only durable files before shutdown can flush its in-memory copy.
                for (String file : List.of("gems.json", "gems_state.json", "gems_transactions.jsonl"))
                    Files.copy(dir.resolve(file), restart.resolve(file));
            } finally {
                GemsPersistence.activeFailpoint = null;
                manager.shutdown();
            }
            var recovered = new GemsManager(restart.toFile());
            try {
                if (crash == GemsPersistenceFailpoint.BEFORE_ATOMIC_MOVE) {
                    assertEquals(50, recovered.getBalanceView(player).availableBalance());
                    assertTrue(recovered.entitlements(player).isEmpty());
                } else verifyReceipt(recovered, player);
                twoConfirmations(recovered, player);
            } finally { recovered.shutdown(); }
        }
    }

    @Test void sqliteRollbackAndReplay() throws Exception {
        var db = DatabaseManager.getInstance();
        var file = temp.resolve("database.json");
        Files.writeString(file, "{\"type\":\"SQLITE\",\"sqlite\":{\"file\":\"" + temp.resolve("shop.db") + "\"}}");
        try (var paths = Mockito.mockStatic(ResourceUtil.class, Mockito.CALLS_REAL_METHODS)) {
            paths.when(() -> ResourceUtil.getConfigFile("database.json")).thenReturn(file.toFile());
            db.initialize();
            assertTrue(db.isReady());
            var manager = new GemsManager(temp.toFile());
            try {
                race(manager);
                UUID exact = UUID.randomUUID();
                assertTrue(GemShop.event(manager, exact, 50, "exact").success());
                Files.writeString(temp.resolve("gems.json"), "{");
                var invalid = new GemsManager(temp.toFile());
                try {
                    assertFalse(invalid.shopAvailable());
                    assertFalse(GemShop.event(invalid, player, 1, "invalid").success());
                } finally { invalid.shutdown(); }
                db.getExecutor().transaction(c -> {
                    try (var s = c.createStatement()) {
                        s.execute("CREATE TRIGGER fail_delivery BEFORE UPDATE ON bbe_gem_operations "
                            + "WHEN NEW.status='COMPLETED' BEGIN SELECT RAISE(ABORT, 'test'); END");
                    }
                    return null;
                }).join();
                assertThrows(CompletionException.class, () ->
                    GemShop.purchase(manager, player, catalog, catalog.products().get(1)));
                assertThrows(CompletionException.class, () ->
                    GemShop.purchase(manager, exact, catalog, wing, "confirm:one"));
                assertEquals(50, manager.getBalanceView(player).totalBalance());
                assertEquals(Set.of("wing_01"), manager.entitlements(player));
                db.shutdown();
                assertFalse(manager.shopAvailable());
                db.initialize();
                assertEquals(50, manager.getBalanceView(exact).availableBalance());
                assertTrue(manager.entitlements(exact).isEmpty());
                db.getExecutor().transaction(c -> {
                    try (var s = c.createStatement()) { s.execute("DROP TRIGGER fail_delivery"); }
                    return null;
                }).join();
                twoConfirmations(manager, exact);
                db.shutdown();
                db.initialize();
                verifyReceipt(manager, exact);
                assertEquals(Set.of("wing_01"), manager.entitlements(player));
                assertEquals(50, manager.getBalanceView(player).totalBalance());
            } finally { manager.shutdown(); }
        } finally {
            db.shutdown();
            // Restore the JSON mode used by the isolated wallet tests.
            if (db.getConfig() != null) db.getConfig().enabled = false;
        }
    }
}
