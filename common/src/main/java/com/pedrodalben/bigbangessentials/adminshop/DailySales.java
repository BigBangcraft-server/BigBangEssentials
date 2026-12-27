package com.pedrodalben.bigbangessentials.adminshop;

import com.google.gson.JsonParser;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

/** A display snapshot only. The reservation always counts the SQL audit inside its transaction. */
record DailySales(long start, long end, long units) {
    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final String FILE = "bigmon-daily-sales.json";

    static DailySales at(long millis) {
        var date = Instant.ofEpochMilli(millis).atZone(ZONE).toLocalDate();
        return new DailySales(date.atStartOfDay(ZONE).toInstant().toEpochMilli(),
                date.plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli(), 0);
    }

    DailySales withUnits(long count) { return new DailySales(start, end, count); }

    static void configure(AdminShopConfig config) throws IOException {
        var path = ResourceUtil.getConfigPath(FILE);
        try (var reader = Files.notExists(path)
                ? new InputStreamReader(DailySales.class.getResourceAsStream("/" + FILE), StandardCharsets.UTF_8)
                : Files.newBufferedReader(path)) {
            var limits = JsonParser.parseReader(reader).getAsJsonObject();
            for (var entry : limits.entrySet()) {
                var p = config.product(entry.getKey());
                var value = entry.getValue();
                if (p == null || !"money".equals(p.store) || !p.sellEnabled || p.limit >= 0
                        || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
                    throw new IOException("Invalid daily sale rule: " + entry.getKey());
                int units = value.getAsBigDecimal().intValueExact();
                if (units < 1) throw new IOException("Expected positive daily quantity for " + p.id);
                p.dailySellLimit = units;
            }
        }
    }

    static long used(AdminShopManager.State state, UUID player, AdminShopConfig.Product product) {
        String key = player + ":" + product.id;
        if (product.dailySellLimit < 0) return state.limits.getOrDefault(key, 0L);
        var usage = state.sales.get(key);
        long now = System.currentTimeMillis();
        return usage != null && usage.start <= now && now < usage.end ? usage.units : 0;
    }
}
