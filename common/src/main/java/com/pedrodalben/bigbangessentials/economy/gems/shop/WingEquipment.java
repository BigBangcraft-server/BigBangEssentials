package com.pedrodalben.bigbangessentials.economy.gems.shop;

import java.util.UUID;

/** Server thread. Consult only the verified in-memory head provider, never the store or inventory. */
public final class WingEquipment {
    private WingEquipment() {}

    public static boolean conflicts(UUID id) {
        if (!Boolean.getBoolean("bigbangessentials.gems.headXp.enabled")
                || !Boolean.getBoolean("bigbangessentials.gems.headXp.preview23")) return false;
        for (String skill : HeadSkillXp.SKILLS.values()) {
            if (HeadSkillXp.percent(id, skill) > 0 || HeadSkillXp.practicePercent(id, skill) > 0) return true;
        }
        return false;
    }
}
