package com.pedrodalben.bigbangessentials.fabric.bank;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.pedrodalben.bigbangessentials.api.economy.Money;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

record BankPolicy(boolean enabled, BigDecimal rate, long minimum, long maximum, long daily) {
    static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    static final long QUOTE_LIFETIME_SECONDS = 90;
    private static final String DEFAULT_CONFIG = """
            {
              "enabled": false,
              "coins_per_cobbledollar": "1.25",
              "min_cobbledollars": 1,
              "max_cobbledollars_per_exchange": 100,
              "daily_cobbledollars_limit": 300
            }
            """;

    static BankPolicy load(Path path) throws IOException {
        if (Files.notExists(path)) {
            Files.createDirectories(path.getParent());
            Files.writeString(path, DEFAULT_CONFIG, StandardOpenOption.CREATE_NEW);
        }
        try (var reader = Files.newBufferedReader(path)) {
            return parse(JsonParser.parseReader(reader).getAsJsonObject());
        }
    }

    static BankPolicy disabled() {
        return parse(JsonParser.parseString(DEFAULT_CONFIG).getAsJsonObject());
    }

    private static BankPolicy parse(JsonObject json) {
        var enabled = json.getAsJsonPrimitive("enabled");
        var rate = json.getAsJsonPrimitive("coins_per_cobbledollar");
        if (!enabled.isBoolean() || !rate.isString()
                || !rate.getAsString().matches("[0-9]{1,18}(\\.[0-9]{1,18})?")) {
            throw new IllegalArgumentException("Configuração de câmbio inválida");
        }
        return new BankPolicy(enabled.getAsBoolean(), rate.getAsBigDecimal(),
                integer(json, "min_cobbledollars"), integer(json, "max_cobbledollars_per_exchange"),
                integer(json, "daily_cobbledollars_limit"));
    }

    private static long integer(JsonObject json, String name) {
        var number = json.getAsJsonPrimitive(name);
        if (!number.isNumber() || !number.getAsString().matches("[0-9]{1,19}")) {
            throw new IllegalArgumentException(name);
        }
        return Long.parseLong(number.getAsString());
    }

    BankPolicy {
        if (rate.signum() <= 0 || minimum < 1 || maximum < minimum || daily < maximum) {
            throw new IllegalArgumentException("Cotação ou limites inválidos");
        }
    }

    long available(BigInteger balance, long usedToday) {
        long remaining = Math.max(0, daily - usedToday);
        return balance.max(BigInteger.ZERO).min(BigInteger.valueOf(Math.min(maximum, remaining))).longValueExact();
    }

    Quote quote(UUID player, long amount, int scale, BigDecimal maxCoins, Instant now) {
        if (amount < minimum || amount > maximum) {
            throw new IllegalArgumentException("Escolha entre " + minimum + " e " + maximum + " CobbleDollars.");
        }
        BigDecimal coins = rate.multiply(BigDecimal.valueOf(amount)).setScale(scale, RoundingMode.DOWN);
        if (coins.signum() <= 0 || coins.compareTo(maxCoins) > 0) {
            throw new IllegalArgumentException("A cotação fica fora dos valores aceitos pela economia.");
        }
        Money.from(coins, scale, RoundingMode.UNNECESSARY, false);
        return new Quote(UUID.randomUUID(), player, amount, rate, coins, day(now), now.plusSeconds(QUOTE_LIFETIME_SECONDS));
    }

    static LocalDate day(Instant instant) {
        return instant.atZone(ZONE).toLocalDate();
    }

    record Quote(UUID id, UUID player, long amount, BigDecimal rate, BigDecimal coins, LocalDate day, Instant expires) {
        boolean validAt(Instant now) {
            return now.isBefore(expires) && day.equals(BankPolicy.day(now));
        }
    }
}
