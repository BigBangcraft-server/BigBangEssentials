package com.pedrodalben.bigbangessentials.pokemarket.menu;

import com.pedrodalben.bigbangessentials.pokemarket.model.ListingRecord;
import com.pedrodalben.bigbangessentials.pokemarket.model.ListingStatus;
import com.pedrodalben.bigbangessentials.pokemarket.model.ListingType;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PokeMarketVisualFormTest {
    private ListingRecord listing(ListingType type, String summary) {
        UUID id = UUID.randomUUID();
        return new ListingRecord(id, id, "Treinador", id, new byte[0], summary,
                "Vulpix", false, 10, 0, type, BigDecimal.ONE, ListingStatus.ACTIVE, 1);
    }

    @Test void readsSaleFormButNeverUsesTradeRequirementsAsOfferedForm() {
        assertEquals("alolan", PokeMarketMenuIntegration.listingForm(listing(ListingType.MONEY, "{\"form\":\"alolan\"}")));
        assertEquals("", PokeMarketMenuIntegration.listingForm(listing(ListingType.POKEMON_TRADE, "{\"form\":\"alolan\"}")));
        assertEquals("", PokeMarketMenuIntegration.listingForm(listing(ListingType.MONEY, "{inválido")));
    }

    @Test void countsOnlyEffectiveFiltersAndKeepsTheOrderVisible() {
        var draft = new java.util.HashMap<String, Object>();
        draft.put("min_ivs", 0);
        draft.put("sort", "LEVEL_DESC");
        PokeMarketMenuIntegration.decorateBrowseValues(draft);
        assertEquals("", draft.get("filter_badge"));
        assertEquals("Maior nível", draft.get("filter_summary"));
        draft.put("shiny", "false");
        draft.put("min_level", 1);
        draft.put("max_level", 25);
        PokeMarketMenuIntegration.decorateBrowseValues(draft);
        assertEquals(" (2)", draft.get("filter_badge"));
        assertEquals("Shiny: Não · Nv. 1-25 · Maior nível", draft.get("filter_summary"));
    }
}
