package com.pedrodalben.bigbangessentials.vip;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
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
}
