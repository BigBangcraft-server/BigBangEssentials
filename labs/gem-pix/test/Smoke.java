package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.google.gson.*;
import java.time.*;
import java.util.*;
import java.nio.file.*;
import java.sql.*;
import java.io.*;
import javax.crypto.*;
import javax.crypto.spec.SecretKeySpec;
import static java.nio.charset.StandardCharsets.UTF_8;
import static com.pedrodalben.bigbangessentials.economy.gems.pix.Orders.payment;

final class Smoke implements Orders.Transport {
    private static final long NOW=1800000000L;
    private static final byte[] FIXTURE=new byte[32];
    private final UUID user=UUID.randomUUID();
    final Map<String,JsonObject> orders=new HashMap<>();
    private final Map<String,UUID> credits=new HashMap<>();
    private final String database;
    private String config;
    private int balance;
    boolean timeout=true, lost=true;
    int attempts;
    private long now=NOW;

    Smoke(String tmp) throws Exception {
        database="jdbc:sqlite:"+tmp+"/orders.db";
        config=Files.readString(Path.of(System.getProperty("pix.packages","packages.properties")));
    }

    private Pix open() throws Exception {
        return new Pix(DriverManager.getConnection(database),new Orders(this,"123",FIXTURE),request->{
            assert request.playerUuid().equals(user);
            assert request.amount()==50 && request.metadata().get("cents").equals("990");
            UUID tx=credits.computeIfAbsent(request.idempotencyKey(),k->{
                balance+=request.amount();
                return UUID.randomUUID();
            });
            if (lost) { lost=false; throw new IOException(); }
            return tx;
        },Clock.fixed(Instant.ofEpochSecond(now),ZoneOffset.UTC),new StringReader(config));
    }

    public JsonObject call(String method,String path,String key,JsonObject body) throws Exception {
        if (path.equals("/users/me")) return JsonParser.parseString("""
            {"id":123,"site_id":"MLB","tags":["test_user"]}
            """).getAsJsonObject();
        if (path.equals("/v1/orders")) {
            attempts++;
            assert method.equals("POST") && ("GEM"+key.replace("-","")).equals(body.get("external_reference").getAsString());
            String id="ORD"+key.replace("-","");
            var j=body.deepCopy();
            j.addProperty("id",id);
            j.addProperty("currency","BRL");
            j.addProperty("user_id",123);
            j.addProperty("status","action_required");
            var p=payment(j);
            p.addProperty("status","action_required");
            p.addProperty("id","PAY"+id);
            p.addProperty("status_detail","waiting_transfer");
            p.addProperty("date_of_expiration",Instant.ofEpochSecond(now+900).toString());
            p.getAsJsonObject("payment_method").addProperty("qr_code","MOCK");
            orders.putIfAbsent(id,j);
            if (timeout) { timeout=false; throw new IOException(); }
            return orders.get(id);
        }
        var j=orders.get(path.split("/")[3]);
        if (path.endsWith("/cancel")) {
            attempts++;
            assert method.equals("POST");
            j.addProperty("status","canceled");
            payment(j).addProperty("status","canceled");
        }
        return j;
    }

    static void approve(JsonObject j) {
        for (var o:List.of(j,payment(j))) {
            o.addProperty("status","processed");
            o.addProperty("status_detail","accredited");
        }
        j.add("total_paid_amount",j.get("total_amount"));
        payment(j).addProperty("date_approved",Instant.ofEpochSecond(NOW+1).toString());
    }

