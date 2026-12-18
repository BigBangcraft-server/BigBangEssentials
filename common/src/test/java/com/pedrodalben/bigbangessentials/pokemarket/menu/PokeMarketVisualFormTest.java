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
}
