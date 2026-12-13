package com.pedrodalben.bigbangessentials.jobs.contracts;

public record ContractReward(
    double coins,
    double experience,
    long journeyFragments,
    String virtualKeyId,
    int virtualKeyAmount
) {
    ContractReward applyCoinPolicy(boolean coinsEnabled) {
        return coinsEnabled ? this : new ContractReward(0, experience, journeyFragments, virtualKeyId, virtualKeyAmount);
    }
}
