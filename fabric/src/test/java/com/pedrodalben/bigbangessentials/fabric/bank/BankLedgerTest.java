package com.pedrodalben.bigbangessentials.fabric.bank;

import com.pedrodalben.bigbangessentials.api.economy.EconomyOperationFingerprint;
import com.pedrodalben.bigbangessentials.api.economy.EconomyOperationReceipt;
import com.pedrodalben.bigbangessentials.api.economy.EconomyOperationStatus;
import com.pedrodalben.bigbangessentials.config.ConfigManager;
import com.pedrodalben.bigbangessentials.database.api.DatabaseAPI;
import com.pedrodalben.bigbangessentials.economy.managers.EconomyManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.pedrodalben.bigbangessentials.fabric.bank.BankLedger.State.*;
import static org.junit.jupiter.api.Assertions.*;

class BankLedgerTest {
    private static final Instant NOW = Instant.parse("2026-12-13T02:59:30Z");
    private static final BankPolicy POLICY = new BankPolicy(true, new BigDecimal("1.257"), 1, 100, 100);
    @TempDir Path temp;

    @Test
    void configurationIsOffUntilEnabledAndQuoteRoundsDownAndExpiresAtSaoPauloMidnight() throws Exception {
        Path config = temp.resolve("bank.json");
        assertFalse(BankPolicy.load(config).enabled());
        Files.writeString(config, Files.readString(config).replace("false", "true"));
        assertTrue(BankPolicy.load(config).enabled());

        var quote = quote(UUID.randomUUID(), 3, NOW);
        assertEquals(new BigDecimal("3.77"), quote.coins());
        assertEquals(LocalDate.of(2026, 12, 12), quote.day());
        assertTrue(quote.validAt(NOW.plusSeconds(29)));
        assertFalse(quote.validAt(NOW.plusSeconds(30)));
        var tiny = new BankPolicy(true, new BigDecimal("0.001"), 1, 100, 100);
        assertThrows(IllegalArgumentException.class,
                () -> tiny.quote(quote.player(), 1, 2, BigDecimal.TEN, NOW));
        assertThrows(IllegalArgumentException.class,
                () -> POLICY.quote(quote.player(), 100, 2, BigDecimal.TEN, NOW));
        assertFalse(quote(quote.player(), 3, NOW.plusSeconds(30)).validAt(NOW.plusSeconds(120)));
    }

    @Test
    void exchangeLimitUsesTheLowestOfBalanceTransactionLimitAndRemainingDailyQuota() {
        var policy = new BankPolicy(true, BigDecimal.ONE, 1, 100, 300);
        assertEquals(0, policy.available(BigInteger.ZERO, 0));
        assertEquals(3, policy.available(BigInteger.valueOf(3), 0));
        assertEquals(100, policy.available(BigInteger.TEN.pow(30), 0));
        assertEquals(5, policy.available(BigInteger.valueOf(80), 295));
        assertEquals(0, policy.available(BigInteger.valueOf(80), 300));
    }

    @Test
    void concurrentConfirmationsCreateExactlyOneReservationAndDayIsScopedByUuid() throws Exception {
        try (var db = new BankLedger(temp.resolve("bank.sqlite")); var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var player = UUID.randomUUID();
            var original = quote(player, 100, NOW);
            var different = quote(player, 1, NOW);
            var start = new CountDownLatch(1);
            Callable<BankLedger.Reservation> sameRequest = () -> {
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return db.reserve(original, POLICY.daily(), NOW);
            };
            var first = pool.submit(sameRequest);
            var second = pool.submit(sameRequest);
            start.countDown();
            assertNotEquals(first.get(5, TimeUnit.SECONDS).created(), second.get(5, TimeUnit.SECONDS).created());
            assertThrows(BankLedger.Rejected.class, () -> db.reserve(different, POLICY.daily(), NOW));

            var debit = db.arm(db.entry(original.id()), BigInteger.valueOf(105));
            var credited = db.transition(debit, DEBITED, "bank", "verified debit", null);
            db.transition(credited, COMPLETED, "bank", "verified credit", UUID.randomUUID().toString());
            assertThrows(BankLedger.Rejected.class, () -> db.reserve(different, POLICY.daily(), NOW));
            assertEquals(100, db.account(player, original.day()).used());

            assertTrue(db.reserve(quote(UUID.randomUUID(), 100, NOW), POLICY.daily(), NOW).created());
            var tomorrow = NOW.plusSeconds(30);
            assertTrue(db.reserve(quote(player, 100, tomorrow), POLICY.daily(), tomorrow).created());
        }
    }

    @Test
    void insufficientBalanceCancelsWithoutHoldingQuotaOrCreatingCredit() throws Exception {
        try (var db = new BankLedger(temp.resolve("bank.sqlite"))) {
            var quote = quote(UUID.randomUUID(), 100, NOW);
            var pending = db.reserve(quote, POLICY.daily(), NOW).entry();
            assertThrows(IllegalArgumentException.class, () -> db.arm(pending, BigInteger.valueOf(99)));
            db.transition(pending, CANCELLED, "bank", "saldo insuficiente", null);
            assertEquals(0, db.account(quote.player(), quote.day()).used());
            assertNull(db.account(quote.player(), quote.day()).pending());
            assertTrue(db.queue(DEBITED, 0).isEmpty());
            assertFalse(db.reserve(quote, POLICY.daily(), NOW).created());
        }
    }

