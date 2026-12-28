package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.sun.net.httpserver.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Loopback upstream for a dedicated TLS ingress. Ignore the event body as a source of credit. */
final class Webhook implements AutoCloseable {
    static final class Unbound extends IOException {}
    interface Receiver {
        CompletableFuture<Boolean> receive(String id,String request,String signature);
    }
    private final HttpServer server;
    private final ExecutorService pool=Executors.newFixedThreadPool(3);
    private final Receiver receiver;
    private long window;
    private int calls;

    Webhook(int port,Receiver receiver) throws IOException {
        this.receiver=receiver;
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),16);
        server.createContext("/sandbox/gems/orders",this::handle);
        server.setExecutor(pool);
        server.start();
    }
    int port() { return server.getAddress().getPort(); }

    private synchronized boolean limited() {
        long now=System.nanoTime()/1_000_000_000;
        if (window!=now) { window=now; calls=0; }
        return ++calls>12;
    }

    private static String single(Headers headers,String name) {
        List<String> values=headers.get(name);
        return values!=null && values.size()==1 ? values.getFirst() : null;
    }

    private void handle(HttpExchange ex) throws IOException {
        try (ex) {
            int status;
            try { status=check(ex); }
            catch (ExecutionException failure) { status=failure.getCause() instanceof Unbound ? 404 : 503; }
            catch (Exception failure) { status=503; }
            ex.sendResponseHeaders(status,-1);
        }
    }

    private int check(HttpExchange ex) throws Exception {
        if (!"POST".equals(ex.getRequestMethod())) return 405;
        if (!"/sandbox/gems/orders".equals(ex.getRequestURI().getRawPath())) return 404;
        if (limited()) return 429;
        String raw=ex.getRequestURI().getRawQuery();
        if (raw==null || raw.length()>256) return 400;
        var query=new HashMap<String,String>();
        for (String pair:raw.split("&",-1)) {
            String[] kv=pair.split("=",2);
            if (kv.length!=2 || !Set.of("data.id","type").contains(kv[0]) || query.put(kv[0],kv[1])!=null) return 400;
        }
        if (!"order".equals(query.get("type")) || !query.containsKey("data.id")) return 400;
        var h=ex.getRequestHeaders();
        if (ex.getRequestBody().readNBytes(16385).length>16384) return 413;
        var result=receiver.receive(query.get("data.id"),single(h,"x-request-id"),single(h,"x-signature"));
        return result.get(12,TimeUnit.SECONDS) ? 200 : 401;
    }

    public void close() { server.stop(0); pool.shutdownNow(); }
}
