package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.economy.gems.config.GemConfig;
import com.pedrodalben.bigbangessentials.economy.gems.service.DatabaseGemsService;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import static org.junit.jupiter.api.Assertions.*;

class GemPixSqlTest {
    @TempDir Path temp;
    @Test void mockCases() throws Exception { new Smoke(temp.toString()).run(); }

    @Test void realWalletRollbackAndReplay() throws Exception {
        var config=temp.resolve("database.json");
        var dir=Files.createDirectory(temp.resolve("gem-pix-lab-temp"));
        var file=dir.resolve("wallet.db");
        Files.writeString(config,"""
            {"enabled":true,"required":true,"type":"SQLITE","sqlite":{"file":"%s"}}
            """.formatted(file));
        var manager=DatabaseManager.getInstance();
        manager.shutdown();
        try (var mocked=Mockito.mockStatic(ResourceUtil.class)) {
            mocked.when(()->ResourceUtil.getConfigFile("database.json")).thenReturn(config.toFile());
            manager.initialize();
            assertTrue(manager.isReady());
            assertTrue(Files.isRegularFile(file));
            assertFalse(GemPixMenu.available());
            assertThrows(SecurityException.class,()->GemPixLab.requireLab(manager,temp));
            GemPixLab.requireLab(manager,dir);
            GemConfig gems=new GemConfig();
            gems.balances.startingBalance=0;
            gems.balances.maxBalance=100000;
            var service=new DatabaseGemsService(manager,gems);
            var wallet=GemPixMenu.wallet(service);
            var mock=new Smoke(temp.toString());
            mock.timeout=false;
            var provider=new Orders(mock,"123",new byte[32]);
            var owner=UUID.randomUUID();
            var id=UUID.randomUUID();
            var clock=Clock.fixed(Instant.ofEpochSecond(1800000000L),ZoneOffset.UTC);
            var journal="jdbc:sqlite:"+temp.resolve("orders.db");
            var table=Files.readString(Path.of(System.getProperty("pix.packages","packages.properties")));
            var lost=new AtomicBoolean(true);
            try(var pix=new Pix(DriverManager.getConnection(journal),provider,req->{
                    var tx=wallet.credit(req);
                    if(lost.getAndSet(false)) throw new IOException("receipt lost");
                    return tx;
                },clock,new StringReader(table));
                var check=DriverManager.getConnection("jdbc:sqlite:"+file);
                var sql=check.createStatement()) {
                var ticket=pix.confirm(owner,id,pix.packs.getFirst()).ticket();
                var json=mock.orders.get(ticket.order());
                Smoke.approve(json);
                Orders.payment(json).remove("date_approved");
                json.addProperty("last_updated_date",clock.instant().toString());
                sql.execute("CREATE TRIGGER fail_test BEFORE UPDATE ON bbe_gem_accounts BEGIN SELECT RAISE(ABORT,'rollback test'); END");
                assertThrows(Exception.class,()->pix.refresh(owner,id.toString(),false));
                assertEquals(0,service.getBalance(owner).totalBalance());
                try (var rows=sql.executeQuery("SELECT count(*) FROM bbe_gem_operations")) {
                    assertTrue(rows.next()); assertEquals(0,rows.getInt(1));
                }
                sql.execute("DROP TRIGGER fail_test");
                assertThrows(IOException.class,()->pix.refresh(owner,id.toString(),false));
                assertEquals(50,service.getBalance(owner).totalBalance());
                assertEquals("CREDITING",pix.latest(owner).state());
            }
            manager.shutdown();
            manager.initialize();
            var restarted=new DatabaseGemsService(manager,gems);
            try(var pix=new Pix(DriverManager.getConnection(journal),provider,GemPixMenu.wallet(restarted),
                    clock,new StringReader(table)); var threads=Executors.newFixedThreadPool(4)) {
                List<Future<Pix.Screen>> futures=new ArrayList<>();
                for(int i=0;i<12;i++) futures.add(threads.submit(()->pix.refresh(owner,id.toString(),false)));
                for (var f:futures) assertEquals("DONE",f.get(10,TimeUnit.SECONDS).ticket().state());
                assertEquals(50,restarted.getBalance(owner).totalBalance());
                try(var c=DriverManager.getConnection("jdbc:sqlite:"+file);
                    var s=c.createStatement();var rows=s.executeQuery("SELECT id,amount,status,source FROM bbe_gem_operations")) {
                    assertTrue(rows.next());
                    assertEquals(pix.latest(owner).tx(),rows.getString(1));
                    assertEquals(50,rows.getInt(2));
                    assertEquals("COMPLETED",rows.getString(3));
                    assertEquals("pix_sandbox",rows.getString(4));
                    assertFalse(rows.next());
                }
            }
        } finally { manager.shutdown(); if (manager.getConfig()!=null) manager.getConfig().enabled=false; }
    }
}
