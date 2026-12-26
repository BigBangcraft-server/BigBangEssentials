package com.pedrodalben.bigbangessentials.fabric.mochila;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** No exception may trigger an inventory rollback after the commit point. */
final class AtomicPlayerFile {
    interface Writer { void write(Path tmp) throws IOException; }

    static void replace(Path file, Writer writer) throws IOException {
        Path dir = file.getParent();
        Path tmp = Files.createTempFile(dir, "bbe-bag-", ".tmp");
        try {
            writer.write(tmp);
            try (var channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException failure) {
            try { Files.deleteIfExists(tmp); } catch (IOException cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
        try (var channel = FileChannel.open(dir, StandardOpenOption.READ)) {
            channel.force(true);
        } catch (IOException | RuntimeException unsupported) {
            System.getLogger("bbe.mochila").log(System.Logger.Level.WARNING,
                    "Player committed but directory fsync unavailable", unsupported);
        }
    }
}
