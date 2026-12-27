package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.pedrodalben.bigbangessentials.database.*;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemCreditRequest;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemDebitRequest;
import com.pedrodalben.bigbangessentials.economy.gems.shop.GemShop;
import com.pedrodalben.bigbangessentials.economy.gems.config.GemConfig;
import com.pedrodalben.bigbangessentials.economy.gems.service.DatabaseGemsService;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="PIX_LAB_CONFIG",matches=".*/gem-pix-lab-[a-z0-9_]+/database.json")
class GemPixMysqlTest {
    @TempDir Path temp;
    private static final Clock CLOCK=Clock.fixed(Instant.ofEpochSecond(1800000002L),ZoneOffset.UTC);
    private static final HttpClient HTTP=HttpClient.newHttpClient();

    static int send(Webhook hook,String id,String signature) throws Exception {
        var uri=URI.create("http://127.0.0.1:"+hook.port()+"/sandbox/gems/orders?type=order&data.id="+id);
        var req=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15)).header("x-request-id","test")
            .header("x-signature",signature).POST(HttpRequest.BodyPublishers.ofString("{\"status\":\"approved\"}")).build();
        return HTTP.send(req,HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test void checkoutAndReconcile() throws Exception {
        Path config=Path.of(System.getenv("PIX_LAB_CONFIG"));
        var cfg=com.google.gson.JsonParser.parseString(Files.readString(config)).getAsJsonObject();
        assertEquals("MYSQL",cfg.get("type").getAsString());
        var sql=cfg.getAsJsonObject("mysql");
        assertEquals("127.0.0.1",sql.get("host").getAsString());
        assertEquals("pixlab",sql.get("username").getAsString());
        assertTrue(sql.get("database").getAsString().matches("pix_lab_[a-f0-9]{12}"));
        var db=DatabaseManager.getInstance();
        var owner=UUID.randomUUID();
        var gems=new GemConfig();
        gems.balances.startingBalance=0;
        gems.balances.maxBalance=100000;
        var mock=new Smoke(temp.toString());
        mock.timeout=false;
        var orders=new Orders(mock,"123",new byte[32]);
        var table=Files.readString(Path.of(System.getProperty("pix.packages")));
        String journal="jdbc:sqlite:"+temp.resolve("orders.db");
        try (var mocked=Mockito.mockStatic(ResourceUtil.class)) {
            mocked.when(()->ResourceUtil.getConfigFile("database.json")).thenReturn(config.toFile());
            db.initialize();
            assertTrue(db.isReady());
            assertEquals(DatabaseType.MYSQL,db.getType());
            GemPixLab.requireLab(db,config.getParent());
            var wallet=new DatabaseGemsService(db,gems);
            String last;
            var credits=new ArrayList<GemCreditRequest>();
            var ledger=GemPixMenu.wallet(wallet);
            try(var pix=new Pix(DriverManager.getConnection(journal),orders,req->{var tx=ledger.credit(req);credits.add(req);return tx;},CLOCK,new StringReader(table));
                var server=new Webhook(0,(id,req,sig)->{
                    try { return CompletableFuture.completedFuture(pix.webhook(id,req,sig)); }
                    catch(Exception e) { return CompletableFuture.failedFuture(e); }
                })) {
                assertEquals(List.of(50,110,240,520,1100),pix.packs.stream().map(Pix.Pack::gems).toList());
                assertEquals(List.of(990,1990,3990,7990,14990),pix.packs.stream().map(Pix.Pack::cents).toList());
                var canceled=pix.confirm(owner,UUID.randomUUID(),pix.packs.getFirst()).ticket();
                assertEquals("CLOSED",pix.refresh(owner,canceled.id(),true).ticket().state());
                int total=0;
                db.getExecutor().transaction(c->{
                    try(var stmt=c.createStatement()) {
                        stmt.execute("CREATE TRIGGER pix_fail BEFORE UPDATE ON bbe_gem_accounts FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='rollback fixture'");
                    }
                    return true;
                }).join();
                for (var pack:pix.packs) {
                    var screen=pix.confirm(owner,UUID.randomUUID(),pack);
                    assertEquals(16384,Qr.colors(screen.qr()).length);
                    var t=screen.ticket();
                    String id=t.order(),signature=Smoke.sign(id);
                    if(total==0) {
                        assertEquals(400,send(server,id+"&data.id="+id,signature));
                        assertEquals(200,send(server,id,signature));
                        assertEquals(0,wallet.getBalance(owner).totalBalance());
                    }
                    Smoke.approve(mock.orders.get(id));
                    Orders.payment(mock.orders.get(id)).addProperty("date_approved",CLOCK.instant().toString());
                    if(total==0) assertEquals(401,send(server,id,"ts=1800000000,v1=bad"));
                    assertEquals(total,wallet.getBalance(owner).totalBalance());
                    if(total==0) {
                        assertEquals(503,send(server,id,signature));
                        assertEquals("CREDITING",pix.latest(owner).state());
                        assertEquals(0,wallet.getBalance(owner).totalBalance());
                        assertTrue(wallet.getHistory(owner,1,50).isEmpty());
                        db.getExecutor().transaction(c->{
                            try(var stmt=c.createStatement()) { stmt.execute("DROP TRIGGER pix_fail"); }
                            return true;
                        }).join();
                    }
                    assertEquals(200,send(server,id,signature));
                    assertTrue(pix.webhook(id,"test",signature));
                    total+=pack.gems();
                    assertEquals(total,wallet.getBalance(owner).totalBalance());
                }
                last=pix.latest(owner).id();
                assertEquals(last,pix.history(owner,0).id());
                assertEquals("CLOSED",pix.history(owner,5).state());
                assertNull(pix.history(UUID.randomUUID(),0));
                assertNull(pix.history(owner,6));
                assertEquals(6,mock.orders.size());
                try(var check=DriverManager.getConnection(journal); var statement=check.createStatement();
                    var rows=statement.executeQuery("SELECT count(*),sum(deliveries) FROM notifications")) {
                    assertTrue(rows.next());
                    assertEquals(5,rows.getInt(1));
                    assertEquals(12,rows.getInt(2));
                }
            }
            db.shutdown();
            db.initialize();
            var restarted=new DatabaseGemsService(db,gems);
            try(var pix=new Pix(DriverManager.getConnection(journal),orders,GemPixMenu.wallet(restarted),CLOCK,new StringReader(table))) {
                assertEquals(0,pix.reconcile());
                assertEquals("DONE",pix.refresh(owner,last,false).ticket().state());
                assertEquals(2020,restarted.getBalance(owner).totalBalance());
                assertEquals(5,credits.size());
                var retry=credits.getLast();
                var receipt=pix.latest(owner).tx();
                try(var tasks=Executors.newFixedThreadPool(4)) {
                    List<Future<UUID>> repeated=new ArrayList<>();
                    for (int i=0;i<12;i++) repeated.add(tasks.submit(()->GemPixMenu.wallet(restarted).credit(retry)));
                    for (var result:repeated) assertEquals(receipt,result.get(15,TimeUnit.SECONDS).toString());
                }
                assertEquals(2020,restarted.getBalance(owner).totalBalance());
                assertEquals(5,restarted.getHistory(owner,1,50).size());
                var debit=new GemDebitRequest(owner,50,"gemshop","wing_01",owner,
                    GemShop.prefix(owner)+"wing_01",UUID.randomUUID().toString(),Map.of());
                var spent=restarted.debit(debit);
                assertTrue(spent.success());
                assertEquals(spent.transactionId(),restarted.debit(debit).transactionId());
                assertEquals(1970,restarted.getBalance(owner).totalBalance());
                var rows=restarted.getHistory(owner,1,50);
                assertEquals(6,rows.size());
                assertTrue(rows.stream().anyMatch(row->row.transactionId().equals(spent.transactionId())
                    && row.balanceBefore()-row.balanceAfter()==50 && row.purpose().equals("wing_01")));
                assertTrue(rows.stream().anyMatch(row->row.transactionId().toString().equals(receipt)));
                assertTrue(restarted.getHistory(UUID.randomUUID(),1,50).isEmpty());
            }
            var fresh=UUID.randomUUID();
            var firstCredit=new GemCreditRequest(fresh,50,"pix_sandbox","gem_pack",null,
                "pix:"+UUID.randomUUID(),"PAYFIXTURE",Map.of("sku","p1"));
            try(var tasks=Executors.newFixedThreadPool(4)) {
                var gate=new CountDownLatch(1);
                List<Future<UUID>> attempts=new ArrayList<>();
                for(int i=0;i<12;i++) attempts.add(tasks.submit(()->{
                    gate.await();
                    return GemPixMenu.wallet(restarted).credit(firstCredit);
                }));
                gate.countDown();
                var receipts=new HashSet<UUID>();
                for(var result:attempts) receipts.add(result.get(15,TimeUnit.SECONDS));
                assertEquals(1,receipts.size());
            }
            var conflict=new GemCreditRequest(fresh,110,"pix_sandbox","gem_pack",null,
                firstCredit.idempotencyKey(),"PAYFIXTURE",Map.of("sku","p2"));
            assertThrows(Pix.CreditRefused.class,()->GemPixMenu.wallet(restarted).credit(conflict));
            assertEquals(50,restarted.getBalance(fresh).totalBalance());
            assertEquals(1,restarted.getHistory(fresh,1,50).size());

            var capped=new GemConfig();
            capped.balances.startingBalance=0;
            capped.balances.maxBalance=49;
            var small=new DatabaseGemsService(db,capped);
            var buyer=UUID.randomUUID();
            try(var pix=new Pix(DriverManager.getConnection("jdbc:sqlite::memory:"),orders,GemPixMenu.wallet(small),
                    CLOCK,new StringReader(table))) {
                var t=pix.confirm(buyer,UUID.randomUUID(),pix.packs.getFirst()).ticket();
                var json=mock.orders.get(t.order());
                Smoke.approve(json);
                Orders.payment(json).addProperty("date_approved",CLOCK.instant().toString());
                assertEquals("REVIEW",pix.refresh(buyer,t.id(),false).ticket().state());
                assertEquals(0,pix.reconcile());
                assertEquals(0,small.getBalance(buyer).totalBalance());
                assertEquals(1,small.getHistory(buyer,1,50).size());
            }
            callbackCase(restarted,table,orders,mock,0);
            if(System.getenv("PIX_LAB_SANDBOX_ENV")!=null)
                sandbox(new DatabaseGemsService(db,gems),table,Path.of(System.getenv("PIX_LAB_SANDBOX_ENV")));
        } finally { db.shutdown(); if (db.getConfig()!=null) db.getConfig().enabled=false; }
    }

    private void sandbox(DatabaseGemsService wallet,String table,Path env) throws Exception {
        var vars=new HashMap<String,String>();
        try(var lines=Files.lines(env)) {
            lines.filter(l->l.matches("MERCADO_PAGO_SANDBOX_(ACCESS_TOKEN|COLLECTOR_ID|WEBHOOK_SECRET)=.*"))
                .forEach(l->{var pair=l.split("=",2); vars.put(pair[0].substring("MERCADO_PAGO_SANDBOX_".length()),pair[1].trim().replaceAll("^[\"']|[\"']$",""));});
        }
        var api=new Orders(new SandboxOrdersHttp(vars.get("ACCESS_TOKEN")),vars.get("COLLECTOR_ID"),
            vars.get("WEBHOOK_SECRET").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if ("orders".equals(System.getenv("PIX_LAB_EXPECT_CALLBACK"))) {
            callbackCase(wallet,table,api,null,18763);
            return;
        }
        var user=UUID.randomUUID();
        try(var pix=new Pix(DriverManager.getConnection("jdbc:sqlite:"+temp.resolve("provider.db")),api,
                GemPixMenu.wallet(wallet),Clock.systemUTC(),new StringReader(table))) {
            GemPixMenuTest.checkout(pix,user);
            var result=pix.refresh(user,pix.latest(user).id(),false);
            if(result.qr()!=null) {
                assertEquals(16384,Qr.colors(result.qr()).length);
                assertEquals(0,wallet.getBalance(user).totalBalance());
                System.out.println("Sandbox QR rendered before credit");
            }
            for(int i=0;i<8 && !result.ticket().state().equals("DONE");i++) {
                Thread.sleep(2000);
                result=pix.refresh(user,result.ticket().id(),false);
            }
            assertEquals("DONE",result.ticket().state());
            assertEquals(0,pix.reconcile());
            assertEquals(50,wallet.getBalance(user).totalBalance());
            assertEquals(1,wallet.getHistory(user,1,50).size());
            System.out.println("Sandbox Orders to MySQL: one receipt, 50 gems");
        }
    }

    private record Session(String schema,long connection) {}
    private static Session session(DatabaseManager db) {
        return db.getExecutor().transaction(c->{
            try(var sql=c.createStatement(); var rows=sql.executeQuery("SELECT DATABASE(), CONNECTION_ID()")) {
                if(!rows.next()) throw new SQLException();
                return new Session(rows.getString(1),rows.getLong(2));
            }
        }).join();
    }

    private static String digest(String value) throws Exception {
        return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
            .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    // Require a signed delivery for this exact order and a redelivery. No polling for approval.
    private void callbackCase(DatabaseGemsService wallet,String table,Orders api,Smoke fixture,int port) throws Exception {
        var user=UUID.randomUUID();
        var journal="jdbc:sqlite:"+temp.resolve("callback-"+port+".db");
        var clock=fixture==null?Clock.systemUTC():CLOCK;
        Pix.Ticket ticket;
        var firstReceipt=new java.util.concurrent.atomic.AtomicReference<String>();
        var receiptChanged=new java.util.concurrent.atomic.AtomicBoolean();
        var settledDeliveries=new java.util.concurrent.atomic.AtomicInteger();
        try(var pix=new Pix(DriverManager.getConnection(journal),api,GemPixMenu.wallet(wallet),clock,new StringReader(table));
            var hook=new Webhook(port,(id,req,sig)->{
                try {
                    synchronized(pix) {
                        boolean valid=pix.webhook(id,req,sig);
                        var current=pix.latest(user);
                        if(valid && current!=null && id.equals(current.order()) && "DONE".equals(current.state())) {
                            firstReceipt.compareAndSet(null,Objects.requireNonNull(current.tx()));
                            if(!firstReceipt.get().equals(current.tx())) receiptChanged.set(true);
                            settledDeliveries.incrementAndGet();
                        }
                        return CompletableFuture.completedFuture(valid);
                    }
                }
                catch(Exception e) { return CompletableFuture.failedFuture(e); }
            })) {
            var pack=pix.packs.getFirst();
            assertEquals(50,pack.gems());
            assertEquals(990,pack.cents());
            ticket=pix.confirm(user,UUID.randomUUID(),pack).ticket();
            assertEquals("PENDING",ticket.state(),"callback proof requires an unpaid order");
            assertEquals(0,wallet.getBalance(user).totalBalance());
            if(fixture!=null) {
                String id=ticket.order();
                Smoke.approve(fixture.orders.get(id));
                Orders.payment(fixture.orders.get(id)).addProperty("date_approved",clock.instant().toString());
                String signature=Smoke.sign(id);
                try(var pool=Executors.newFixedThreadPool(2)) {
                    var first=pool.submit(()->send(hook,id,signature));
                    var retry=pool.submit(()->send(hook,id,signature));
                    assertEquals(200,first.get(20,TimeUnit.SECONDS));
                    assertEquals(200,retry.get(20,TimeUnit.SECONDS));
                }
            } else {
                System.out.println("Awaiting sandbox Order callback and dashboard redelivery (180 s)");
            }
            try(var db=DriverManager.getConnection(journal);
                var query=db.prepareStatement("SELECT COALESCE(SUM(deliveries),0) FROM notifications WHERE id=?")) {
                query.setString(1,ticket.id());
                long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(fixture==null?180:3);
                while(true) {
                    int deliveries;
                    try(var rows=query.executeQuery()) {
                        assertTrue(rows.next());
                        deliveries=rows.getInt(1);
                    }
                    if(deliveries>=2 && settledDeliveries.get()>=2 && "DONE".equals(pix.latest(user).state())) break;
                    if(System.nanoTime()>=until) fail("Missing signed deliveries or settlement; polling is not evidence");
                    Thread.sleep(500);
                }
            }
            assertNotNull(firstReceipt.get());
            assertEquals(firstReceipt.get(),pix.latest(user).tx());
            assertEquals(50,wallet.getBalance(user).totalBalance());
            assertEquals(1,wallet.getHistory(user,1,50).size());
        }
        assertFalse(receiptChanged.get());
        var receipt=firstReceipt.get();
        var db=DatabaseManager.getInstance();
        var before=session(db);
        db.shutdown();
        db.initialize();
        assertTrue(db.isReady());
        assertEquals(DatabaseType.MYSQL,db.getType());
        GemPixLab.requireLab(db,Path.of(System.getenv("PIX_LAB_CONFIG")).getParent());
        var after=session(db);
        assertEquals(before.schema(),after.schema());
        assertNotEquals(before.connection(),after.connection());
        var config=new GemConfig();
        config.balances.startingBalance=0;
        config.balances.maxBalance=100000;
        var freshWallet=new DatabaseGemsService(db,config);
        try(var reopened=new Pix(DriverManager.getConnection(journal),api,GemPixMenu.wallet(freshWallet),clock,new StringReader(table))) {
            var persisted=reopened.latest(user);
            assertEquals("DONE",persisted.state());
            assertEquals(receipt,persisted.tx());
            assertEquals(ticket.order(),persisted.order());
            assertEquals(ticket.payment(),persisted.payment());
            assertEquals(ticket.id(),persisted.id());
            assertEquals(ticket.pack(),persisted.pack());
            assertEquals(user,persisted.owner());
            assertEquals(0,reopened.reconcile());
            // REVIEW and REVERSAL can retain the original receipt.
            var reconciled=reopened.latest(user);
            assertEquals("DONE",reconciled.state(),"settlement changed during reconciliation");
            assertEquals(receipt,reconciled.tx());
            assertEquals(persisted,reconciled);
            assertEquals(50,freshWallet.getBalance(user).totalBalance());
            var history=freshWallet.getHistory(user,1,50);
            assertEquals(1,history.size());
            assertEquals(receipt,history.getFirst().transactionId().toString());
            System.out.println((fixture==null?"Sandbox":"Fixture")+" signed deliveries >=2, persisted order and one MySQL receipt");
            System.out.println("Reconnected MySQL, same schema, DONE, 50 gems, 990 BRL cents, one entry. SHA256 order="
                +digest(ticket.order())+" receipt="+digest(receipt));
        }
    }
}