    static String sign(String id) throws Exception {
        var mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(FIXTURE,"HmacSHA256"));
        return "ts="+NOW+",v1="+HexFormat.of().formatHex(mac.doFinal(
            ("id:"+id.toLowerCase(Locale.ROOT)+";request-id:test;ts:"+NOW+";").getBytes(UTF_8)));
    }

    void run() throws Exception {
        byte[] pixels=Qr.colors("TESTE SEM VALOR FINANCEIRO");
        assert pixels.length==16384 && pixels[0]==34;
        int dark=0;
        for (byte b:pixels) if (b==119) dark++;
        assert dark>1000 && dark<10000;
        var unverified=new Orders((method,path,key,body)->{
            if (!path.equals("/users/me") || !method.equals("GET")) throw new AssertionError();
            return JsonParser.parseString("""
                {"id":123,"site_id":"MLB","tags":[]}
                """).getAsJsonObject();
        },"123",FIXTURE);
        try { unverified.create(null); throw new AssertionError(); }
        catch(Orders.Mismatch expected) {}
        var legacy=UUID.randomUUID();
        var oldOwner=UUID.randomUUID();
        try(var db=DriverManager.getConnection(database); var stmt=db.createStatement()) {
            stmt.execute("""
                CREATE TABLE pix(id TEXT PRIMARY KEY, owner TEXT NOT NULL, sku TEXT NOT NULL, gems INTEGER NOT NULL,
                cents INTEGER NOT NULL, created INTEGER NOT NULL, deadline INTEGER NOT NULL,
                ord TEXT COLLATE NOCASE UNIQUE, payment TEXT UNIQUE, state TEXT NOT NULL, tx TEXT UNIQUE)
                """);
            stmt.execute("INSERT INTO pix VALUES('"+legacy+"','"+oldOwner+"','old',50,990,1,2,NULL,NULL,'CLOSED',NULL)");
        }
        try(var migrated=open()) {
            assert migrated.latest(oldOwner).reference().equals(legacy.toString());
        }
        try(var db=DriverManager.getConnection(database); var stmt=db.createStatement()) {
            try { stmt.execute("UPDATE pix SET ref_version=1"); throw new AssertionError(); }
            catch(SQLException expected) { assert expected.getMessage().contains("immutable reference"); }
        }
        var intent=UUID.randomUUID();
        String id;
        try (var pix=open()) {
            assert pix.packs.size()==5;
            var pack=pix.packs.getFirst();
            try { pix.confirm(user,intent,pack); throw new AssertionError(); } catch(IOException expected) {}
            var screen=pix.confirm(user,intent,pack);
            assert screen.qr().equals("MOCK") && orders.size()==1 && attempts==2 && balance==0;
            assert pix.confirm(user,intent,pack).ticket().id().equals(intent.toString());
            assert orders.size()==1 && attempts==2;
            id=screen.ticket().order();
            assert screen.ticket().reference().equals("GEM"+intent.toString().replace("-",""));
            assert pix.latest(oldOwner).reference().equals(legacy.toString());
            Pix.VipLookup vip="ORDVIP"::equals;
            assert pix.dispatch("ORDVIP","test","unsigned",o->{ throw new AssertionError(); })==Pix.Route.INVALID;
            assert pix.dispatch("ordvip","test",sign("ORDVIP"),vip)==Pix.Route.VIP;
            assert pix.dispatch(id,"test",sign(id),o->true)==Pix.Route.CONFLICT;
            assert pix.dispatch("ORDNONE","test",sign("ORDNONE"),vip)==Pix.Route.UNBOUND;
            assert !pix.webhook("ORDVIP","test","unsigned");
            try { pix.webhook("ORDVIP","test",sign("ORDVIP")); throw new AssertionError(); }
            catch(Webhook.Unbound expected) {}
            assert balance==0 && attempts==2;
            try { pix.refresh(UUID.randomUUID(),intent.toString(),false); throw new AssertionError(); }
            catch(SecurityException expected) {}
            try { pix.confirm(user,UUID.randomUUID(),pack); throw new AssertionError(); }
            catch(SQLException expected) { assert expected.getErrorCode()==19; }
            try (var hook=new Webhook(0,(ord,req,sig)->{
                try { return java.util.concurrent.CompletableFuture.completedFuture(pix.webhook(ord,req,sig)); }
                catch(Exception e) { return java.util.concurrent.CompletableFuture.failedFuture(e); }
            })) {
                var client=java.net.http.HttpClient.newHttpClient();
                var url=java.net.URI.create("http://127.0.0.1:"+hook.port()+"/sandbox/gems/orders?data.id="+id+"&type=order");
                var foreign=java.net.http.HttpRequest.newBuilder(java.net.URI.create(url.toString().replace(id,"ORDVIP")))
                    .header("x-request-id","test").header("x-signature",sign("ORDVIP"))
                    .POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build();
                assert client.send(foreign,java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode()==404;
                for (var signature:List.of("invalid",sign(id))) {
                    var raw=java.net.http.HttpRequest.newBuilder(url).header("x-request-id","test")
                        .header("x-signature",signature).POST(java.net.http.HttpRequest.BodyPublishers.ofString("approved")).build();
                    int response=client.send(raw,java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode();
                    assert response==(signature.equals("invalid")?401:200);
                    assert balance==0;
                }
            }
            approve(orders.get(id));
            assert !pix.webhook(id,"bad",sign(id)) && balance==0;
            var verifier=new Orders(this,"123",FIXTURE);
            assert !verifier.authentic(id,"test",sign(id),NOW-301);
            assert !verifier.authentic(id,"test",sign(id),NOW+301);
            assert !verifier.authentic(id+"x","test",sign(id),NOW);
            assert !verifier.authentic(id,"test",sign(id)+",ts="+NOW,NOW);
            assert !verifier.authentic(id,"test",sign(id)+",",NOW);
            assert !verifier.authentic(id,"test",sign(id)+",extra=1",NOW);
            assert verifier.authentic(id.toLowerCase(Locale.ROOT),"test",sign(id),NOW);
            try { pix.confirm(UUID.randomUUID(),intent,pack); throw new AssertionError(); }
            catch(SecurityException expected) {}
            try { pix.confirm(user,intent,new Pix.Pack("p1",500,990)); throw new AssertionError(); }
            catch(IllegalArgumentException expected) {}
        }
        config=config.replace("50,990","51,999");
        now+=2;
        try (var pix=open()) {
            try { pix.webhook(id,"test",sign(id)); throw new AssertionError(); } catch(IOException expected) {}
            assert balance==50 && pix.latest(user).state().equals("CREDITING");
        }
        try (var pix=open()) {
            assert pix.reconcile()==0;
            assert pix.webhook(id,"test",sign(id)) && pix.webhook(id,"test",sign(id));
            assert balance==50 && pix.latest(user).state().equals("DONE") && credits.size()==1;
            payment(orders.get(id)).addProperty("status","partially_refunded");
            assert pix.webhook(id,"test",sign(id)) && pix.latest(user).state().equals("REVERSAL");
            var pack=pix.packs.getLast();
            for (var key:List.of("currency","external_reference","user_id","total_paid_amount","live_mode","id","payment","amount","late","array","refunded","detail","method","paymentCurrency")) {
                UUID buyer=UUID.randomUUID();
                var t=pix.confirm(buyer,UUID.randomUUID(),pack).ticket();
                var j=orders.get(t.order());
                approve(j);
                payment(j).addProperty("date_approved",Instant.ofEpochSecond(now).toString());
                switch(key) {
                    case "external_reference" -> j.addProperty(key,t.id()); // Plain VIP-style UUID is wrong even for the same intent.
                    case "array" -> j.add("currency",JsonParser.parseString("[\"BRL\"]"));
                    case "refunded" -> payment(j).addProperty("refunded_amount","0.01");
                    case "detail" -> payment(j).addProperty("status_detail","pending");
                    case "method" -> payment(j).getAsJsonObject("payment_method").addProperty("id","card");
                    case "paymentCurrency" -> payment(j).addProperty("currency_id","USD");
                    case "payment" -> payment(j).addProperty("id","PAY000");
                    case "amount" -> payment(j).addProperty("amount","149.901");
                    case "late" -> payment(j).addProperty("date_approved",Instant.ofEpochSecond(now+901).toString());
                    default -> j.addProperty(key,"invalid");
                }
                assert pix.refresh(buyer,t.id(),false).ticket().state().equals("REVIEW"):key;
            }
            UUID buyer=UUID.randomUUID();
            var t=pix.confirm(buyer,UUID.randomUUID(),pack).ticket();
            assert pix.refresh(buyer,t.id(),true).ticket().state().equals("CLOSED");
            t=pix.confirm(buyer,UUID.randomUUID(),pack).ticket();
            now+=901;
            try (var later=open()) {
            assert !later.webhook(id,"test",sign(id));
            var expired=later.refresh(buyer,t.id(),false);
            assert expired.qr()==null && expired.ticket().state().equals("EXPIRED") && balance==50;
            }
        }
        System.out.println("PASS HTTP signed/invalid, create retry (2 POST/1 order), QR, SQLite restart, timeout, duplicate, ownership, reprice, webhook, replay, reversal, 14 mismatches, cancel, expiry");
    }

    public static void main(String[] args) throws Exception { new Smoke(args[0]).run(); }
}
