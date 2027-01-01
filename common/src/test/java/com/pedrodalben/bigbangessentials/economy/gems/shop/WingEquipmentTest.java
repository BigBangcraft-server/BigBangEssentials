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
            assertTrue(BenefitReadout.hat(owner).label().isEmpty());
            assertFalse(WingEquipment.conflicts(owner));
            System.setProperty(prefix + "enabled", "true");
            System.setProperty(prefix + "preview23", "true");
            assertEquals("head_lamp", BenefitReadout.hat(owner).id());
            assertTrue(BenefitReadout.hat(owner).label().contains("XP elegível"));
            assertTrue(BenefitReadout.hat(UUID.randomUUID()).label().isEmpty());
            assertTrue(WingEquipment.conflicts(owner));
            assertFalse(WingEquipment.conflicts(UUID.randomUUID()));
            System.setProperty(prefix + "head_lamp", "0");
            assertFalse(WingEquipment.conflicts(owner));
            HeadSkillXp.bind(id -> id.equals(owner) ? "head_gala" : null);
            assertFalse(WingEquipment.conflicts(owner));
            assertTrue(BenefitReadout.hat(owner).label().isEmpty());
            System.setProperty("bigbangskills.headPractice.enabled", "true");
            assertTrue(BenefitReadout.hat(owner).label().contains("prática local"));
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
