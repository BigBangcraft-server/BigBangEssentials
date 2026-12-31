package com.pedrodalben.bigbangessentials.economy.gems.shop;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.parallel.Isolated
class HeadSkillXpTest {
    @Test void requireExactPaidHeadReceiptWithoutChangingOtherSlots() {
        for (String id : HeadSkillXp.SKILLS.keySet()) {
            assertTrue(HeadSkillXp.acceptsReceipt(id, 15));
            for (long amount : new long[]{0, 1, 14, 16})
                assertFalse(HeadSkillXp.acceptsReceipt(id, amount));
        }
        assertFalse(HeadSkillXp.acceptsReceipt("head_unknown", 15));
        assertTrue(HeadSkillXp.acceptsReceipt("wing_01", 50));
        assertTrue(HeadSkillXp.acceptsReceipt("mochila_raio", 25));
        assertFalse(HeadSkillXp.acceptsReceipt("mochila_raio", 24));
        assertFalse(HeadSkillXp.acceptsReceipt("mochila_unknown", 25));
        assertTrue(HeadSkillXp.acceptsReceipt("effects_raio", 20));
        assertFalse(HeadSkillXp.acceptsReceipt("effects_raio", 21));
        assertFalse(HeadSkillXp.acceptsReceipt("effects_unknown", 20));
    }

    @Test void eachSelectionCanOnlyBoostItsOwnSkillAndNeverBothXpChannels() {
        String prefix = "bigbangessentials.gems.headXp.";
        var saved = new HashMap<String,String>();
        for (String key : List.of(prefix+"enabled", prefix+"preview23", "bigbangskills.headPractice.enabled"))
            saved.put(key, System.setProperty(key, "true"));
        try {
            UUID owner = UUID.randomUUID();
            assertEquals(23, new HashSet<>(HeadSkillXp.SKILLS.values()).size());
            HeadSkillXp.SKILLS.forEach((head, target) -> {
                saved.put(prefix+head, System.setProperty(prefix+head, "4"));
                HeadSkillXp.bind(player -> owner.equals(player) ? head : null);
                for (String skill : HeadSkillXp.SKILLS.values()) {
                    boolean practice = Set.of("salvage", "smelting").contains(skill);
                    int rate = target.equals(skill) ? 4 : 0;
                    assertEquals(practice ? 0 : rate, HeadSkillXp.percent(owner, skill));
                    assertEquals(practice ? rate : 0, HeadSkillXp.practicePercent(owner, skill));
                    assertEquals(0, HeadSkillXp.percent(UUID.randomUUID(), skill));
                }
            });
        } finally {
            HeadSkillXp.bind(player -> null);
            saved.forEach((k,v) -> { if (v == null) System.clearProperty(k); else System.setProperty(k,v); });
        }
    }

    @Test void practiceIsSeparateFromNormalRates() {
        String prefix = "bigbangessentials.gems.headXp.";
        String flag = "bigbangskills.headPractice.enabled";
        var saved = new HashMap<String,String>();
        for (String key : List.of(flag, prefix + "preview23", prefix + "enabled", prefix + "head_comet", prefix + "head_gala"))
            saved.put(key, System.getProperty(key));
        try {
            UUID a = UUID.randomUUID(), b = UUID.randomUUID();
            HeadSkillXp.bind(id -> a.equals(id) ? "head_comet" : "head_gala");
            System.setProperty(prefix + "preview23", "true");
            System.setProperty(prefix + "enabled", "true");
            System.setProperty(prefix + "head_comet", "8");
            System.setProperty(prefix + "head_gala", "10");
            System.clearProperty(flag);
            assertEquals(0, HeadSkillXp.practicePercent(a, "smelting"));
            System.setProperty(flag, "true");
            assertEquals(8, HeadSkillXp.practicePercent(a, "smelting"));
            assertEquals(10, HeadSkillXp.practicePercent(b, "salvage"));
            assertEquals(0, HeadSkillXp.practicePercent(b, "smelting"));
            assertEquals(0, HeadSkillXp.practicePercent(a, "salvage"));
            assertEquals(0, HeadSkillXp.practicePercent(a, "mining"));
            assertEquals(0, HeadSkillXp.percent(a, "smelting"));
            assertEquals(0, HeadSkillXp.percent(b, "salvage"));
        } finally {
            HeadSkillXp.bind(id -> null);
            saved.forEach((k, v) -> {
                if (v == null) System.clearProperty(k);
                else System.setProperty(k, v);
            });
        }
    }

    @Test void verifiedSlotOnly() {
        String prefix = "bigbangessentials.gems.headXp.";
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var previous = new HashMap<String,String>();
        for (String key : List.of("enabled","preview23","head_lamp"))
            previous.put(prefix + key, System.getProperty(prefix + key));
        try {
            assertEquals(23, new HashSet<>(HeadSkillXp.SKILLS.values()).size());
            HeadSkillXp.bind(id -> a.equals(id) ? "head_lamp" : null);
            System.setProperty(prefix + "enabled", "false");
            assertEquals(0, HeadSkillXp.percent(a, "mining"));
            System.setProperty(prefix + "enabled", "true");
            System.setProperty(prefix + "preview23", "true");
            System.setProperty(prefix + "head_lamp", "10");
            assertEquals(10, HeadSkillXp.percent(a, "mining"));
            assertEquals(0, HeadSkillXp.percent(a, "repair"));
            assertEquals(0, HeadSkillXp.percent(b, "mining"));
            System.setProperty(prefix + "head_lamp", "5");
            assertEquals(5, HeadSkillXp.percent(a, "mining"));
            for (String bad : List.of("-1", "11", "garbage")) {
                System.setProperty(prefix + "head_lamp", bad);
                assertEquals(0, HeadSkillXp.percent(a, "mining"));
            }
            HeadSkillXp.bind(id -> "head_gala");
            assertEquals(0, HeadSkillXp.percent(a, "salvage"));
            HeadSkillXp.bind(id -> { throw new IllegalStateException(); });
            assertEquals(0, HeadSkillXp.percent(a, "mining"));
        } finally {
            HeadSkillXp.bind(id -> null);
            previous.forEach((key, value) -> {
                if (value == null) System.clearProperty(key);
                else System.setProperty(key, value);
            });
        }
    }
}
