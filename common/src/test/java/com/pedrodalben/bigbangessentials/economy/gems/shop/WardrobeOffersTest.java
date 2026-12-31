package com.pedrodalben.bigbangessentials.economy.gems.shop;

import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemOperationFailure;
import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import static org.junit.jupiter.api.Assertions.*;

@Isolated
class WardrobeOffersTest {
    private static final List<String> FLAGS = List.of("bigbangessentials.gems.shop",
        "bigbangessentials.gems.wardrobe", "bigminecraftaddons.wardrobe.preview",
        "bigminecraftaddons.wardrobe.multiplayer");
    private final Map<String,String> saved = new HashMap<>();
    private final GemCatalog wings = GemCatalog.defaults();

    @BeforeEach void setup() {
        Wardrobe.installBagStorage(() -> true);
        saved.put("bigbangessentials.gems.wardrobe.bags", System.setProperty("bigbangessentials.gems.wardrobe.bags","true"));
        for (String key : FLAGS) saved.put(key, System.setProperty(key, "true"));
        saved.put("bigbangessentials.gems.wardrobe.effects", System.setProperty("bigbangessentials.gems.wardrobe.effects","true"));
        saved.put("bigbangessentials.gems.sales", System.clearProperty("bigbangessentials.gems.sales"));
    }

    @AfterEach void restore() {
        Wardrobe.installBagStorage(() -> false);
        saved.forEach((key,value) -> {
            if (value == null) System.clearProperty(key);
            else System.setProperty(key,value);
        });
    }

    @Test void onlyCompleteOptInCanAppendTheApprovedProducts() {
        var catalog = WardrobeOffers.append(wings);
        assertEquals(39,catalog.products().size());
        assertFalse(catalog.products().stream().anyMatch(p -> p.category().equals("head")));
        assertEquals(wings,catalog.storefront());
        for (var entry : Map.of("asas",50,"mochila",25,"effects",20).entrySet()) {
            var items = catalog.products().stream().filter(p -> p.category().equals(entry.getKey())).toList();
            assertEquals(entry.getKey().equals("asas") ? 15 : 12, items.size());
            assertTrue(items.stream().allMatch(p -> p.price() == entry.getValue()));
        }
        for (var flag : FLAGS) {
            System.clearProperty(flag);
            assertSame(wings,WardrobeOffers.append(wings));
            assertFalse(WardrobeOffers.approved(catalog.products().getLast()));
            System.setProperty(flag,"true");
        }
    }

    @Test void missingStorageBlocksOnlyBagsEvenWithAnEarlierQuote() {
        var bag = WardrobeOffers.append(wings).products().stream()
            .filter(p -> p.category().equals("mochila")).findFirst().orElseThrow();
        System.clearProperty("bigbangessentials.gems.wardrobe.bags");
        assertFalse(WardrobeOffers.approved(bag));
        System.setProperty("bigbangessentials.gems.wardrobe.bags","true");
        Wardrobe.installBagStorage(() -> { throw new IllegalStateException("offline"); });
        var remaining = WardrobeOffers.append(wings);
        assertEquals(39,remaining.products().size());
        assertFalse(WardrobeOffers.approved(bag));
        assertTrue(WardrobeOffers.approved(remaining.products().getLast()));
    }

    @Test void previewDoesNotAuthorizeAnEffectOrDebit() {
        var catalog = WardrobeOffers.append(wings);
        var effect = catalog.products().getLast();
        System.clearProperty("bigbangessentials.gems.wardrobe.effects");
        assertEquals(catalog, WardrobeOffers.append(wings));
        var manager = org.mockito.Mockito.mock(GemsManager.class);
        org.mockito.Mockito.when(manager.shopAvailable()).thenReturn(true);
        assertFalse(GemShop.purchaseWearable(manager, UUID.randomUUID(), effect).success());
        org.mockito.Mockito.verify(manager,org.mockito.Mockito.never()).debit(org.mockito.Mockito.any());
    }

    @Test void changedPriceAndGenericPathCannotGrantOwnership() {
        var catalog = WardrobeOffers.append(wings);
        var p = catalog.products().getLast();
        var forged = new GemCatalog.Product(p.id(),p.category(),p.name(),p.icon(),p.description(),1);
        assertFalse(WardrobeOffers.approved(forged));
        var manager = org.mockito.Mockito.mock(GemsManager.class);
        org.mockito.Mockito.when(manager.shopAvailable()).thenReturn(true);
        var buyer = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> GemShop.purchase(manager,buyer,catalog,p));
        assertFalse(GemShop.purchaseWearable(manager,buyer,forged).success());
        org.mockito.Mockito.verify(manager,org.mockito.Mockito.never()).debit(org.mockito.Mockito.any());
    }

    @Test void syntheticBalanceSurvivesReplayAndRestart(@TempDir Path temp) {
        var db = DatabaseManager.getInstance();
        assertFalse(db.isReady());
        assertTrue(db.getConfig() == null || !db.getConfig().isEnabled(), "Requires isolated file storage");
        var buyer = UUID.randomUUID();
        var items = WardrobeOffers.append(wings).products();
        var bag = items.stream().filter(p -> p.category().equals("mochila")).findFirst().orElseThrow();
        var second = items.stream().filter(p -> p.category().equals("effects")).skip(1).findFirst().orElseThrow();
        var effect = items.stream().filter(p -> p.category().equals("effects")).findFirst().orElseThrow();
        var wallet = new GemsManager(temp.toFile());
        try {
            assertTrue(GemShop.event(wallet,buyer,50,"wardrobe:test").success());
            assertTrue(GemShop.purchaseWearable(wallet,buyer,bag).success());
            GemShop.purchaseWearable(wallet,buyer,bag);
            assertEquals(25,wallet.getBalanceView(buyer).totalBalance());
            assertEquals(List.of(bag.id()), wallet.backpackRecoveryVetoes(buyer));
            System.clearProperty("bigbangessentials.gems.wardrobe.bags");
            assertFalse(WardrobeOffers.approved(bag));
            assertEquals(List.of(bag.id()), wallet.paidBackpacks(buyer));
            assertTrue(GemShop.purchaseWearable(wallet,buyer,second).success());
            assertEquals(GemOperationFailure.INSUFFICIENT_AVAILABLE_BALANCE,
                GemShop.purchaseWearable(wallet,buyer,effect).failure());
        } finally { wallet.shutdown(); }
        var reopened = new GemsManager(temp.toFile());
        try {
            assertEquals(5,reopened.getBalanceView(buyer).totalBalance());
            assertEquals(Set.of(second.id(),bag.id()),reopened.entitlements(buyer));
            assertTrue(GemShop.event(reopened,buyer,15,"wardrobe:remaining").success());
            assertTrue(GemShop.purchaseWearable(reopened,buyer,effect).success());
            assertEquals(0,reopened.getBalanceView(buyer).totalBalance());
            assertEquals(Set.of(second.id(),bag.id(),effect.id()),reopened.entitlements(buyer));
        } finally { reopened.shutdown(); }
    }
}
