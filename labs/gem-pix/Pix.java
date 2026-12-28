package com.pedrodalben.bigbangessentials.economy.gems.pix;

import java.io.*;
import java.sql.*;
import java.time.Clock;
import java.util.*;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemCreditRequest;

/** One serialized worker per private SQLite file. No database lock during network I/O. */
final class Pix implements AutoCloseable {
    record Pack(String sku, int gems, int cents) {
        String label() { return "%d gemas • R$ %d,%02d".formatted(gems,cents/100,cents%100); }
    }
    record Ticket(String id, UUID owner, Pack pack, long created, long deadline, String order,
                  String payment, String state, String tx, int referenceVersion) {
        String reference() {
            return switch(referenceVersion) {
                case 0 -> id; // Original UUID, including retries after a lost create response.
                case 1 -> "GEM"+id.replace("-","");
                default -> throw new IllegalStateException("unsupported order reference");
            };
        }
    }
    record Screen(Ticket ticket, String qr) {
        public String toString() { return ticket.state; }
    }
    static final class CreditRefused extends Exception {}
    interface Ledger { UUID credit(GemCreditRequest request) throws Exception; }
    private final Connection db;
    private final Orders orders;
    private final Ledger ledger;
    private final Clock clock;
    final List<Pack> packs;

    static List<Pack> read(Reader input) throws IOException {
        var p = new Properties();
        p.load(input);
        if (!"false".equals(p.getProperty("enabled")) || !"false".equals(p.getProperty("approved")) || p.size()!=7)
            throw new IllegalArgumentException("sandbox only");
        List<Pack> list = new ArrayList<>();
        for (int i=1;i<=5;i++) {
            String sku = "p"+i, raw = p.getProperty(sku,"");
            if (!raw.matches("[1-9][0-9]{0,6},[1-9][0-9]{0,6}")) throw new IllegalArgumentException();
            var values = raw.split(",");
            var pack = new Pack(sku,Integer.parseInt(values[0]),Integer.parseInt(values[1]));
            if (!list.isEmpty()) {
                var prev = list.getLast();
                if (pack.cents<=prev.cents || (long)pack.cents*prev.gems >= (long)prev.cents*pack.gems)
                    throw new IllegalArgumentException("preço unitário");
            }
            list.add(pack);
        }
        return List.copyOf(list);
    }

    Pix(Connection db, Orders orders, Ledger ledger, Clock clock, Reader config) throws Exception {
        this.db=db;
        this.orders=orders;
        this.ledger=ledger;
        this.clock=clock;
        packs=read(config);
        try (Statement s=db.createStatement()) {
            s.execute("PRAGMA synchronous=FULL");
            s.execute("""
                CREATE TABLE IF NOT EXISTS pix(
                id TEXT PRIMARY KEY, owner TEXT NOT NULL, sku TEXT NOT NULL, gems INTEGER NOT NULL,
                cents INTEGER NOT NULL, created INTEGER NOT NULL, deadline INTEGER NOT NULL,
                ord TEXT COLLATE NOCASE UNIQUE, payment TEXT UNIQUE, state TEXT NOT NULL, tx TEXT UNIQUE)
                """);
            // Preserve historical references. A new intent and its format are persisted atomically.
            try(var columns=s.executeQuery("SELECT 1 FROM pragma_table_info('pix') WHERE name='ref_version'")) {
                if(!columns.next()) {
                    try(var migration=db.createStatement()) {
                        migration.execute("ALTER TABLE pix ADD COLUMN ref_version INTEGER NOT NULL DEFAULT 0 CHECK(ref_version IN (0,1))");
                    }
                }
            }
            s.execute("""
                CREATE TRIGGER IF NOT EXISTS freeze_reference BEFORE UPDATE OF ref_version ON pix
                BEGIN SELECT RAISE(ABORT,'immutable reference'); END
                """);
            s.execute("CREATE UNIQUE INDEX IF NOT EXISTS active ON pix(owner) WHERE state NOT IN ('CLOSED','DONE','REVERSAL','REVIEW')");
            s.execute("""
                CREATE TRIGGER IF NOT EXISTS freeze BEFORE UPDATE OF id,owner,sku,gems,cents,created ON pix
                BEGIN SELECT RAISE(ABORT,'immutable quote'); END
                """);
            s.execute("""
                CREATE TRIGGER IF NOT EXISTS blocked BEFORE INSERT ON pix
                WHEN EXISTS (SELECT 1 FROM pix WHERE owner=new.owner AND state IN ('REVIEW','REVERSAL'))
                BEGIN SELECT RAISE(ABORT,'review required'); END
                """);
            s.execute("""
                CREATE TRIGGER IF NOT EXISTS binding BEFORE UPDATE OF ord,payment ON pix
                WHEN old.ord IS NOT NULL OR old.payment IS NOT NULL
                BEGIN SELECT RAISE(ABORT,'immutable receipt'); END
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS notifications(
                  id TEXT NOT NULL, request TEXT NOT NULL, first_seen INTEGER NOT NULL, last_seen INTEGER NOT NULL,
                  deliveries INTEGER NOT NULL, PRIMARY KEY(id,request))
                """);
            s.execute("CREATE TABLE IF NOT EXISTS audit(id TEXT, at INTEGER, state TEXT, tx TEXT)");
            s.execute("""
                CREATE TRIGGER IF NOT EXISTS logState AFTER UPDATE OF state ON pix WHEN old.state<>new.state
                BEGIN INSERT INTO audit VALUES(new.id,unixepoch(),new.state,new.tx); END
                """);
            s.execute("""
                CREATE TRIGGER IF NOT EXISTS logCreate AFTER INSERT ON pix
                BEGIN INSERT INTO audit VALUES(new.id,unixepoch(),new.state,NULL); END
                """);
        }
    }

