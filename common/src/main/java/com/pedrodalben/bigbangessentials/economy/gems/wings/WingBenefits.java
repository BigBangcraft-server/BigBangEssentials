package com.pedrodalben.bigbangessentials.economy.gems.wings;

import java.util.*;

/** Server policy. No mod entrypoint, packet, world access or financial write. */
public final class WingBenefits {
    enum Effect {
        HUNGER_SAVING("Economia de exaustão ao correr",10,0),
        LOCAL_SPAWN("Chance local de spawn natural",10,60),
        SWIM_SPEED("Velocidade de natação",10,0),
        LOCAL_SHINY("Chance local de shiny natural",10,30),
        REST_REGEN("Cura natural em repouso",10,60),
        MINING_SPEED("Velocidade de mineração manual",5,0),
        FISH_WAIT_SAVING("Redução da espera na pesca comum",5,0),
        ROCKET_SAVING("Chance de poupar foguete simples",5,60),
        EGG_PROGRESS("Progresso de incubação a pé",10,0),
        HARVEST("Chance de uma unidade extra na colheita madura",5,30),
        FEATHER_FALL("Redução de dano de queda acidental",10,30),
        BALL_SAVING("Chance de recuperar Poké Bola comum em falha",5,60),
        CATCH_RATE("Taxa de captura com Poké Bola comum",5,30),
        WALK_SPEED("Velocidade de caminhada",5,0),
        WILD_XP("XP após vitória selvagem individual",5,30);

        final String label;
        final int cap, minSeconds;
        Effect(String label, int cap, int minSeconds) {
            this.label = label;
            this.cap = cap;
            this.minSeconds = minSeconds;
        }
        boolean local() { return this == LOCAL_SPAWN || this == LOCAL_SHINY; }
    }

    record Rule(Effect effect, int value, int seconds) {}
    public record Preview(String summary, int cooldownSeconds, boolean enabled) {}
    enum Check {
        ACTIVE, SURVIVAL, COMPATIBLE, SAFE_REGION, OUTSIDE_PVP, OUTSIDE_ARENA,
        OUTSIDE_GYM, OUTSIDE_RAID, OUTSIDE_TOURNAMENT, OUTSIDE_DUNGEON,
        OUTSIDE_SAFARI, OUTSIDE_INSTANCE, OUTSIDE_BATTLE, NO_OTHER_BUFF, OUT_OF_COMBAT
    }
    // Fresh authoritative evidence only. Missing check means deny.
    record Session(UUID player, long revision, String wing, Set<String> receipts,
                   Set<Check> checks, int quietSeconds) {
        Session {
            Objects.requireNonNull(player);
            receipts = Set.copyOf(receipts);
            checks = Set.copyOf(checks);
        }
    }
    record Attempt(UUID source, long revision, long sequence, boolean natural, boolean exclusive,
                   boolean sameWorld, boolean safeTarget, boolean original, boolean belowCap,
                   int playersInRange, double distanceSquared, double baseProbability) {}
    // Caller persists one cursor per player across reconnects and wing swaps.
    record Cursor(UUID player, long sequence, long nextSecond) {
        Cursor {
            Objects.requireNonNull(player);
            if (sequence < 0 || nextSecond < 0) throw new IllegalArgumentException("cursor");
        }
        String encode() { return player + "," + sequence + "," + nextSecond; }
        static Cursor decode(String data) {
            String[] fields = data.split(",", -1);
            if (fields.length != 3) throw new IllegalArgumentException("cursor");
            return new Cursor(UUID.fromString(fields[0]), Long.parseLong(fields[1]), Long.parseLong(fields[2]));
        }
    }
    record Decision(Rule rule, Cursor next, OptionalDouble probability) {
        // The adapter supplies the unmodified value for this action only.
        double adjusted(double base) {
            if (!Double.isFinite(base) || base < 0) throw new IllegalArgumentException("base");
            double factor = rule.value / 100.0;
            return switch (rule.effect) {
                case REST_REGEN -> base + Math.min(1.0, base * factor);
                case FEATHER_FALL -> base - Math.min(2.0, base * factor);
                case HUNGER_SAVING, FISH_WAIT_SAVING -> base * (1 - factor);
                case EGG_PROGRESS, WILD_XP, MINING_SPEED, WALK_SPEED, SWIM_SPEED,
                     CATCH_RATE -> base * (1 + factor);
                default -> throw new IllegalStateException("Not a scalar effect");
            };
        }

