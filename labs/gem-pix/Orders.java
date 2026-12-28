package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.google.gson.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.MessageDigest;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Sandbox only. Transport verifies the test merchant before sending an order. */
final class Orders {
    interface Transport {
        JsonObject call(String method, String path, String key, JsonObject body) throws Exception;
    }
    private final Transport api;
    private final String merchant;
    private final byte[] secret;

    Orders(Transport api, String merchant, byte[] secret) {
        if (!merchant.matches("[1-9][0-9]+") || secret.length < 16) throw new IllegalArgumentException();
        this.api = api;
        this.merchant = merchant;
        this.secret = secret.clone();
    }

    boolean authentic(String id, String request, String signature, long now) throws Exception {
        if (id == null || !id.matches("(?i)ORD[a-z0-9]{1,64}") || request == null
                || !request.matches("[a-zA-Z0-9-]{1,128}") || signature == null || signature.length()>128) return false;
        var parts = new HashMap<String,String>();
        for (String item : signature.split(",",-1)) {
            String[] kv = item.trim().split("=",2);
            if (kv.length!=2 || parts.put(kv[0],kv[1])!=null) return false;
        }
        String ts = parts.getOrDefault("ts",""), hash = parts.getOrDefault("v1","");
        if (parts.size()!=2 || !ts.matches("[0-9]{10}([0-9]{3})?") || !hash.matches("[a-fA-F0-9]{64}")) return false;
        long seconds=Long.parseLong(ts)/(ts.length()==13 ? 1000 : 1);
        if (Math.abs(now-seconds)>300) return false;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret,"HmacSHA256"));
        String message = "id:"+id.toLowerCase(Locale.ROOT)+";request-id:"+request+";ts:"+ts+";";
        return MessageDigest.isEqual(mac.doFinal(message.getBytes(UTF_8)), HexFormat.of().parseHex(hash));
    }

    static final class Mismatch extends Exception {}
    private static void check(boolean ok) throws Mismatch { if (!ok) throw new Mismatch(); }
    private static String field(JsonObject json, String key) { return json.getAsJsonPrimitive(key).getAsString(); }
    private static int cents(JsonObject json, String key) {
        return new BigDecimal(field(json,key)).movePointRight(2).intValueExact();
    }

    private void verify() throws Exception {
        var me = api.call("GET","/users/me",null,null);
        check(merchant.equals(field(me,"id")) && "MLB".equals(field(me,"site_id"))
            && me.getAsJsonArray("tags").contains(new JsonPrimitive("test_user")));
    }

    record Receipt(String order, String payment, String state, long expiry, long paid, String qr) {
        public String toString() { return state; }
    }

    Receipt create(Pix.Ticket t) throws Exception {
        verify();
        String value = BigDecimal.valueOf(t.pack().cents(),2).toPlainString();
        var body = JsonParser.parseString("""
            {"type":"online","payer":{"email":"test_payer@example.com","first_name":"APRO"},
             "transactions":{"payments":[{"expiration_time":"PT900S",
             "payment_method":{"id":"pix","type":"bank_transfer"}}]}}
            """).getAsJsonObject();
        body.addProperty("external_reference", t.reference());
        body.addProperty("total_amount",value);
        payment(body).addProperty("amount",value);
        return parse(api.call("POST","/v1/orders",t.id(),body),t);
    }

    Receipt fetch(Pix.Ticket t, boolean cancel) throws Exception {
        verify();
        String path = "/v1/orders/"+t.order();
        Receipt r = parse(api.call("GET",path,null,null),t);
        if (cancel && r.state.equals("PENDING")) {
            api.call("POST",path+"/cancel",UUID.nameUUIDFromBytes(("close-"+t.id()).getBytes(UTF_8)).toString(),null);
            return parse(api.call("GET",path,null,null),t);
        }
        return r;
    }

    static JsonObject payment(JsonObject j) {
        return j.getAsJsonObject("transactions").getAsJsonArray("payments").get(0).getAsJsonObject();
    }

    private Receipt parse(JsonObject j, Pix.Ticket t) throws Mismatch {
        try {
            check(j.getAsJsonObject("transactions").getAsJsonArray("payments").size()==1);
            JsonObject p = payment(j), method = p.getAsJsonObject("payment_method");
            String id = field(j,"id"), pay = field(p,"id");
            int c = t.pack().cents();
            check(id.matches("ORD[A-Za-z0-9]{1,64}") && pay.matches("PAY[A-Za-z0-9]{1,64}")
                && (t.order()==null || (id.equals(t.order()) && pay.equals(t.payment())))
                && merchant.equals(field(j,"user_id")) && t.reference().equals(field(j,"external_reference"))
                && "online".equals(field(j,"type")) && "pix".equals(field(method,"id"))
                && "bank_transfer".equals(field(method,"type"))
                && (!j.has("live_mode") || new JsonPrimitive(false).equals(j.get("live_mode")))
                && (j.has("currency") || j.has("currency_id"))
                && cents(j,"total_amount")==c && cents(p,"amount")==c);
            for (var obj : List.of(j,p)) {
                for (var key : List.of("currency","currency_id"))
                    if (obj.has(key)) check("BRL".equals(field(obj,key)));
                if (obj.has("live_mode")) check(new JsonPrimitive(false).equals(obj.get("live_mode")));
            }
            String a = field(j,"status"), b = field(p,"status");
            var reversal = Set.of("refunded","partially_refunded","charged_back","chargeback");
            if (reversal.contains(a) || reversal.contains(b)) return new Receipt(id,pay,"REVERSAL",0,0,null);
            var closed = Set.of("canceled","cancelled","expired","failed","rejected");
            if (closed.contains(a) && closed.contains(b)) return new Receipt(id,pay,"CLOSED",0,0,null);
            long expiry = Instant.parse(field(p,"date_of_expiration")).getEpochSecond();
            if (a.equals("processed") && b.equals(a)) {
                check(field(j,"status_detail").equals("accredited") && field(p,"status_detail").equals("accredited")
                    && cents(j,"total_paid_amount")==c && (!p.has("paid_amount") || cents(p,"paid_amount")==c)
                    && (!j.has("total_refunded_amount") || cents(j,"total_refunded_amount")==0)
                    && (!p.has("refunded_amount") || cents(p,"refunded_amount")==0));
                for (String key : List.of("date_approved","paid_date","date_paid"))
                    if (p.has(key)) return new Receipt(id,pay,"PAID",expiry,
                        Instant.parse(field(p,key)).getEpochSecond(),null);
                // Orders Pix can omit a per-payment timestamp. Match EasyVip's conservative fallback.
                return new Receipt(id,pay,"PAID",expiry,
                    Instant.parse(field(j,"last_updated_date")).getEpochSecond(),null);
            }
            if (a.equals("action_required") && a.equals(b) && field(p,"status_detail").equals("waiting_transfer"))
                return new Receipt(id,pay,"PENDING",expiry,0,field(method,"qr_code"));
            return new Receipt(id,pay,"PROCESSING",expiry,0,null);
        } catch (RuntimeException ex) { throw new Mismatch(); }
    }
}
