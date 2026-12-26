package com.pedrodalben.bigbangessentials.economy.gems.shop;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class WardrobeTest {
    @Test void capabilityAndReceiptsAreIndependent() {
        for (var slot:Wardrobe.Category.values()) {
            assertEquals(slot.id.startsWith("effects_") ? 3 : 12,slot.products.size());
            var ids=slot.products.stream().sorted().toList();
            var a=ids.get(0);
            var b=ids.get(1);
            assertTrue(Wardrobe.snapshot(slot,slot.products,null,Set.of(a),a).isEmpty());
            assertTrue(Wardrobe.snapshot(slot,Set.of(),slot.products,Set.of(a),a).isEmpty());
            assertTrue(Wardrobe.snapshot(slot,slot.products,slot.products,null,a).isEmpty());
            var view=Wardrobe.snapshot(slot,slot.products,Set.of(a,b),Set.of(a,"wing_01"),b).orElseThrow();
            assertNull(view.equipped());
            assertEquals(Wardrobe.State.OWNED,view.state(a).orElseThrow());
            assertEquals(Wardrobe.State.EQUIPPED,view.select(a).state(a).orElseThrow());
            assertTrue(view.state("wing_01").isEmpty());
            assertThrows(IllegalArgumentException.class,()->view.select(b));
            assertFalse(view.canQuote(b,true,null));
            assertFalse(view.canQuote(b,true,0L));
            assertFalse(view.canQuote(b,false,1L));
            assertFalse(view.canQuote(a,true,1L));
            assertTrue(view.canQuote(b,true,1L));
        }
    }

    @Test void independentEffectSlotsRejectStaleOrWrongSelections() {
        var ids=Set.of("effects_mare","effects_orvalho","effects_raio","effects_coracao");
        var choices=Map.of("effects_arrival","effects_mare","effects_aura","effects_orvalho",
                "effects_capture","effects_coracao","effects_trail","effects_raio");
        assertEquals(choices,Wardrobe.effects(ids,ids,ids,choices));
        assertNull(Wardrobe.effects(ids,ids,null,choices));
        assertEquals(Map.of("effects_aura","effects_orvalho"),
                Wardrobe.effects(ids,ids,Set.of("effects_orvalho"),choices));
        assertEquals(Map.of(),Wardrobe.effects(ids,ids,ids,Map.of("effects_aura","effects_raio")));
    }

    @Test void genericCatalogCannotSellReservedIds() {
        var original=GemCatalog.defaults();
        var items=new ArrayList<>(original.products());
        var categories=new ArrayList<>(original.categories());
        for(var slot:Wardrobe.Category.values()) {
            categories.add(new GemCatalog.Category(slot.id,slot.id,"minecraft:paper","teste"));
            for(String id:slot.products)
                items.add(new GemCatalog.Product(id,slot.id,id,"minecraft:paper","teste",1));
        }
        items.add(new GemCatalog.Product("head_desconhecido","asas","Teste","minecraft:paper","teste",1));
        assertEquals(original,new GemCatalog(categories,items).storefront());
    }
}