    private void update(String sql, Object... values) throws SQLException {
        try (var s=db.prepareStatement(sql)) {
            int i=0;
            for (Object value:values) s.setObject(++i,value);
            if (s.executeUpdate()!=1) throw new SQLException("stale order");
        }
    }

    private Ticket find(String filter, String value) throws SQLException {
        try (var s=db.prepareStatement("SELECT * FROM pix WHERE "+filter+" ORDER BY rowid DESC LIMIT 1")) {
            s.setString(1,value);
            try (var r=s.executeQuery()) {
                return r.next() ? new Ticket(r.getString(1),UUID.fromString(r.getString(2)),
                    new Pack(r.getString(3),r.getInt(4),r.getInt(5)),r.getLong(6),r.getLong(7),
                    r.getString(8),r.getString(9),r.getString(10),r.getString(11),r.getInt("ref_version")) : null;
            }
        }
    }

    synchronized Ticket latest(UUID owner) throws SQLException { return find("owner=?",owner.toString()); }

    synchronized Ticket history(UUID owner,int index) throws SQLException {
        if (index<0 || index>10000) throw new IllegalArgumentException();
        try (var s=db.prepareStatement("SELECT id FROM pix WHERE owner=? ORDER BY rowid DESC LIMIT 1 OFFSET ?")) {
            s.setString(1,owner.toString());
            s.setInt(2,index);
            try(var r=s.executeQuery()) { return r.next()?find("id=?",r.getString(1)):null; }
        }
    }

    synchronized Screen confirm(UUID owner, UUID intent, Pack pack) throws Exception {
        if (!packs.contains(pack)) throw new IllegalArgumentException("oferta alterada");
        String id=intent.toString();
        Ticket prior=find("id=?",id);
        if (prior==null) {
            long now=clock.instant().getEpochSecond();
            update("INSERT INTO pix(id,owner,sku,gems,cents,created,deadline,state,ref_version) VALUES(?,?,?,?,?,?,?,'NEW',1)",
                id,owner.toString(),pack.sku,pack.gems,pack.cents,now,now+900);
        } else if (!prior.owner.equals(owner) || !prior.pack.equals(pack)) throw new SecurityException();
        return refresh(owner,id,false);
    }

    enum Route { INVALID, VIP, GEMS, UNBOUND, CONFLICT }
    @FunctionalInterface interface VipLookup { boolean owns(String order) throws Exception; }

    synchronized boolean webhook(String id, String request, String signature) throws Exception {
        return switch(dispatch(id,request,signature,order->false)) {
            case INVALID -> false;
            case GEMS -> true;
            default -> throw new Webhook.Unbound();
        };
    }

