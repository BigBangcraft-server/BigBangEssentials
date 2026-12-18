package com.pedrodalben.bigbangessentials.vip;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Read-only state for in-game interfaces; values are milliseconds except repairs. */
public final class VipStatus {
    private VipStatus() {}

    static Map<String, Long> snapshot(VipUsageLedger ledger, UUID player, VipBenefitPolicy policy, Instant now)
        throws IOException {
        if (policy.commonCooldownMillis() < 0) return Map.of();
        Map<String, Long> values = new LinkedHashMap<>();
        for (String action : new String[] { "feed", "pokeheal", "back" }) {
            values.put(action, ledger.remainingMillis(player, action, now.toEpochMilli(), policy.commonCooldownMillis()));
        }
        if (policy.pcCooldownMillis() >= 0) {
            values.put("pokemon_pc", ledger.remainingMillis(player, "pokemon_pc", now.toEpochMilli(), policy.pcCooldownMillis()));
        }
        values.put("repairs_remaining", (long) Math.max(0, policy.dailyRepairs() - ledger.repairsUsed(player, now)));
        values.put("repairs_limit", (long) policy.dailyRepairs());
        return Map.copyOf(values);
    }
}
