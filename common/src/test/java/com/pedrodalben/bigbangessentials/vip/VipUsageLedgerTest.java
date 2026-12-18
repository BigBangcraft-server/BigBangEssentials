package com.pedrodalben.bigbangessentials.vip;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class VipUsageLedgerTest {
    @TempDir Path directory;
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @Test void cooldownAndRepairsSurviveRecreationAndFollowLocalMidnight() throws Exception {
        UUID player = UUID.randomUUID();
        var ledger = new VipUsageLedger(directory, SAO_PAULO);
        var beforeMidnight = Instant.parse("2026-12-19T02:59:00Z");
        ledger.recordSuccess(player, "feed", beforeMidnight.toEpochMilli());
        ledger.recordRepair(player, beforeMidnight);
        ledger.recordRepair(player, beforeMidnight);
        var restarted = new VipUsageLedger(directory, SAO_PAULO);
        assertEquals(240_000, restarted.remainingMillis(player, "feed", beforeMidnight.plusSeconds(60).toEpochMilli(), 300_000));
        assertEquals(2, restarted.repairsUsed(player, beforeMidnight));
        assertEquals(0, restarted.repairsUsed(player, beforeMidnight.plusSeconds(60)));
    }

    @Test void corruptDataIsRejectedRatherThanResettingLimits() throws Exception {
        UUID player = UUID.randomUUID();
        Files.writeString(directory.resolve(player + ".json"), "not-json");
        var ledger = new VipUsageLedger(directory, SAO_PAULO);
        assertThrows(java.io.IOException.class, () -> ledger.remainingMillis(player, "feed", 1000, 500));
    }

    @Test void cooldownUsesLastSuccessAcrossPlanChangesAndFailedActionsDoNotCount() throws Exception {
        UUID player = UUID.randomUUID();
        var ledger = new VipUsageLedger(directory, SAO_PAULO);
        assertEquals(VipUsageLedger.Status.ACTION_FAILED,
            ledger.useCooldown(player, "feed", 1000, 1_800_000, () -> false).status());
        assertEquals(VipUsageLedger.Status.SUCCESS,
            ledger.useCooldown(player, "feed", 1000, 1_800_000, () -> true).status());
        var restarted = new VipUsageLedger(directory, SAO_PAULO);
        AtomicBoolean called = new AtomicBoolean();
        var blocked = restarted.useCooldown(player, "feed", 61_000, 300_000, () -> {
            called.set(true);
            return true;
        });
        assertEquals(VipUsageLedger.Status.COOLDOWN, blocked.status());
        assertEquals(240_000, blocked.remainingMillis());
        assertFalse(called.get());
        assertEquals(VipUsageLedger.Status.SUCCESS,
            restarted.useCooldown(player, "feed", 301_000, 300_000, () -> true).status());
    }

    @Test void dailyRepairLimitIsSharedBetweenPlansAndFailedRepairsAreRefunded() throws Exception {
        UUID player = UUID.randomUUID();
        var ledger = new VipUsageLedger(directory, SAO_PAULO);
        var now = Instant.parse("2026-12-19T02:59:00Z");
        assertEquals(VipUsageLedger.Status.ACTION_FAILED, ledger.useRepair(player, now, 2, () -> false).status());
        assertEquals(VipUsageLedger.Status.SUCCESS, ledger.useRepair(player, now, 2, () -> true).status());
        assertEquals(VipUsageLedger.Status.SUCCESS, ledger.useRepair(player, now, 2, () -> true).status());
        assertEquals(VipUsageLedger.Status.LIMIT_REACHED, ledger.useRepair(player, now, 2, () -> true).status());
        var restarted = new VipUsageLedger(directory, SAO_PAULO);
        assertEquals(VipUsageLedger.Status.SUCCESS, restarted.useRepair(player, now, 5, () -> true).status());
        assertEquals(3, restarted.repairsUsed(player, now));
        assertEquals(VipUsageLedger.Status.SUCCESS, restarted.useRepair(player, now.plusSeconds(60), 2, () -> true).status());
        assertEquals(1, restarted.repairsUsed(player, now.plusSeconds(60)));
    }

    @Test void persistenceFailureDoesNotRunActionAndExceptionKeepsReservation() throws Exception {
        UUID player = UUID.randomUUID();
        var unavailable = directory.resolve("not-a-directory");
        Files.writeString(unavailable, "file");
        AtomicBoolean called = new AtomicBoolean();
        var failingLedger = new VipUsageLedger(unavailable, SAO_PAULO);
        assertThrows(java.io.IOException.class, () -> failingLedger.useCooldown(player, "feed", 1000, 500, () -> {
            called.set(true);
            return true;
        }));
        assertFalse(called.get());

        var ledger = new VipUsageLedger(directory, SAO_PAULO);
        assertThrows(IllegalStateException.class, () -> ledger.useCooldown(player, "feed", 1000, 500, () -> {
            throw new IllegalStateException("outcome unknown");
        }));
        assertEquals(500, new VipUsageLedger(directory, SAO_PAULO).remainingMillis(player, "feed", 1000, 500));
    }
}
