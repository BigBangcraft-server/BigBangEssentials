package com.pedrodalben.bigbangessentials.economy.gems.shop;

import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import com.pedrodalben.bigbangessentials.economy.gems.persistence.*;
import org.mockito.Mockito;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.parallel.Isolated
class StoreOffersTest {
    @Test void pausedAndInvalidOffersAreDifferentFromGameRules() {
        var row = java.util.List.of("combo_vale", "Vale", "0", "Fora da rotação atual",
            "Pessoal", "Tentativas ×3", "Limites", "30 min", "Shiny ×5");
        assertEquals("Resgates pausados pelo servidor", new StoreOffers.Boost(row,30,false).blocker());
        assertEquals("Preço não configurado", new StoreOffers.Boost(row,0,true).blocker());
        var combo = new StoreOffers.Boost(row,30,true);
        assertEquals(row.get(3), combo.blocker());
        assertTrue(java.util.Arrays.asList(combo.lines()).containsAll(java.util.List.of(row.get(5),row.get(8))));
    }

    @Test void incompleteBridgeCannotAdvertiseAPartialCombo() {
        var row = List.of("combo_vale", "Vale", "0", "", "Pessoal", "Tentativas ×3", "Limites", "30 min");
        assertFalse(StoreOffers.displayable(row));
        var single = new ArrayList<>(row);
        single.set(0, "vale");
        assertTrue(StoreOffers.displayable(single));
        single.set(2, "inválido");
        assertFalse(StoreOffers.displayable(single));
        assertFalse(StoreOffers.displayable(List.of()));
    }

    @TempDir Path temp;
    @Test void bundledPreviewIsClosed() throws Exception {
        for (String file:List.of("packages.properties","safari.properties")) {
            try(var in=getClass().getResourceAsStream("/default-config/bigbangessentials/gem-shop/"+file)) {
                Files.copy(Objects.requireNonNull(in),temp.resolve(file));
            }
        }
        var config=StoreOffers.read(temp.resolve("safari.properties"),temp.resolve("packages.properties"));
        assertFalse(config.enabled());
        assertFalse(config.checkout());
        assertEquals(List.of(17,17,30),List.of(config.regional(),config.shiny(),config.combo()));
        assertEquals(List.of(50,110,240,520,1100),config.packs().stream().map(StoreOffers.Pack::gems).toList());
    }

    @Test void configAndQuotes() throws Exception {
        var a=temp.resolve("boosts");
        var b=temp.resolve("packages");
        assertEquals(0,StoreOffers.read(a,b).regional());
        Files.writeString(a,"enabled=true\nregional=17\nshiny=17\ncombo=30\n");
        Files.writeString(b,"enabled=false\napproved=false\np1=50,990\np2=110,1990\np3=240,3990\np4=520,7990\np5=1100,14990");
        var config=StoreOffers.read(a,b);
        assertFalse(config.checkout());
        assertEquals("R$ 149,90",config.packs().getLast().price());
        assertEquals(17,config.cost("shiny"));
        assertEquals(30,config.cost("combo_vale"));
        var quote=new StoreOffers.Boost(List.of("vale","Vale","0",""),17,true);
        Files.writeString(a,"enabled=true\nregional=18\ncombo=-1\n");
        var changed=StoreOffers.read(a,b);
        assertEquals(0,changed.combo());
        assertFalse(StoreOffers.purchase(UUID.randomUUID(),quote,changed).join());
    }
    @Test void durableReceiptNeverUnlocksPermanentItems() {
        String flag="bigbangessentials.gems.shop";
        var old=System.setProperty(flag,"true");
        var player=UUID.randomUUID();
        var receipt=UUID.randomUUID();
        var manager=new GemsManager(temp.toFile());
        try {
            assertFalse(GemShop.debitBoost(manager,player,"shiny",UUID.randomUUID(),17));
            assertTrue(GemShop.event(manager,player,50,"boost:test").success());
            assertTrue(GemShop.debitBoost(manager,player,"combo_vale",receipt,30));
            assertTrue(GemShop.debitBoost(manager,player,"combo_vale",receipt,30));
            assertTrue(manager.entitlements(player).isEmpty());
            manager.shutdown();
            manager=new GemsManager(temp.toFile());
            assertEquals(20,manager.getBalanceView(player).availableBalance());
            assertTrue(manager.safariPaid(player,"combo_vale",receipt,30));
            assertFalse(manager.safariPaid(player,"combo_vale",receipt,17));
            assertFalse(manager.safariPaid(player,"shiny",receipt,30));
        } finally {
            manager.shutdown();
            if(old==null) System.clearProperty(flag); else System.setProperty(flag,old);
        }
    }

