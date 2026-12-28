package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.database.DatabaseType;
import com.pedrodalben.bigbangessentials.economy.gems.config.GemConfig;
import com.pedrodalben.bigbangessentials.economy.gems.service.DatabaseGemsService;
import net.minecraft.server.level.ServerPlayer;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.time.Clock;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Explicit test-server lifecycle. No listener and no startup on class load. */
public final class GemPixLab implements AutoCloseable {
    private final Pix pix;
    private Webhook ingress;
    private final ScheduledThreadPoolExecutor worker;
    private final AtomicLong failures=new AtomicLong();
    private static GemPixLab current;

    private GemPixLab(Pix pix) {
        this.pix=pix;
        worker=new ScheduledThreadPoolExecutor(1,r->Thread.ofPlatform().daemon().name("gem-pix-lab").unstarted(r));
        worker.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        worker.scheduleWithFixedDelay(()->{
            try { failures.addAndGet(pix.reconcile()); }
            catch (Exception ex) { failures.incrementAndGet(); }
        },30,60,TimeUnit.SECONDS);
        GemPixMenu.installSandbox(new GemPixMenu.Context(pix,worker));
    }

    static void requireLab(DatabaseManager db,Path dir) throws IOException {
        Path real=dir.toRealPath();
        if (!db.isReady() || !real.getFileName().toString().startsWith("gem-pix-lab-")
                || Files.isSymbolicLink(real.resolve("orders.db"))) throw new SecurityException("isolated lab required");
        if (db.getType()==DatabaseType.SQLITE &&
                Path.of(db.getConfig().getSqlite().getFile()).toRealPath().equals(real.resolve("wallet.db"))) return;
        if (db.getType()==DatabaseType.MYSQL) {
            var c=db.getConfig().getMysql();
            if ("127.0.0.1".equals(c.getHost()) && c.getPort()>1024 && c.getPort()!=3306
                    && "pixlab".equals(c.getUsername()) && c.getDatabase().matches("pix_lab_[a-f0-9]{12}")) return;
        }
        throw new SecurityException("isolated lab required");
    }

    /** Call once on server thread after authentication and isolated SQL initialization. */
    public static synchronized GemPixLab start(Path dir, GemConfig config, Reader packages,
            String testToken,String testMerchant,byte[] testSecret) throws Exception {
        if (current!=null || !config.enabled || config.balances.startingBalance!=0)
            throw new IllegalStateException();
        var db=DatabaseManager.getInstance();
        requireLab(db,dir);
        var api=new Orders(new SandboxOrdersHttp(testToken),testMerchant,testSecret);
        var ledger=GemPixMenu.wallet(new DatabaseGemsService(db,config));
        var connection=DriverManager.getConnection("jdbc:sqlite:"+dir.toRealPath().resolve("orders.db"));
        try {
            var engine=new Pix(connection,api,req->{
                requireLab(db,dir);
                return ledger.credit(req);
            },Clock.systemUTC(),packages);
            current=new GemPixLab(engine);
            return current;
        } catch (Exception ex) { connection.close(); throw ex; }
    }

    public synchronized void listen(int port) throws IOException {
        if (ingress!=null || port<1024 || port>65535) throw new IllegalArgumentException();
        ingress=new Webhook(port,this::webhook);
    }

    public long reconciliationFailures() { return failures.get(); }

    /** Existing trusted ingress must bound traffic before calling this method. */
    public CompletableFuture<Boolean> webhook(String id,String request,String signature) {
        return CompletableFuture.supplyAsync(()->{
            try { return pix.webhook(id,request,signature); }
            catch (Webhook.Unbound e) { throw new CompletionException(e); }
            catch (Exception ex) { throw new CompletionException(new IOException("retry")); }
        },worker);
    }

    public void tick() { PrivatePixMap.tick(); }
    public void logout(ServerPlayer player) { PrivatePixMap.close(player,null); }

    public void close() throws Exception {
        synchronized(GemPixLab.class) {
            if (current!=this) return;
            GemPixMenu.installSandbox(null);
            if (ingress!=null) ingress.close();
            PrivatePixMap.clear();
            worker.shutdown();
            if (!worker.awaitTermination(20,TimeUnit.SECONDS)) throw new TimeoutException("worker draining");
            pix.close();
            current=null;
        }
    }
}