        boolean grantOne(double roll) {
            if (!(roll >= 0 && roll < 1)) throw new IllegalArgumentException("roll");
            return switch (rule.effect) {
                case HARVEST, ROCKET_SAVING, BALL_SAVING -> roll < rule.value / 100.0;
                default -> throw new IllegalStateException("Not a single-item effect");
            };
        }
    }

    // Only multiplayer startup may publish supported offers.
    private static volatile Optional<WingBenefits> catalog = Optional.empty();

    static void catalog(Optional<WingBenefits> provider) {
        catalog = Objects.requireNonNull(provider);
    }

    public static String storefront(String id, String original) {
        return description(catalog.flatMap(provider -> provider.preview(id)), original);
    }

    static String description(Optional<Preview> offer, String original) {
        return offer.filter(Preview::enabled).map(p -> original + " • " + p.summary
                + (p.cooldownSeconds > 0 ? " • intervalo " + p.cooldownSeconds + " s" : ""))
                .orElse(original);
    }

    private final Map<String, Rule> rules = new HashMap<>();
    private final boolean simulation;
    private final Set<String> published;
    private final int radius;
    final boolean naturalBands;
    final int jadeMax, eclipseMax;

    private static int upperBound(Properties config, String key, int cap) {
        int max = Integer.parseInt(config.getProperty(key,Integer.toString(cap)));
        if (max < 17 || max > cap) throw new IllegalArgumentException(key);
        return max;
    }

    boolean inArea(Effect effect, double squared) {
        int limit = naturalBands ? (effect == Effect.LOCAL_SPAWN ? jadeMax : eclipseMax) : radius;
        return squared >= (naturalBands ? 256 : 0) && squared <= limit * limit;
    }

    WingBenefits(Properties config) { this(config, Set.of()); }

    WingBenefits(Properties config, Set<String> published) {
        this.published = Set.copyOf(published);
        simulation = "true".equals(config.getProperty("simulation"));
        naturalBands = simulation && "jade32-eclipse64".equals(config.getProperty("naturalBands"));
        jadeMax = upperBound(config, "jadeMax", 32);
        eclipseMax = upperBound(config, "eclipseMax", 64);
        radius = Integer.parseInt(config.getProperty("radius", "10"));
        if (radius < 1 || radius > 10) throw new IllegalArgumentException("radius");
        var seen = EnumSet.noneOf(Effect.class);
        for (int i = 1; i <= 15; i++) {
            String id = String.format(Locale.ROOT, "wing_%02d", i);
            String[] parts = config.getProperty(id, "").split(",", -1);
            if (parts.length != 3) throw new IllegalArgumentException(id);
            Effect effect = Effect.valueOf(parts[0]);
            int value = Integer.parseInt(parts[1]), seconds = Integer.parseInt(parts[2]);
            if (!seen.add(effect) || value < 1 || value > effect.cap || seconds < effect.minSeconds
                    || seconds > 3600) throw new IllegalArgumentException(id);
            rules.put(id, new Rule(effect, value, seconds));
        }
    }

    /** Only advertise rules published by the running multiplayer adapter. */
    public static Optional<Preview> publishedPreview(String id) {
        return catalog.flatMap(provider -> provider.preview(id)).filter(Preview::enabled);
    }

    public static Optional<String> publishedBadge(String id) {
        return catalog.flatMap(policy -> policy.preview(id).filter(Preview::enabled)
                .map(preview -> badge(policy.rules.get(id))));
    }

