package com.pedrodalben.bigbangessentials.vip;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Persistent usage shared by all plans. */
public final class VipUsageLedger {
    public enum Status { SUCCESS, COOLDOWN, LIMIT_REACHED, ACTION_FAILED }
    public record Result(Status status, long remainingMillis) {}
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

    /**
     * Reserve durably before running an action. A normal refusal is rolled back; if the
     * process crashes or the callback throws after changing game state, retain the
     * reservation because it is impossible to establish whether the action happened.
     * One ledger instance must be shared by all callers on the server thread.
     */
    public synchronized Result useCooldown(UUID player, String action, long now,
                                           long cooldownMillis, BooleanSupplier perform) throws IOException {
        if (cooldownMillis < 0) throw new IllegalArgumentException("Negative cooldown");
        JsonObject previous = read(player);
        JsonObject timestamps = object(previous, "lastSuccess");
        long last = timestamps.has(action) ? timestamps.get(action).getAsLong() : -1;
        long remaining = last < 0 ? 0 : Math.max(0, cooldownMillis - Math.max(0, now - last));
        if (remaining > 0) return new Result(Status.COOLDOWN, remaining);

        JsonObject reserved = previous.deepCopy();
        JsonObject updated = object(reserved, "lastSuccess");
        updated.addProperty(action, now);
        reserved.add("lastSuccess", updated);
        write(player, reserved);
        if (perform.getAsBoolean()) return new Result(Status.SUCCESS, 0);
        write(player, previous);
        return new Result(Status.ACTION_FAILED, 0);
    }

    /** Daily repairs share a count between plans and roll over in the configured time zone. */
    public synchronized Result useRepair(UUID player, Instant now, int dailyLimit,
                                         BooleanSupplier perform) throws IOException {
        if (dailyLimit < 0) throw new IllegalArgumentException("Negative repair limit");
        JsonObject previous = read(player);
        String today = LocalDate.ofInstant(now, dayZone).toString();
        int count = previous.has("repairDay") && today.equals(previous.get("repairDay").getAsString())
            ? previous.get("repairCount").getAsInt() : 0;
        if (count >= dailyLimit) return new Result(Status.LIMIT_REACHED, 0);

        JsonObject reserved = previous.deepCopy();
        reserved.addProperty("repairDay", today);
        reserved.addProperty("repairCount", Math.addExact(count, 1));
        write(player, reserved);
        if (perform.getAsBoolean()) return new Result(Status.SUCCESS, 0);
        write(player, previous);
        return new Result(Status.ACTION_FAILED, 0);
    }

    private JsonObject read(UUID player) throws IOException {
        Path file = directory.resolve(player + ".json");
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (NoSuchFileException missing) {
            return new JsonObject();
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
            byte[] bytes = data.toString().getBytes(StandardCharsets.UTF_8);
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) channel.write(buffer);
                channel.force(true);
            }
            Files.move(temporary, directory.resolve(player + ".json"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
                channel.force(true);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
