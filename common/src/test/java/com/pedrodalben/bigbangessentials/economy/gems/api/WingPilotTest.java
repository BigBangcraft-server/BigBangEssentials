package com.pedrodalben.bigbangessentials.economy.gems.api;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import static org.junit.jupiter.api.Assertions.*;

@Isolated
public class WingPilotTest {
    @Test public void optionalAllowlist() {
        String flag = "bigbangessentials.content.wingPilot";
        String old = System.clearProperty(flag);
        try {
            assertFalse(GemsApi.allowsWingOverlay(1,"wing_01"));
            System.setProperty(flag,"true");
            assertTrue(GemsApi.allowsWingOverlay(1,"wing_01"));
            assertFalse(GemsApi.allowsWingOverlay(2,"wing_01"));
            assertFalse(GemsApi.allowsWingOverlay(1,"wing_02"));
            assertFalse(GemsApi.allowsWingOverlay(1,null));
            assertFalse(GemsApi.isWing("wing_16"));
        } finally {
            if (old == null) System.clearProperty(flag);
            else System.setProperty(flag,old);
        }
    }
}
