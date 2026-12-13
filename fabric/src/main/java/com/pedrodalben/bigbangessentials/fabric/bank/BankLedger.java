package com.pedrodalben.bigbangessentials.fabric.bank;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class BankLedger implements AutoCloseable {
    enum State {
        INTENT("Preparando"), DEBITING("Verificando débito"), DEBIT_REVIEW("Débito em conciliação"),
        DEBITED("Aguardando coins"), CREDIT_REVIEW("Crédito em conciliação"),
        COMPLETED("Concluída"), CANCELLED("Cancelada");

        final String label;

        State(String label) {
            this.label = label;
        }
    }

    record Entry(UUID id, UUID player, long amount, BigDecimal rate, BigDecimal coins, LocalDate day, State state,
                 String before, String after, int creditAttempt, String receipt, String detail, long createdAt) {
        String key() {
            return "bank:exchange:" + id + (creditAttempt == 1 ? "" : ":" + creditAttempt);
        }
    }

    record Reservation(Entry entry, boolean created) {}
    record Account(long used, Entry pending, boolean completed) {}
    record Event(long when, State from, State to, String actor, String detail, String receipt) {}

    private static final String ACTIVE = "('INTENT','DEBITING','DEBIT_REVIEW','DEBITED','CREDIT_REVIEW')";
    private static final String SYSTEM = "bank";
    private final Connection db;

    BankLedger(Path path) throws SQLException {
        db = DriverManager.getConnection("jdbc:sqlite:" + path.toAbsolutePath());
        try (var sql = db.createStatement()) {
            sql.execute("PRAGMA busy_timeout=5000");
            sql.execute("PRAGMA journal_mode=DELETE");
            sql.execute("PRAGMA synchronous=EXTRA");
            sql.execute("PRAGMA foreign_keys=ON");
            sql.execute("""
                    CREATE TABLE IF NOT EXISTS bank_exchange (
                      id TEXT PRIMARY KEY, player TEXT NOT NULL, amount INTEGER NOT NULL CHECK (amount > 0),
                      rate TEXT NOT NULL, coins TEXT NOT NULL, day TEXT NOT NULL, state TEXT NOT NULL,
                      balance_before TEXT, balance_after TEXT, receipt TEXT, detail TEXT NOT NULL,
                      credit_attempt INTEGER NOT NULL DEFAULT 1,
                      created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL
                    )
                    """);
            sql.execute("CREATE UNIQUE INDEX IF NOT EXISTS bank_account_lock ON bank_exchange(player) WHERE state IN " + ACTIVE);
            sql.execute("CREATE INDEX IF NOT EXISTS bank_history ON bank_exchange(player,created_at DESC,id DESC)");
            sql.execute("CREATE INDEX IF NOT EXISTS bank_daily ON bank_exchange(player,day,state)");
            sql.execute("CREATE INDEX IF NOT EXISTS bank_queue ON bank_exchange(state,updated_at,id)");
            sql.execute("""
                    CREATE TABLE IF NOT EXISTS bank_audit (
                      seq INTEGER PRIMARY KEY, exchange_id TEXT NOT NULL REFERENCES bank_exchange(id),
                      at INTEGER NOT NULL, old_state TEXT, new_state TEXT NOT NULL, actor TEXT NOT NULL,
                      detail TEXT NOT NULL, coin_receipt TEXT
                    )
                    """);
            sql.execute("CREATE INDEX IF NOT EXISTS bank_audit_history ON bank_audit(exchange_id,seq DESC)");
            recover();
        } catch (SQLException | RuntimeException e) {
            try {
                db.close();
            } catch (SQLException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    private void recover() throws SQLException {
        transaction(() -> {
            recover(State.INTENT, State.CANCELLED, "Encerramento anterior ao preparo do débito");
            recover(State.DEBITING, State.DEBIT_REVIEW, "Interrupção durante o débito. Exige prova externa.");
            return null;
        });
    }

    private void recover(State from, State to, String detail) throws SQLException {
        long now = System.currentTimeMillis();
        update("""
                INSERT INTO bank_audit(exchange_id,at,old_state,new_state,actor,detail)
                SELECT id,?,state,?,?,? FROM bank_exchange WHERE state=?
                """, now, to, SYSTEM, detail, from);
        update("UPDATE bank_exchange SET state=?,detail=?,updated_at=? WHERE state=?", to, detail, now, from);
    }

    synchronized Reservation reserve(BankPolicy.Quote quote, long limit, Instant now) throws SQLException {
        if (!quote.validAt(now)) throw new Rejected("A cotação expirou. Selecione o valor novamente.");
        return transaction(() -> {
            Entry existing = entry(quote.id());
            if (existing != null) {
                if (!quote.player().equals(existing.player())) throw new Rejected("Cotação de outra conta.");
                return new Reservation(existing, false);
            }
            Entry pending = pending(quote.player());
            if (pending != null) {
                throw new Rejected("A conta possui a troca pendente " + pending.id() + ".");
            }
            long used = used(quote.player(), quote.day());
            if (quote.amount() > Math.max(0, limit - used)) {
                throw new Rejected("O limite diário restante é " + Math.max(0, limit - used) + " CobbleDollars.");
            }
            String detail = "Cotação confirmada pelo jogador";
            long time = now.toEpochMilli();
            update("""
                    INSERT INTO bank_exchange(id,player,amount,rate,coins,day,state,detail,created_at,updated_at)
                    VALUES(?,?,?,?,?,?,?,?,?,?)
                    """, quote.id(), quote.player(), quote.amount(), quote.rate().toPlainString(),
                    quote.coins().toPlainString(), quote.day(), State.INTENT, detail, time, time);
            audit(quote.id(), time, null, State.INTENT, quote.player().toString(), detail, null);
            return new Reservation(entry(quote.id()), true);
        });
    }

    synchronized Entry arm(Entry entry, BigInteger before) throws SQLException {
        BigInteger after = before.subtract(BigInteger.valueOf(entry.amount()));
        if (after.signum() < 0) throw new IllegalArgumentException("Saldo insuficiente para preparar débito");
        return transition(entry, State.DEBITING, SYSTEM, "Salvo o saldo esperado antes do débito",
                before.toString(), after.toString(), null, 0);
    }

    synchronized Entry transition(Entry entry, State next, String actor, String detail, String receipt) throws SQLException {
        return transition(entry, next, actor, detail, null, null, receipt, 0);
    }

    synchronized Entry restartCredit(Entry entry, String actor, String detail, String rejectedReceipt) throws SQLException {
        if (entry.state() != State.CREDIT_REVIEW || entry.creditAttempt() == Integer.MAX_VALUE) {
            throw new Rejected("O recibo não pode ser retomado.");
        }
        return transition(entry, State.DEBITED, actor, detail, null, null, rejectedReceipt, 1);
    }

    private Entry transition(Entry entry, State next, String actor, String detail,
                             String before, String after, String receipt, int incrementAttempt) throws SQLException {
        long now = System.currentTimeMillis();
        return transaction(() -> {
            int updated = update("""
                    UPDATE bank_exchange SET state=?,detail=?,balance_before=COALESCE(?,balance_before),
                    balance_after=COALESCE(?,balance_after),receipt=COALESCE(?,receipt),
                    updated_at=?,credit_attempt=credit_attempt+?
                    WHERE id=? AND state=? AND credit_attempt=?
                    """, next, detail, before, after, receipt, now, incrementAttempt, entry.id(), entry.state(), entry.creditAttempt());
            if (updated == 0) return null;
            audit(entry.id(), now, entry.state(), next, actor, detail, receipt);
            return entry(entry.id());
        });
    }

    synchronized void deferCredit(Entry entry, String reason) throws SQLException {
        if (reason.equals(entry.detail())) {
            update("UPDATE bank_exchange SET updated_at=? WHERE id=? AND state=? AND credit_attempt=?",
                    System.currentTimeMillis(), entry.id(), entry.state(), entry.creditAttempt());
        } else {
            transition(entry, State.DEBITED, SYSTEM, reason, null);
        }
    }

    synchronized Account account(UUID player, LocalDate day) throws SQLException {
        return new Account(used(player, day), pending(player),
                !entries("WHERE player=? AND state='COMPLETED' LIMIT 1", player).isEmpty());
    }

    synchronized Entry entry(UUID id) throws SQLException {
        return entries("WHERE id=?", id).stream().findFirst().orElse(null);
    }

    synchronized List<Entry> history(UUID player, long offset) throws SQLException {
        return entries("WHERE player=? ORDER BY created_at DESC,id DESC LIMIT 19 OFFSET ?", player, offset);
    }

    synchronized List<Entry> queue(State state, long offset) throws SQLException {
        return entries("WHERE state=? ORDER BY updated_at,id LIMIT 16 OFFSET ?", state, offset);
    }

    synchronized List<Event> audit(UUID id, long offset) throws SQLException {
        List<Event> events = new ArrayList<>();
        try (var s = statement("""
                SELECT at,old_state,new_state,actor,detail,coin_receipt FROM bank_audit
                WHERE exchange_id=? ORDER BY seq DESC LIMIT 12 OFFSET ?
                """, id, offset); var rows = s.executeQuery()) {
            while (rows.next()) {
                String from = rows.getString(2);
                events.add(new Event(rows.getLong(1), from == null ? null : State.valueOf(from),
                        State.valueOf(rows.getString(3)), rows.getString(4), rows.getString(5), rows.getString(6)));
            }
        }
        return List.copyOf(events);
    }

    private List<Entry> entries(String filter, Object... values) throws SQLException {
        List<Entry> result = new ArrayList<>();
        try (var s = statement("SELECT * FROM bank_exchange " + filter, values); var rows = s.executeQuery()) {
            while (rows.next()) result.add(map(rows));
        }
        return List.copyOf(result);
    }

    private Entry pending(UUID player) throws SQLException {
        return entries("WHERE player=? AND state IN " + ACTIVE, player).stream().findFirst().orElse(null);
    }

    private long used(UUID player, LocalDate day) throws SQLException {
        try (var s = statement("""
                SELECT COALESCE(SUM(amount),0) FROM bank_exchange
                WHERE player=? AND day=? AND state<>'CANCELLED'
                """, player, day); var rows = s.executeQuery()) {
            return rows.getLong(1);
        }
    }

    private static Entry map(ResultSet rows) throws SQLException {
        return new Entry(UUID.fromString(rows.getString("id")), UUID.fromString(rows.getString("player")),
                rows.getLong("amount"), new BigDecimal(rows.getString("rate")), new BigDecimal(rows.getString("coins")),
                LocalDate.parse(rows.getString("day")), State.valueOf(rows.getString("state")),
                rows.getString("balance_before"), rows.getString("balance_after"), rows.getInt("credit_attempt"),
                rows.getString("receipt"), rows.getString("detail"), rows.getLong("created_at"));
    }

    private void audit(UUID id, long now, State from, State to, String actor, String detail, String receipt) throws SQLException {
        update("""
                INSERT INTO bank_audit(exchange_id,at,old_state,new_state,actor,detail,coin_receipt) VALUES(?,?,?,?,?,?,?)
                """, id, now, from, to, actor, detail, receipt);
    }

    private int update(String sql, Object... values) throws SQLException {
        try (var s = statement(sql, values)) {
            return s.executeUpdate();
        }
    }

    private PreparedStatement statement(String sql, Object... values) throws SQLException {
        PreparedStatement statement = db.prepareStatement(sql);
        try {
            for (int i = 0; i < values.length; i++) {
                Object value = values[i];
                if (value instanceof Number) statement.setObject(i + 1, value);
                else statement.setString(i + 1, value == null ? null : value.toString());
            }
            return statement;
        } catch (SQLException | RuntimeException e) {
            statement.close();
            throw e;
        }
    }

    private <T> T transaction(SqlWork<T> work) throws SQLException {
        db.setAutoCommit(false);
        try {
            T result = work.run();
            db.commit();
            return result;
        } catch (SQLException | RuntimeException e) {
            try {
                db.rollback();
            } catch (SQLException rollbackError) {
                e.addSuppressed(rollbackError);
            }
            throw e;
        } finally {
            db.setAutoCommit(true);
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        db.close();
    }

    @FunctionalInterface
    private interface SqlWork<T> {
        T run() throws SQLException;
    }

    static final class Rejected extends RuntimeException {
        Rejected(String reason) {
            super(reason);
        }
    }
}
