package com.pedrodalben.bigbangessentials.economy.gems.pix;

import java.nio.file.*;
import java.util.*;
import java.time.*;
import java.sql.*;
import java.io.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Explicit test-only probe. No callback URL, real user, game DB or QR output. */
final class SandboxProbe {
    public static void main(String[] args) {
        try { run(Path.of(args[0]),Path.of(args[1])); }
        catch (Exception failure) {
            System.out.println("Probe stopped: "+failure.getClass().getSimpleName());
            System.exit(1);
        }
    }
    static void run(Path temp,Path env) throws Exception {
        var vars=new HashMap<String,String>();
        try(var lines=Files.lines(env)) {
            lines.filter(l->l.matches("MERCADO_PAGO_SANDBOX_(ACCESS_TOKEN|COLLECTOR_ID|WEBHOOK_SECRET)=.*"))
                 .forEach(l->{var kv=l.split("=",2);vars.put(kv[0].substring("MERCADO_PAGO_SANDBOX_".length()),
                    kv[1].trim().replaceAll("^[\"']|[\"']$",""));});
        }
        var http=new SandboxOrdersHttp(vars.get("ACCESS_TOKEN"));
        var orders=new Orders((method,path,key,body)->{
            var j=http.call(method,path,key,body);
            System.out.println(method+" "+(path.equals("/users/me")?"merchant":"order")+" OK");
            if (j.has("transactions")) {
                var p=Orders.payment(j);
                for (var o:List.of(j,p)) {
                    var state=o.get("status").getAsString();
                    if (Set.of("action_required","processed","failed","canceled","expired","processing").contains(state))
                        System.out.println("status="+state);
                    if (o.has("last_updated_date"))
                        System.out.println("timestamp delta seconds="+Duration.between(Instant.parse(o.get("last_updated_date").getAsString()),Instant.now()).getSeconds());
                }
            }
            return j;
        },vars.get("COLLECTOR_ID"),vars.get("WEBHOOK_SECRET").getBytes(UTF_8));
        var user=UUID.randomUUID();
        var credits=new HashSet<String>();
        try(var config=Files.newBufferedReader(Path.of("packages.properties"));
            var pix=new Pix(DriverManager.getConnection("jdbc:sqlite:"+temp.resolve("probe.db")),orders,
                req->{
                    if (!req.playerUuid().equals(user)||req.amount()!=50||!credits.add(req.idempotencyKey()))
                        throw new IllegalStateException();
                    return UUID.randomUUID();
                },Clock.systemUTC(),config)) {
            var screen=pix.confirm(user,UUID.randomUUID(),pix.packs.getFirst());
            for(int i=0;i<5 && Set.of("PENDING","PROCESSING").contains(screen.ticket().state());i++) {
                Thread.sleep(2000);
                screen=pix.refresh(user,screen.ticket().id(),false);
            }
            if (screen.ticket().state().equals("PENDING")) screen=pix.refresh(user,screen.ticket().id(),true);
            System.out.println("sandbox state="+screen.ticket().state()+" mock credits="+credits.size());
            if (!screen.ticket().state().equals("DONE") || pix.reconcile()!=0 || credits.size()!=1)
                throw new IllegalStateException();
        }
    }
}
