package com.pedrodalben.bigbangessentials.fabric.bank;

import com.google.gson.JsonParser;
import com.pedrodalben.bigbangessentials.inventory.PlayerListSaveInvoker;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

record CobbleDollarsBank(Method balanceMethod, Method setMethod, Method updateAccount, Method accountFile) {
    static final String VERSION = "2.0.0+Beta-6.1+1.21.1";

    static CobbleDollarsBank load() throws ReflectiveOperationException {
        var mod = FabricLoader.getInstance().getModContainer("cobbledollars").orElse(null);
        if (mod == null || !VERSION.equals(mod.getMetadata().getVersion().getFriendlyString())) return null;
        var api = Class.forName("fr.harmex.cobbledollars.common.utils.extensions.PlayerExtensionKt");
        return new CobbleDollarsBank(api.getMethod("getCobbleDollars", Player.class),
                api.getMethod("setCobbleDollars", Player.class, BigInteger.class),
                api.getMethod("updateCobbleDollarsAccount", ServerPlayer.class),
                api.getMethod("getAccountFile", UUID.class, MinecraftServer.class));
    }

    BigInteger balance(ServerPlayer player) throws ReflectiveOperationException {
        return (BigInteger) balanceMethod.invoke(null, player);
    }

    void debit(ServerPlayer player, BigInteger expected) throws ReflectiveOperationException, IOException {
        setMethod.invoke(null, player, expected);
        if (!expected.equals(balance(player))) throw new IOException("Saldo online divergente");
        MinecraftServer server = player.getServer();
        ((PlayerListSaveInvoker) server.getPlayerList()).bigbangessentials$save(player);
        Path playerFile = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getStringUUID() + ".dat");
        force(playerFile);
        var nbt = NbtIo.readCompressed(playerFile, NbtAccounter.unlimitedHeap());
        if (!expected.toString().equals(nbt.getString("CobbleDollars"))) {
            throw new IOException("Saldo do NBT divergente");
        }

        updateAccount.invoke(null, player);
        Path mirror = ((File) accountFile.invoke(null, player.getUUID(), server)).toPath();
        force(mirror);
        try (var reader = Files.newBufferedReader(mirror)) {
            var diskBalance = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonPrimitive("cobbledollars");
            if (diskBalance == null || !expected.toString().equals(diskBalance.getAsString())) {
                throw new IOException("Saldo do arquivo de conta divergente");
            }
        }
    }

    private static void force(Path path) throws IOException {
        try (var file = FileChannel.open(path, StandardOpenOption.WRITE)) {
            file.force(true);
        }
        try (var directory = FileChannel.open(path.getParent(), StandardOpenOption.READ)) {
            directory.force(true);
        }
    }
}