    private static String badge(Rule rule) {
        String value = rule.value + "%";
        return switch (rule.effect) {
            case HUNGER_SAVING -> "−" + value + " exaustão ao correr";
            case LOCAL_SPAWN -> "+" + value + " peso de spawn local";
            case SWIM_SPEED -> "+" + value + " natação rápida";
            case LOCAL_SHINY -> "+" + value + " Shiny local relativo";
            case REST_REGEN -> "+" + value + " cura em repouso";
            case MINING_SPEED -> "+" + value + " mineração manual";
            case FISH_WAIT_SAVING -> "−" + value + " espera na pesca";
            case ROCKET_SAVING -> value + " de poupar foguete";
            case EGG_PROGRESS -> "+" + value + " incubação a pé";
            case HARVEST -> value + " de colheita extra";
            case FEATHER_FALL -> "−" + value + " dano de queda";
            case BALL_SAVING -> value + " de recuperar bola";
            case CATCH_RATE -> "+" + value + " taxa de captura";
            case WALK_SPEED -> "+" + value + " caminhada";
            case WILD_XP -> "+" + value + " XP de selvagens";
        };
    }

    public Optional<Preview> preview(String id) {
        return Optional.ofNullable(rules.get(id)).map(r -> {
            String summary = r.effect.label + " · " + r.value + "%";
            if (r.effect.local()) {
                if (naturalBands) {
                    boolean jade = r.effect == Effect.LOCAL_SPAWN;
                    summary = (jade ? "Peso de posição de spawn" : "Chance de shiny natural")
                            + " +" + r.value + "% relativo · 16–" + (jade ? jadeMax : eclipseMax)
                            + " blocos • sem vizinhos em 160 blocos";
                } else summary += " relativo · raio de " + radius + " blocos";
            }
            boolean visible = published.contains(id) && (!r.effect.local() || naturalBands);
            if (visible) {
                summary += switch (r.effect) {
                    case HUNGER_SAVING, WALK_SPEED -> " • em terra";
                    case SWIM_SPEED -> " • em disparada";
                    case REST_REGEN -> " • até 1 HP extra";
                    case FEATHER_FALL -> " • redução máxima de 2 HP";
                    case MINING_SPEED -> " • com picareta";
                    case ROCKET_SAVING -> " • em voo";
                    case CATCH_RATE -> " • teto 255";
                    case WILD_XP -> " • fração descartada";
                    default -> "";
                };
                summary += " • equipada, fora de combate e competições";
            }
            return new Preview(summary, r.seconds, visible);
        });
    }

    // Apply policy to the selected effect only. Fabric limits the trial to supported triggers.
    Optional<Decision> simulate(Session s, Effect trigger, Cursor cursor, long now, long sequence,
                                Attempt attempt) {
        Rule r = rules.get(s.wing);
        if (!simulation || r == null || r.effect != trigger || !s.receipts.contains(s.wing)
                || !s.checks.containsAll(EnumSet.allOf(Check.class)) || !s.player.equals(cursor.player)
                || now < 0 || now < cursor.nextSecond || now > Long.MAX_VALUE - r.seconds
                || sequence <= cursor.sequence || s.quietSeconds < 30) return Optional.empty();
        OptionalDouble probability = OptionalDouble.empty();
        if (trigger.local()) {
            if (attempt == null || !s.player.equals(attempt.source) || attempt.revision != s.revision
                    || attempt.sequence != sequence || !attempt.natural || !attempt.exclusive
                    || !attempt.sameWorld || !attempt.safeTarget || !attempt.original || !attempt.belowCap
                    || attempt.playersInRange != 1 || !inArea(trigger, attempt.distanceSquared)
                    || !(attempt.baseProbability > 0 && attempt.baseProbability < 1)) return Optional.empty();
            probability = OptionalDouble.of(Math.min(1, attempt.baseProbability * (1 + r.value / 100.0)));
        } else if (attempt != null) return Optional.empty();
        return Optional.of(new Decision(r, new Cursor(s.player, sequence, now + r.seconds), probability));
    }
}
