package com.pedrodalben.bigbangessentials.pokemarket.menu;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PokemonSelectionPresentationTest {
    @Test void reportsAllSixIvsAndGenuineZero() {
        var values = PokemonSelectionPresentation.ivValues(Map.of("hp",31,"atk",0,"def",31,"spa",7,"spd",31,"spe",18));
        assertEquals("3/6", values.get("ivs_compact"));
        assertEquals("HP 31 · Atk 0 · Def 31 · SpA 7 · SpD 31 · Spe 18", values.get("ivs_detail"));
    }
    @Test void missingAndInvalidDataAreNeverZero() {
        var values = PokemonSelectionPresentation.ivValues(Map.of("hp",31,"atk",-1,"def",32));
        assertEquals("indisponíveis", values.get("ivs_compact"));
        assertEquals("HP 31 · Atk ? · Def ? · SpA ? · SpD ? · Spe ?", values.get("ivs_detail"));
        assertEquals("indisponíveis", PokemonSelectionPresentation.ivValues(null).get("ivs_compact"));
    }
}
