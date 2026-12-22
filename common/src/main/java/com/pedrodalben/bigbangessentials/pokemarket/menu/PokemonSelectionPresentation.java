package com.pedrodalben.bigbangessentials.pokemarket.menu;

import com.cobblemon.mod.common.pokemon.Pokemon;
import java.util.HashMap;
import java.util.Map;

/** Display-only values. Missing IVs are unknown, never zero. */
final class PokemonSelectionPresentation {
    private static final String[] STATS = {"hp", "atk", "def", "spa", "spd", "spe"};
    private static final String[] LABELS = {"HP", "Atk", "Def", "SpA", "SpD", "Spe"};

    static Map<String, Object> values(Pokemon pokemon) {
        Map<String, Integer> ivs = new HashMap<>();
        if (pokemon != null && pokemon.getIvs() != null) {
            for (var entry : pokemon.getIvs()) ivs.put(entry.getKey().getShowdownId(), entry.getValue());
        }
        return ivValues(ivs);
    }

    static Map<String, Object> ivValues(Map<String, Integer> ivs) {
        int known = 0, perfect = 0;
        var detail = new java.util.StringJoiner(" · ");
        for (int i = 0; i < STATS.length; i++) {
            Integer value = ivs == null ? null : ivs.get(STATS[i]);
            boolean valid = value != null && value >= 0 && value <= 31;
            if (valid) { known++; if (value == 31) perfect++; }
            detail.add(LABELS[i] + " " + (valid ? value.toString() : "?"));
        }
        return Map.of("ivs_compact", known == 6 ? perfect + "/6" : "indisponíveis",
            "ivs_detail", detail.toString());
    }
}
