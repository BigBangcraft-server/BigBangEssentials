package com.pedrodalben.bigbangessentials.economy.gems.wings;

import java.util.*;
import java.util.function.ToDoubleFunction;
import java.util.function.DoubleBinaryOperator;

/** Conditional on the species and habitat already selected by Cobblemon. */
final class LocalWeights {
    static <T> Map<T,Float> adjust(Map<T,Float> original, ToDoubleFunction<T> distance,
                                   DoubleBinaryOperator authorize) {
        return adjust(original,distance,authorize,false);
    }

    static <T> Map<T,Float> adjust(Map<T,Float> original, ToDoubleFunction<T> distance,
                                   DoubleBinaryOperator authorize, boolean bands) {
        return adjust(original,distance,authorize,bands ? 32 : 10);
    }

    static <T> Map<T,Float> adjust(Map<T,Float> original, ToDoubleFunction<T> distance,
                                   DoubleBinaryOperator authorize, int maximum) {
        boolean bands = maximum > 10;
        double near = 0, far = 0, edge = 0, fixed = 0;
        Set<T> protectedPositions = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<T> eligible = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var e : original.entrySet()) {
            float weight = e.getValue();
            double d = distance.applyAsDouble(e.getKey());
            if (!Float.isFinite(weight) || weight < 0 || !Double.isFinite(d) || d < 0) return original;
            if (bands && d < 256) {
                fixed += weight;
                protectedPositions.add(e.getKey());
            } else if (d <= maximum * maximum) {
                eligible.add(e.getKey());
                near += weight;
                edge = Math.max(edge, d);
            } else far += weight;
        }
        if (near == 0 || far == 0) return original;
        if (bands && far < near * .1) return original;
        double total = near + far + fixed;
        double base = near / total;
        double donor = far / total;
        double target = authorize.applyAsDouble(edge, base);
        if (!(target > base && target <= 1)) return original;
        var result = new LinkedHashMap<T,Float>();
        original.forEach((pos, weight) -> {
            double share = protectedPositions.contains(pos) ? 1 :
                    eligible.contains(pos) ? target / base : Math.max(0,1 - (target-base)/donor);
            if (weight > 0 && share > 0) result.put(pos, (float)(weight * share));
        });
        return result;
    }

    static float shiny(float denominator, DoubleBinaryOperator authorize, double distance) {
        if (!Float.isFinite(denominator) || denominator <= 1) return denominator;
        return (float)(1 / authorize.applyAsDouble(distance, 1.0 / denominator));
    }
}
