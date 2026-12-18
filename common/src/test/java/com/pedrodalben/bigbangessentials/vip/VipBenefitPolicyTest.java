package com.pedrodalben.bigbangessentials.vip;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class VipBenefitPolicyTest {
    @Test void usesProductionGroupNamesAndTheHighestActivePlan() {
        assertEquals(1_800_000L, VipRuntime.policyForGroups(Set.of("bmc_vip_mare_v1")).commonCooldownMillis());
        assertEquals(900_000L, VipRuntime.policyForGroups(Set.of("bmc_vip_mare_v1", "bmc_vip_farol_v1")).commonCooldownMillis());
        assertEquals(300_000L, VipRuntime.policyForGroups(Set.of("bmc_vip_mare_v1", "bmc_vip_farol_v1", "bmc_vip_aurora_v1")).commonCooldownMillis());
        assertEquals(-1L, VipRuntime.policyForGroups(Set.of("default")).commonCooldownMillis());
    }
    @Test void simultaneousPlansUseBestBenefitWithoutAddingRepairs() {
        var none = VipBenefitPolicy.forPlans(false, false, false);
        assertEquals(-1L, none.commonCooldownMillis());
        var mare = VipBenefitPolicy.forPlans(true, false, false);
        assertEquals(1_800_000L, mare.commonCooldownMillis());
        assertEquals(-1L, mare.pcCooldownMillis());
        var farol = VipBenefitPolicy.forPlans(true, true, false);
        assertEquals(900_000L, farol.commonCooldownMillis());
        assertEquals(600_000L, farol.pcCooldownMillis());
        assertEquals(2, farol.dailyRepairs());
        var all = VipBenefitPolicy.forPlans(true, true, true);
        assertEquals(300_000L, all.commonCooldownMillis());
        assertEquals(120_000L, all.pcCooldownMillis());
        assertEquals(5, all.dailyRepairs());
        assertEquals(10, all.marketExtra());
    }
}
