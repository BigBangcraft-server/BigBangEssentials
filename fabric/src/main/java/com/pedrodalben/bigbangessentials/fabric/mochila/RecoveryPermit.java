package com.pedrodalben.bigbangessentials.fabric.mochila;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.UUID;

/** Operator-controlled POSIX spool. No network or command can issue a permit. */
record RecoveryPermit(UUID ticket, UUID owner, String product, int number, long expires, String operator) {
    private static final String ROOT = "bbe-backpack-recovery";

    static RecoveryPermit parse(String text, UUID owner, String product, int number, long now) {
        String[] f = text.strip().split(" ", -1);
        if (f.length != 7 || !f[0].equals("v1") || !f[2].equals(owner.toString()) || !f[3].equals(product)
                || !f[4].equals(Integer.toString(number)) || number < 1 || !f[6].matches("[a-zA-Z0-9_.-]{1,48}"))
            throw new IllegalArgumentException("Invalid recovery scope");
        UUID ticket = UUID.fromString(f[1]);
        long expires = Long.parseLong(f[5]);
        if (!ticket.toString().equals(f[1]) || expires <= now || expires > now + 600)
            throw new IllegalArgumentException("Invalid ticket or deadline");
        return new RecoveryPermit(ticket, owner, product, number, expires, f[6]);
    }

    record Claim(RecoveryPermit permit, Path folder, Path pending) {
        void complete() throws IOException {
            Path marker = folder.resolve("committed");
            Files.writeString(marker, permit.ticket().toString(), StandardOpenOption.CREATE_NEW);
            force(marker);
            force(folder);
            if (!Files.readString(pending).equals(permit.ticket().toString()))
                throw new IOException("Recovery lock changed");
            Files.delete(pending);
            force(folder.getParent());
        }
    }

    static Claim claim(Path world, UUID owner, String product, int number, long now) throws IOException {
        Path root = world.resolve(ROOT);
        Path grant = root.resolve(owner + "-" + product + ".grant");
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(grant, LinkOption.NOFOLLOW_LINKS)) return null;
        var account = Files.getOwner(world);
        if (!account.equals(Files.getOwner(root)) || !account.equals(Files.getOwner(grant))
                || !Files.getPosixFilePermissions(root).equals(PosixFilePermissions.fromString("rwx------"))
                || !Files.getPosixFilePermissions(grant).equals(PosixFilePermissions.fromString("rw-------"))
                || Files.size(grant) > 256) throw new IOException("Unsafe recovery spool");
        String text = Files.readString(grant);
        var permit = parse(text, owner, product, number, now);
        Path pending = root.resolve(owner + ".pending");
        if (!Files.notExists(pending, LinkOption.NOFOLLOW_LINKS)) return null;
        // The case directory is a permanent tombstone. Never re-open a case, even after a crash.
        Path folder = root.resolve(permit.ticket().toString());
        Files.createDirectory(folder, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        Files.writeString(pending, permit.ticket().toString(), StandardOpenOption.CREATE_NEW);
        force(pending);
        force(root);
        Path claimed = folder.resolve("authorization");
        Files.move(grant, claimed, StandardCopyOption.ATOMIC_MOVE);
        if (!Files.readString(claimed).equals(text)) throw new IOException("Authorization changed");
        force(claimed);
        force(folder);
        force(root);
        return new Claim(permit, folder, pending);
    }

    static void force(Path path) throws IOException {
        try (var channel = FileChannel.open(path, Files.isDirectory(path) ?
                StandardOpenOption.READ : StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }
}
