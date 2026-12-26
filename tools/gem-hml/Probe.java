package com.pedrodalben.bigbangessentials.economy.gems.pix;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.nio.charset.StandardCharsets;

/** Test-only receiver using the audited parser and signature verifier, with no payment transport. */
public final class Probe implements AutoCloseable {
    private final Webhook hook;
    public Probe() throws Exception {
        var orders=new Orders((method,path,key,body)->{throw new AssertionError();},"123",
            System.getenv("TEST_WEBHOOK").getBytes(StandardCharsets.UTF_8));
        hook=new Webhook(0,(id,request,signature)->{
            try {return CompletableFuture.completedFuture(orders.authentic(id,request,signature,Instant.now().getEpochSecond()));}
            catch(Exception failure){return CompletableFuture.failedFuture(failure);}
        });
    }
    public int port(){return hook.port();}
    public void close(){hook.close();}
}
