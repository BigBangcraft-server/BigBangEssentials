package com.pedrodalben.bigbangessentials.fabric.mochila;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.LoggerFactory;

/** One operator-approved batch, only to the owner's ordinary empty inventory slots. */
final class BagRecovery {
    static final String AUDIT = "BackpackLastWithdrawalV1";
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("bbe.mochila.recovery");

    private record Move(int from, int to, ItemStack item) {}

    static int withdraw(ServerPlayer p, int number, List<String> paid, ActivityGuard guard) throws IOException {
        if (p.containerMenu != p.inventoryMenu || !guard.safe(p)) return 0;
        String id = BagStorage.withdrawnProduct(p, number, paid);
        if (id == null) return 0;
        var bag = BagStorage.read(p,id);
        var inventory = p.getInventory();
        var moves = new ArrayList<Move>();
        int dest = 0;
        for (int slot = 0; slot < BagStorage.SIZE; slot++) {
            var item = bag.getItem(slot);
            if (item.isEmpty()) continue;
            while (dest < 36 && !inventory.getItem(dest).isEmpty()) dest++;
            if (dest == 36) break;
            moves.add(new Move(slot, dest++, item.copy()));
        }
        if (moves.isEmpty()) return 0;

        RecoveryPermit.Claim claim;
        CompoundTag audit = new CompoundTag();
        try {
            claim = RecoveryPermit.claim(p.server.getWorldPath(LevelResource.ROOT),
                    p.getUUID(), id, number, Instant.now().getEpochSecond());
            if (claim == null) return 0;
            var permit = claim.permit();
            audit.putUUID("Ticket", permit.ticket());
            audit.putUUID("Owner", p.getUUID());
            audit.putString("Product", id);
            audit.putInt("Number", number);
            audit.putLong("Time", Instant.now().getEpochSecond());
            audit.putString("Operator", permit.operator());
            for (var move : moves) audit.putInt("Slot" + move.from(), move.to());

            CompoundTag snapshot = p.saveWithoutId(new CompoundTag()).copy();
            var extras = snapshot.getCompound("BigBangEssentialsData");
            var raw = extras.getCompound(BagStorage.KEY);
            if (!snapshot.contains("Inventory", Tag.TAG_LIST) || !p.getUUID().equals(snapshot.getUUID("UUID"))
                    || !p.getUUID().equals(raw.getUUID("Owner")) || !raw.equals(BagStorage.data(p).get(BagStorage.KEY)))
                throw new IOException("Invalid preimage");
            for (var move : moves) {
                var encoded = raw.getCompound(id).get(Integer.toString(move.from()));
                if (!move.item().save(p.registryAccess()).equals(encoded))
                    throw new IOException("Item requires manual codec review");
            }
            var file = claim.folder().resolve("before.nbt");
            AtomicPlayerFile.replace(file, tmp -> NbtIo.writeCompressed(snapshot, tmp));
            AtomicPlayerFile.replace(claim.folder().resolve("intent.nbt"), tmp -> NbtIo.writeCompressed(audit, tmp));
            RecoveryPermit.force(claim.folder());
        } catch (IOException | IllegalArgumentException invalid) {
            // A rejected operator file must not take the normal storefront offline.
            throw new IllegalStateException("Recovery authorization or backup failed", invalid);
        }

        if (p.containerMenu != p.inventoryMenu || !guard.safe(p)
                || claim.permit().expires() <= Instant.now().getEpochSecond()) return 0;
        int applied = 0;
        try {
            for (var move : moves) {
                if (!inventory.getItem(move.to()).isEmpty()) throw new IllegalStateException("Destination changed");
                applied++;
                inventory.setItem(move.to(), move.item().copy());
                if (!ItemStack.matches(move.item(), inventory.getItem(move.to())))
                    throw new IllegalStateException("Inventory rejected item");
            }
            BagStorage.withdraw(p, id, moves.stream().map(Move::from).toList(), audit);
        } catch (RuntimeException | IOException failure) {
            for (int i = 0; i < applied; i++) inventory.setItem(moves.get(i).to(), ItemStack.EMPTY);
            throw failure;
        }
        // After the atomic rename, never restore in-memory items on a logging or network failure.
        LOG.info("Withdrawal committed ticket={} product={} stacks={}", claim.permit().ticket(), id, applied);
        try {
            claim.complete();
        } catch (RuntimeException | IOException failure) {
            LOG.error("Reconcile ticket {} against playerdata before any further withdrawal",
                    claim.permit().ticket(), failure);
        }
        inventory.setChanged();
        return applied;
    }
}
