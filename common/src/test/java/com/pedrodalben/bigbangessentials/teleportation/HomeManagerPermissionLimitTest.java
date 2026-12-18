package com.pedrodalben.bigbangessentials.teleportation;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.lang.reflect.Field;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HomeManagerPermissionLimitTest {
    private HomeManager homeManager;
    private UUID playerId;
    private int originalMaxHomesPerPlayer;

    @BeforeEach
    void setUp() throws Exception {
        HomeManager.setInstance(null);
        homeManager = HomeManager.getInstance();
        originalMaxHomesPerPlayer = getIntField(homeManager, "maxHomesPerPlayer");
        setIntField(homeManager, "maxHomesPerPlayer", 5);
        homeManager.clearMaxHomesCache();

        playerId = UUID.randomUUID();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (homeManager != null) {
            setIntField(homeManager, "maxHomesPerPlayer", originalMaxHomesPerPlayer);
            homeManager.clearMaxHomesCache();
        }
        HomeManager.setInstance(null);
    }

    @Test
    void permissionLimitOverridesHigherConfigLimit() {
        try (MockedStatic<PermissionAPI> permissionApi = Mockito.mockStatic(PermissionAPI.class)) {
            permissionApi.when(() -> PermissionAPI.hasExactPermission(playerId, "bigbangessentials.home.1"))
                .thenReturn(true);

            assertEquals(1, homeManager.getMaxHomesForPlayer(playerId));
        }
    }

    @Test
    void higherPermissionLimitIsReturnedWhenPresent() {
        try (MockedStatic<PermissionAPI> permissionApi = Mockito.mockStatic(PermissionAPI.class)) {
            permissionApi.when(() -> PermissionAPI.hasExactPermission(playerId, "bigbangessentials.home.10"))
                .thenReturn(true);

            assertEquals(10, homeManager.getMaxHomesForPlayer(playerId));
        }
    }

    @Test
    void finiteThousandHomePermissionOverridesLowerLimits() {
        try (MockedStatic<PermissionAPI> permissionApi = Mockito.mockStatic(PermissionAPI.class)) {
            permissionApi.when(() -> PermissionAPI.hasExactPermission(playerId, "bigbangessentials.home.1000"))
                .thenReturn(true);
            permissionApi.when(() -> PermissionAPI.hasExactPermission(playerId, "bigbangessentials.home.15"))
                .thenReturn(true);

            assertEquals(1000, homeManager.getMaxHomesForPlayer(playerId));
        }
    }

    @Test
    void unlimitedPermissionLimitIsReturnedWhenPresent() {
        try (MockedStatic<PermissionAPI> permissionApi = Mockito.mockStatic(PermissionAPI.class)) {
            permissionApi.when(() -> PermissionAPI.hasExactPermission(playerId, "bigbangessentials.home.unlimited"))
                .thenReturn(true);

            assertEquals(Integer.MAX_VALUE, homeManager.getMaxHomesForPlayer(playerId));
        }
    }

    @Test
    void fallsBackToConfigWhenNoPermissionLimitExists() {
        try (MockedStatic<PermissionAPI> permissionApi = Mockito.mockStatic(PermissionAPI.class)) {
            assertEquals(5, homeManager.getMaxHomesForPlayer(playerId));
        }
    }

    @Test
    void cacheInvalidationUpdatesValue() {
        try (MockedStatic<PermissionAPI> permissionApi = Mockito.mockStatic(PermissionAPI.class)) {
            permissionApi.when(() -> PermissionAPI.hasExactPermission(playerId, "bigbangessentials.home.10"))
                .thenReturn(true);
            assertEquals(10, homeManager.getMaxHomesForPlayer(playerId));
            
            // Assume permission changed to 20
            permissionApi.when(() -> PermissionAPI.hasExactPermission(playerId, "bigbangessentials.home.10"))
                .thenReturn(false);
            permissionApi.when(() -> PermissionAPI.hasExactPermission(playerId, "bigbangessentials.home.20"))
                .thenReturn(true);
                
            // Should still return 10 due to cache
            assertEquals(10, homeManager.getMaxHomesForPlayer(playerId));
            
            // Clear cache
            homeManager.invalidateMaxHomesCache(playerId);
            
            // Should return new value
            assertEquals(20, homeManager.getMaxHomesForPlayer(playerId));
        }
    }

    @Test
    void wildcardDoesNotImplicitlyGrantMaxLimit() {
        try (MockedStatic<PermissionAPI> permissionApi = Mockito.mockStatic(PermissionAPI.class)) {
            // Player has wildcard, but exact check returns false for limits
            permissionApi.when(() -> PermissionAPI.hasPermission(playerId, "bigbangessentials.*"))
                .thenReturn(true);
            permissionApi.when(() -> PermissionAPI.hasPermission(playerId, "bigbangessentials.home.*"))
                .thenReturn(true);
                
            assertEquals(5, homeManager.getMaxHomesForPlayer(playerId));
        }
    }

    private static void setIntField(Object target, String fieldName, int value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.setInt(target, value);
    }

    private static int getIntField(Object target, String fieldName) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getInt(target);
    }
}