    @Test void sqlReceiptAndRollback() throws Exception {
        var db=DatabaseManager.getInstance();
        var path=temp.resolve("database.json");
        Files.writeString(path,"""
            {"type":"SQLITE","sqlite":{"file":"%s"}}
            """.formatted(temp.resolve("wallet.db")));
        try (var paths=Mockito.mockStatic(ResourceUtil.class,Mockito.CALLS_REAL_METHODS)) {
            paths.when(() -> ResourceUtil.getConfigFile("database.json")).thenReturn(path.toFile());
            db.initialize();
            assertTrue(db.isReady());
            durableReceiptNeverUnlocksPermanentItems();
            String flag="bigbangessentials.gems.shop";
            var old=System.setProperty(flag,"true");
            var manager=new GemsManager(temp.toFile());
            var player=UUID.randomUUID();
            var receipt=UUID.randomUUID();
            try {
                assertTrue(GemShop.event(manager,player,30,"test:rollback").success());
                db.getExecutor().transaction(c -> {
                    try(var st=c.createStatement()) {
                        st.execute("CREATE TRIGGER abort_sale BEFORE UPDATE ON bbe_gem_operations "
                            +"WHEN NEW.status='COMPLETED' BEGIN SELECT RAISE(ABORT,'rollback'); END");
                    }
                    return null;
                }).join();
                assertThrows(java.util.concurrent.CompletionException.class,
                    () -> GemShop.debitBoost(manager,player,"combo_vale",receipt,30));
                assertFalse(manager.safariPaid(player,"combo_vale",receipt,30));
                assertEquals(30,manager.getBalanceView(player).availableBalance());
            } finally {
                manager.shutdown();
                if(old==null) System.clearProperty(flag); else System.setProperty(flag,old);
            }
        } finally {
            db.shutdown();
            if(db.getConfig()!=null) db.getConfig().enabled=false;
        }
    }

    @Test void uncertainJsonWriteRequiresDurableRead() throws Exception {
        var flag="bigbangessentials.gems.shop";
        var old=System.setProperty(flag,"true");
        try {
            for(var point:List.of(GemsPersistenceFailpoint.BEFORE_ATOMIC_MOVE,GemsPersistenceFailpoint.AFTER_ATOMIC_MOVE)) {
                var dir=Files.createDirectories(temp.resolve(point.name()));
                var player=UUID.randomUUID();
                var receipt=UUID.randomUUID();
                var wallet=new GemsManager(dir.toFile());
                try {
                    assertTrue(GemShop.event(wallet,player,30,"test:crash").success());
                    GemsPersistence.activeFailpoint=point;
                    assertThrows(IllegalStateException.class,()->GemShop.debitBoost(wallet,player,"combo_vale",receipt,30));
                    assertThrows(IllegalStateException.class,()->wallet.safariPaid(player,"combo_vale",receipt,30));
                } finally {
                    GemsPersistence.activeFailpoint=null;
                    wallet.shutdown();
                }
                var recovered=new GemsManager(dir.toFile());
                try {
                    boolean paid=point==GemsPersistenceFailpoint.AFTER_ATOMIC_MOVE;
                    assertEquals(paid,recovered.safariPaid(player,"combo_vale",receipt,30));
                    assertEquals(paid ? 0 : 30,recovered.getBalanceView(player).availableBalance());
                } finally { recovered.shutdown(); }
            }
        } finally {
            if(old==null) System.clearProperty(flag); else System.setProperty(flag,old);
        }
    }
}
