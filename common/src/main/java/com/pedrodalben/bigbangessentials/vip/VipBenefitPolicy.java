package com.pedrodalben.bigbangessentials.vip;

/** Best currently active plan wins; usage history is independent of the selected plan. */
public record VipBenefitPolicy(long commonCooldownMillis, long pcCooldownMillis,
                               int dailyRepairs, int marketExtra) {
    public static VipBenefitPolicy forPlans(boolean mare, boolean farol, boolean aurora) {
        if (aurora) return new VipBenefitPolicy(300_000L, 120_000L, 5, 10);
        if (farol) return new VipBenefitPolicy(900_000L, 600_000L, 2, 5);
        if (mare) return new VipBenefitPolicy(1_800_000L, -1L, 0, 2);
        return new VipBenefitPolicy(-1L, -1L, 0, 0);
    }
}