    @Test
    void interruptionCancelsUntouchedIntentQuarantinesUnknownDebitAndResumesKnownDebit() throws Exception {
        Path file = temp.resolve("bank.sqlite");
        var untouched = quote(UUID.randomUUID(), 6, NOW);
        var ambiguous = quote(UUID.randomUUID(), 5, NOW);
        var confirmed = quote(UUID.randomUUID(), 4, NOW);
        try (var db = new BankLedger(file)) {
            db.reserve(untouched, POLICY.daily(), NOW);
            db.arm(db.reserve(ambiguous, POLICY.daily(), NOW).entry(), BigInteger.TEN);
            var known = db.arm(db.reserve(confirmed, POLICY.daily(), NOW).entry(), BigInteger.TEN);
            db.transition(known, DEBITED, "bank", "debit saved", null);
        }
        try (var db = new BankLedger(file)) {
            assertEquals(CANCELLED, db.entry(untouched.id()).state());
            assertEquals(DEBIT_REVIEW, db.entry(ambiguous.id()).state());
            assertEquals(List.of(confirmed.id()), db.queue(DEBITED, 0).stream().map(BankLedger.Entry::id).toList());
            assertThrows(BankLedger.Rejected.class,
                    () -> db.reserve(quote(ambiguous.player(), 1, NOW.plusSeconds(30)), POLICY.daily(), NOW.plusSeconds(30)));
            var review = db.entry(ambiguous.id());
            var confirmedByOperator = db.transition(review, DEBITED, "operator", "independent evidence", null);
            assertNull(db.transition(review, CANCELLED, "operator2", "conflicting evidence", null));
            assertEquals(DEBITED, confirmedByOperator.state());
            assertEquals("operator", db.audit(review.id(), 0).getFirst().actor());
        }
    }

    @Test
    void creditReceiptMustIdentifyTheSameCompletedOperationAndNewKeyRequiresReview() throws Exception {
        try (var db = new BankLedger(temp.resolve("bank.sqlite"))) {
            var quote = quote(UUID.randomUUID(), 10, NOW);
            var armed = db.arm(db.reserve(quote, POLICY.daily(), NOW).entry(), BigInteger.TEN);
            var ready = db.transition(armed, DEBITED, "bank", "debit saved", null);
            var creditReceipt = UUID.randomUUID();
            var fingerprint = EconomyOperationFingerprint.of(quote.player(), "CREDIT", quote.coins(), "money",
                    "bank", quote.id().toString(),
                    Map.of("source", "bank", "reference", quote.id().toString(), "cobbledollars", "10"));
            var valid = new EconomyOperationReceipt(creditReceipt, quote.player(), quote.coins(),
                    EconomyOperationStatus.COMPLETED, BigDecimal.ZERO, quote.coins(), ready.key(), fingerprint);
            assertTrue(BankCredit.completed(ready, valid.replay()));
            assertFalse(BankCredit.completed(ready, new EconomyOperationReceipt(creditReceipt, quote.player(), quote.coins(),
                    EconomyOperationStatus.COMPLETED, BigDecimal.ZERO, BigDecimal.ZERO, ready.key(), fingerprint)));
            assertFalse(BankCredit.completed(ready, new EconomyOperationReceipt(creditReceipt, quote.player(), quote.coins(),
                    EconomyOperationStatus.COMPLETED, BigDecimal.ZERO, quote.coins(), ready.key(), "wrong")));
            assertThrows(BankLedger.Rejected.class,
                    () -> db.restartCredit(ready, "operator", "invalid restart", creditReceipt.toString()));
            var review = db.transition(ready, CREDIT_REVIEW, "bank", "rejected", creditReceipt.toString());
            var secondAttempt = db.restartCredit(review, "operator", "new attempt", creditReceipt.toString());
            assertEquals(ready.key() + ":2", secondAttempt.key());
            assertFalse(BankCredit.completed(secondAttempt, valid));
            assertNull(db.transition(ready, COMPLETED, "bank", "stale callback", valid.id().toString()));
        }
    }

    @Test
    void cashExchangeStaysUnavailableWhenReloadedConfigAndActiveBackendDisagree() {
        var economy = Mockito.mock(EconomyManager.class);
        try (var db = Mockito.mockStatic(DatabaseAPI.class);
             var config = Mockito.mockStatic(ConfigManager.class);
             var manager = Mockito.mockStatic(EconomyManager.class)) {
            db.when(DatabaseAPI::isAvailable).thenReturn(true);
            config.when(ConfigManager::getEconomyBackend).thenReturn("DATABASE");
            manager.when(EconomyManager::getInstance).thenReturn(economy);
            Mockito.when(economy.isEnabled()).thenReturn(true);
            Mockito.when(economy.isDatabaseBacked()).thenReturn(false, true);
            assertFalse(BankCredit.available());
            assertTrue(BankCredit.available());
        }
    }

    private static BankPolicy.Quote quote(UUID player, long amount, Instant at) {
        return POLICY.quote(player, amount, 2, BigDecimal.valueOf(1000), at);
    }
}
