package com.pedrodalben.bigbangessentials.economy.gems.shop;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WingEquipmentTest {
    @Test void onlyTheWearersActiveSkillConflicts() {
        String prefix = "bigbangessentials.gems.headXp.";
        UUID owner = UUID.randomUUID();
        try {
            HeadSkillXp.bind(id -> id.equals(owner) ? "head_lamp" : null);
            assertFalse(WingEquipment.conflicts(owner));
            System.setProperty(prefix + "enabled", "true");
            System.setProperty(prefix + "preview23", "true");
            assertTrue(WingEquipment.conflicts(owner));
            assertFalse(WingEquipment.conflicts(UUID.randomUUID()));
            System.setProperty(prefix + "head_lamp", "0");
            assertFalse(WingEquipment.conflicts(owner));
            HeadSkillXp.bind(id -> id.equals(owner) ? "head_gala" : null);
            assertFalse(WingEquipment.conflicts(owner));
            System.setProperty("bigbangskills.headPractice.enabled", "true");
            assertTrue(WingEquipment.conflicts(owner));
            assertFalse(WingEquipment.conflicts(UUID.randomUUID()));
        } finally {
            System.clearProperty("bigbangskills.headPractice.enabled");
            HeadSkillXp.bind(id -> null);
            for (String suffix : new String[]{"enabled", "preview23", "head_lamp"})
                System.clearProperty(prefix + suffix);
        }
    }
}
