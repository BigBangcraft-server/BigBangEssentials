package com.pedrodalben.bigbangessentials.pokemarket.menu;

import com.pedrodalben.bigbangessentials.menu.MenuSystem;
import com.pedrodalben.bigbangessentials.menu.action.*;
import com.pedrodalben.bigbangessentials.menu.api.*;
import com.pedrodalben.bigbangessentials.menu.pagination.*;
import com.pedrodalben.bigbangessentials.menu.session.MenuContext;
import com.pedrodalben.bigbangessentials.pokemarket.PokeMarketManager;
import com.pedrodalben.bigbangessentials.pokemarket.cobblemon.*;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Exercises the actual source action and both providers, with no database or real players. */
class PokeMarketSelectionFlowTest {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    static Object nested(String name) throws Exception {
        var ctor = Class.forName(PokeMarketMenuIntegration.class.getName() + "$" + name).getDeclaredConstructor();
        ctor.setAccessible(true); return ctor.newInstance();
    }
    static Object field(Object object, String name, Object value) throws Exception {
        var field = object.getClass().getDeclaredField(name); field.setAccessible(true);
        Object old = field.get(object); field.set(object, value); return old;
    }
    @Test void opensPartyAndPcThroughTheSourceActionAndKeepsInternalUuid() throws Exception {
        var player = mock(ServerPlayer.class);
        when(player.getUUID()).thenReturn(new UUID(0, 1));
        var service = mock(MenuService.class);
        when(service.openMenu(eq(player), anyString(), any(MenuContext.class)))
            .thenReturn(CompletableFuture.completedFuture(new MenuOpenResult(true, null)));
        var system = MenuSystem.getInstance(); Object old = field(system, "menuService", service);
        try {
            var action = (MenuActionHandler) nested("SourceOpenAction");
            for (String source : List.of("party", "pc")) {
                var context = new MenuContext(player.getUUID(), "pt_BR", Map.of(), null, "test", "test", new UUID(0, 2));
                var result = action.execute(new ActionContext(player,null,null,null,null,null,context,
                    Map.of("mode","trade","source",source))).toCompletableFuture().join();
                assertEquals(com.pedrodalben.bigbangessentials.menu.model.ActionStatus.SUCCESS,result.status());
                verify(service).openMenu(eq(player), eq("pokemarket_" + source), argThat(c -> "trade".equals(c.values().get("listing_mode"))));
            }
        } finally { field(system, "menuService", old); }
    }
    @Test void bothProvidersExposeSyntheticSpeciesAndUnavailableIvsWithoutChangingSelectionKeys() throws Exception {
        var player = mock(ServerPlayer.class);
        var bridge = mock(Cobblemon173MarketBridge.class);
        var manager = PokeMarketManager.getInstance();
        Object oldBridge = field(manager,"bridge",bridge), oldInitialized = field(manager,"initialized",true);
        String[] species = {"Rowlet", "Scraggy", "Vulpix", "Geodude"};
        try {
            for (int slot=0;slot<species.length;slot++) {
                UUID id = new UUID(0,slot+10);
                var reference = new OwnedPokemonReference(id,OwnedPokemonReference.Origin.PARTY,-1,slot,null,null);
                when(bridge.findPartySlot(player,slot)).thenReturn(Optional.of(reference));
                when(bridge.findPcSlot(player,0,slot)).thenReturn(Optional.of(reference));
                when(bridge.createSummary(reference)).thenReturn(new PokemonSummary(id,species[slot],slot==2?"alolan":"Normal",slot==2,10+slot,3));
            }
            for (String source : List.of("PartyProvider","PcProvider")) {
                var provider = (MenuDataProvider) nested(source);
                var rows = provider.provide(player,null,new PaginationRequest(0,30)).toCompletableFuture().join();
                assertEquals(4, rows.totalItems());
                for(int slot=0;slot<4;slot++) {
                    var row=rows.items().get(slot);
                    assertEquals(species[slot],row.get("species"));
                    assertEquals(new UUID(0,slot+10).toString(),row.get("pokemon_uuid"));
                    assertEquals("indisponíveis",row.get("ivs_compact"));
                    assertTrue(row.get("ivs_detail").toString().contains("HP ?"));
                    if (source.equals("PartyProvider")) assertEquals(slot+1,row.get("party_slot"));
                    else { assertEquals(1,row.get("pc_box")); assertEquals(slot+1,row.get("pc_slot")); }
                }
            }
        } finally { field(manager,"bridge",oldBridge); field(manager,"initialized",oldInitialized); }
    }
}
