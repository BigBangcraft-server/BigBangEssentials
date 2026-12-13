package com.pedrodalben.bigbangessentials.jobs.contracts;

import com.pedrodalben.bigbangessentials.jobs.config.JobsConfig;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ContractRewardPolicyTest {
    @Test
    void disabledCoinRewardsApplyToAPersistedSnapshotAndPreserveAllOtherRewards() {
        var contract = new JobContract("previous-season", UUID.randomUUID(), "weekly_grand_master",
                ContractPeriodType.WEEKLY, 1, 1000, ContractStatus.COMPLETED, "{}",
                """
                {"coins":3000,"experience":1500,"journeyFragments":30,"virtualKeyId":"craft_key","virtualKeyAmount":1}
                """, "weekly", 500, null, 0);
        var stored = contract.parseReward();
        assertEquals(3000, stored.coins());
        assertEquals(new ContractReward(0, 1500, 30, "craft_key", 1), stored.applyCoinPolicy(false));
        assertSame(stored, stored.applyCoinPolicy(true));
    }

    @Test
    void existingGlobalConfigurationKeepsCoinRewardsAndNeedsNoAdditionalPermission() {
        var defaults = JobsConfig.GlobalConfig.builder().build();
        assertTrue(defaults.contractCoinRewardsEnabled);
        assertTrue(defaults.contractRequiredPermission.isEmpty());
        var season = JobsConfig.GlobalConfig.builder().contractCoinRewardsEnabled(false)
                .contractRequiredPermission("bigbangessentials.jobs.contracts").build();
        assertFalse(season.contractCoinRewardsEnabled);
        assertEquals("bigbangessentials.jobs.contracts", season.contractRequiredPermission);
    }
}
