package com.pedrodalben.bigbangessentials.pokemarket.service;

import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import com.pedrodalben.bigbangessentials.config.ConfigManager;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PokeMarketPermissionServiceTest {
    @Test void addsOnlyLargestExtraToApplicableLimit() {
        var id = UUID.randomUUID();
        try (var permissions = Mockito.mockStatic(PermissionAPI.class);
             var config = Mockito.mockStatic(ConfigManager.class)) {
            config.when(ConfigManager::getPokeMarketMaxActiveListings).thenReturn(5);
            var service = PokeMarketPermissionService.getInstance();
            assertEquals(5, service.getMaxActiveListings(id));
            permissions.when(() -> PermissionAPI.hasExactPermission(id, "bigbangessentials.pokemarket.extra.2")).thenReturn(true);
            assertEquals(7, service.getMaxActiveListings(id));
            permissions.when(() -> PermissionAPI.hasExactPermission(id, "bigbangessentials.pokemarket.extra.5")).thenReturn(true);
            assertEquals(10, service.getMaxActiveListings(id));
            permissions.when(() -> PermissionAPI.hasExactPermission(id, "bigbangessentials.pokemarket.extra.10")).thenReturn(true);
            assertEquals(15, service.getMaxActiveListings(id));
            permissions.when(() -> PermissionAPI.hasPermission(id, "bigbangessentials.pokemarket.limit.12")).thenReturn(true);
            assertEquals(22, service.getMaxActiveListings(id));
            permissions.when(() -> PermissionAPI.hasPermission(id, "bigbangessentials.pokemarket.limit.unlimited")).thenReturn(true);
            assertEquals(-1, service.getMaxActiveListings(id));
        }
    }
}
