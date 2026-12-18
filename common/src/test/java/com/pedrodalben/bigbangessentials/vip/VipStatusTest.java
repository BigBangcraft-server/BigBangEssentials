package com.pedrodalben.bigbangessentials.vip;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class VipStatusTest {
    @TempDir Path directory;

    @Test void reportsActualRemainingTimeAndSharedRepairCount() throws Exception {
        var id = UUID.randomUUID();
        var ledger = new VipUsageLedger(directory, ZoneId.of("America/Sao_Paulo"));
        var now = Instant.parse("2026-12-18T20:00:00Z");
        ledger.recordSuccess(id, "feed", now.minusSeconds(60).toEpochMilli());
        ledger.recordRepair(id, now);
        var status = VipStatus.snapshot(ledger, id, VipBenefitPolicy.forPlans(true, true, true), now);
        assertEquals(240_000L, status.get("feed"));
        assertEquals(0L, status.get("pokeheal"));
        assertEquals(0L, status.get("pokemon_pc"));
        assertEquals(4L, status.get("repairs_remaining"));
        assertEquals(5L, status.get("repairs_limit"));
        assertTrue(VipStatus.snapshot(ledger, id, VipBenefitPolicy.forPlans(false, false, false), now).isEmpty());
    }
}
