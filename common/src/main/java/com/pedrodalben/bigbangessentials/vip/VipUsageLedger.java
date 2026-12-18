package com.pedrodalben.bigbangessentials.vip;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/** Persistent usage shared by all plans. Call record methods only after an action succeeds. */
public final class VipUsageLedger {
    private final Path directory;
    private final ZoneId dayZone;

    public VipUsageLedger(Path directory, ZoneId dayZone) {
        this.directory = directory;
        this.dayZone = dayZone;
    }

    public synchronized long remainingMillis(UUID player, String action, long now, long cooldownMillis) throws IOException {
        JsonObject data = read(player);
        JsonObject timestamps = object(data, "lastSuccess");
        long last = timestamps.has(action) ? timestamps.get(action).getAsLong() : -1;
        if (last < 0) return 0;
        return Math.max(0, cooldownMillis - Math.max(0, now - last));
    }

    public synchronized void recordSuccess(UUID player, String action, long now) throws IOException {
        JsonObject data = read(player);
        JsonObject timestamps = object(data, "lastSuccess");
        timestamps.addProperty(action, now);
        data.add("lastSuccess", timestamps);
        write(player, data);
    }

    public synchronized int repairsUsed(UUID player, Instant now) throws IOException {
        JsonObject data = read(player);
        String today = LocalDate.ofInstant(now, dayZone).toString();
        return data.has("repairDay") && today.equals(data.get("repairDay").getAsString())
            ? data.get("repairCount").getAsInt() : 0;
    }

    public synchronized void recordRepair(UUID player, Instant now) throws IOException {
        JsonObject data = read(player);
        String today = LocalDate.ofInstant(now, dayZone).toString();
        int count = data.has("repairDay") && today.equals(data.get("repairDay").getAsString())
            ? data.get("repairCount").getAsInt() : 0;
        data.addProperty("repairDay", today);
        data.addProperty("repairCount", Math.addExact(count, 1));
        write(player, data);
    }

    private JsonObject read(UUID player) throws IOException {
        Path file = directory.resolve(player + ".json");
        if (!Files.exists(file)) return new JsonObject();
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException error) {
            throw new IOException("Invalid VIP usage data for " + player, error);
        }
    }

    private static JsonObject object(JsonObject data, String key) {
        return data.has(key) ? data.getAsJsonObject(key) : new JsonObject();
    }

    private void write(UUID player, JsonObject data) throws IOException {
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, player + "-", ".tmp");
        try {
            Files.writeString(temporary, data.toString(), StandardCharsets.UTF_8);
            Files.move(temporary, directory.resolve(player + ".json"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
