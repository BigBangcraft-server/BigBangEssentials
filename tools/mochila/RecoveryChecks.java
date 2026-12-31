package com.pedrodalben.bigbangessentials.fabric.mochila;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Comparator;
import java.util.UUID;

/** Only a fresh temporary directory, no running server or wallet. */
final class RecoveryChecks {
    public static void main(String[] args) throws Exception {
        var stacks = new String[54];
        for (int i = 0; i < stacks.length; i++) stacks[i] = "stack-" + i;
        var received = new java.util.HashSet<String>();
        assert Transfer.withdrawal(54, i -> true, i -> false).isEmpty();
        for (int expected : new int[]{36, 18, 0}) {
            var destination = new String[36];
            var batch = Transfer.withdrawal(54, i -> stacks[i] != null, i -> destination[i] == null);
            assert batch.size() == expected;
            for (var move : batch) {
                assert destination[move.destination()] == null;
                String item = stacks[move.source()];
                assert item != null && received.add(item);
                destination[move.destination()] = item;
                stacks[move.source()] = null;
            }
        }
        assert received.size() == 54;
        System.out.println("PASS full inventory, 54 distinct stacks in 36 + 18, empty retry");
        var world = Files.createTempDirectory("bbe-recovery-fixture-");
        var owner = UUID.randomUUID();
        var id = "mochila_polar";
        var ticket = UUID.randomUUID();
        String body = "v1 " + ticket + " " + owner + " " + id + " 2 1300 lab";
        try {
            var root = Files.createDirectory(world.resolve("bbe-backpack-recovery"),
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            Path grant = root.resolve(owner + "-" + id + ".grant");
            assert RecoveryPermit.claim(world, owner, id, 2, 1000) == null;
            for (String invalid : new String[]{body.replace(owner.toString(),UUID.randomUUID().toString()),
                    body.replace(id, "mochila_raio"), body.replace(" 2 ", " 1 "),
                    body.replace("1300", "1000"), body.replace("1300","1601"), body + " extra"}) {
                try {
                    RecoveryPermit.parse(invalid,owner,id,2,1000);
                    throw new AssertionError("Invalid permit accepted");
                } catch (IllegalArgumentException expected) {}
            }
            Files.writeString(grant,body);
            Files.setPosixFilePermissions(grant,PosixFilePermissions.fromString("rw-------"));
            var first = RecoveryPermit.claim(world,owner,id,2,1000);
            assert first.permit().ticket().equals(ticket) && Files.exists(first.pending());
            assert !Files.exists(grant) && !Files.exists(first.folder().resolve("committed"));
            Files.writeString(grant,body);
            Files.setPosixFilePermissions(grant,PosixFilePermissions.fromString("rw-------"));
            assert RecoveryPermit.claim(world,owner,id,2,1000) == null;
            first.complete();
            assert Files.exists(first.folder().resolve("committed")) && !Files.exists(first.pending());
            try {
                RecoveryPermit.claim(world,owner,id,2,1000);
                throw new AssertionError("Reused ticket");
            } catch (FileAlreadyExistsException expected) {}
            System.out.println("PASS one-shot scope, deadline, pending lock and replay");
        } finally {
            try (var paths=Files.walk(world)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