    // Shared ingress must retain the original signed event for the VIP handler.
    synchronized Route dispatch(String id,String request,String signature,VipLookup vip) throws Exception {
        if (!orders.authentic(id,request,signature,clock.instant().getEpochSecond())) return Route.INVALID;
        Ticket t=find("ord=?",id);
        // An authenticated Order may belong to VIP or arrive before a local bind.
        if (vip.owns(id.toUpperCase(Locale.ROOT))) return t==null ? Route.VIP : Route.CONFLICT;
        if (t==null) return Route.UNBOUND;
        update("""
            INSERT INTO notifications VALUES(?,?,unixepoch(),unixepoch(),1)
            ON CONFLICT(id,request) DO UPDATE SET deliveries=deliveries+1,last_seen=unixepoch()
            """,t.id,request);
        // Retry GET even on redelivery. A previous notification may predate settlement.
        refresh(t.owner,t.id,false);
        return Route.GEMS;
    }

    private Screen save(Ticket t, String state, String tx, String qr) throws SQLException {
        if (!state.equals(t.state))
            update("UPDATE pix SET state=?, tx=? WHERE id=? AND state=?",state,tx,t.id,t.state);
        return new Screen(find("id=?",t.id),qr);
    }

    synchronized Screen refresh(UUID owner, String id, boolean cancel) throws Exception {
        Ticket t=find("id=?",id);
        if (t==null || !t.owner.equals(owner)) throw new SecurityException();
        if (Set.of("REVIEW","REVERSAL").contains(t.state)) return new Screen(t,null);
        try {
            if (t.order==null) {
                if (clock.instant().getEpochSecond()>=t.deadline) return save(t,"REVIEW",null,null);
                Orders.Receipt r=orders.create(t);
                try {
                    update("UPDATE pix SET ord=?,payment=?,deadline=min(deadline,?),state='BOUND' WHERE id=? AND ord IS NULL",
                        r.order(),r.payment(),r.expiry()>0?r.expiry():t.deadline,id);
                } catch (SQLException e) {
                    if (e.getErrorCode()!=19) throw e;
                    return save(t,"REVIEW",null,null);
                }
                t=find("id=?",id);
            }
            Orders.Receipt r=orders.fetch(t,cancel && t.tx==null && !t.state.equals("CREDITING"));
            if (r.state().equals("REVERSAL")) return save(t,"REVERSAL",t.tx,null);
            if (t.tx!=null || t.state.equals("CLOSED")) {
                if (r.state().equals(t.tx!=null?"PAID":"CLOSED")) return new Screen(t,null);
                return save(t,"REVIEW",t.tx,null);
            }
            if (r.state().equals("PAID")) {
                if (r.paid()>clock.instant().getEpochSecond() || r.paid()<t.created || r.paid()>=Math.min(t.deadline,r.expiry()))
                    return save(t,"REVIEW",null,null);
                t=save(t,"CREDITING",null,null).ticket;
                var credit=new GemCreditRequest(owner,t.pack.gems,"pix_sandbox","gem_pack",null,
                    "pix:"+id,t.payment,Map.of("sku",t.pack.sku,"cents",String.valueOf(t.pack.cents),
                    "currency","BRL","order",t.order));
                UUID tx=Objects.requireNonNull(ledger.credit(credit));
                return save(t,"DONE",tx.toString(),null);
            }
            if (t.state.equals("CREDITING")) return save(t,"REVIEW",null,null);
            if (r.state().equals("CLOSED")) return save(t,"CLOSED",null,null);
            if (r.expiry()<t.deadline) {
                update("UPDATE pix SET deadline=? WHERE id=?",r.expiry(),id);
                t=find("id=?",id);
            }
            if (clock.instant().getEpochSecond()>=t.deadline)
                return save(t,"EXPIRED",null,null);
            return save(t,r.state(),null,r.qr());
        } catch (Orders.Mismatch | CreditRefused e) {
            return save(t,"REVIEW",t.tx,null);
        }
    }

    synchronized int reconcile() throws SQLException {
        List<String> ids=new ArrayList<>();
        try (var s=db.createStatement(); var r=s.executeQuery(
                "SELECT id FROM pix WHERE state NOT IN ('REVIEW','REVERSAL','CLOSED') ORDER BY rowid")) {
            while (r.next()) ids.add(r.getString(1));
        }
        int errors=0;
        for (String id:ids) {
            try { refresh(find("id=?",id).owner,id,false); }
            catch (Exception e) { errors++; }
        }
        return errors;
    }

    public synchronized void close() throws SQLException { db.close(); }
}
