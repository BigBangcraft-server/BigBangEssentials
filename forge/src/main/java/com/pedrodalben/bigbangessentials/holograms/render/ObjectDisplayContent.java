package com.pedrodalben.bigbangessentials.holograms.render;

import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.util.Platform;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class ObjectDisplayContent {
    private ObjectDisplayContent() {}

    public static BlockState block(HologramLine line) {
        var id = ResourceLocation.tryParse(line.blockId());
        return (id == null ? Blocks.BARRIER : BuiltInRegistries.BLOCK.getOptional(id).orElse(Blocks.BARRIER)).defaultBlockState();
    }

    public static ItemStack item(HologramLine line) {
        if (line.contentType() == HologramContentType.ITEM) {
            var id = ResourceLocation.tryParse(line.itemId());
            return new ItemStack(id == null ? Items.BARRIER : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.BARRIER));
        }
        ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
        var server = Platform.getCurrentServer();
        var online = server == null || line.headOwner().isBlank() ? null
            : server.getPlayerList().getPlayerByName(line.headOwner());
        var profile = online != null ? online.getGameProfile() : new com.mojang.authlib.GameProfile(
            java.util.UUID.nameUUIDFromBytes(line.persistentValue().getBytes(java.nio.charset.StandardCharsets.UTF_8)),
            line.headOwner().isBlank() ? "Hologram" : line.headOwner());
        if (!line.headTexture().isBlank()) {
            profile.getProperties().put("textures", new com.mojang.authlib.properties.Property("textures", line.headTexture()));
        }
        stack.getOrCreateTag().put("SkullOwner",
            net.minecraft.nbt.NbtUtils.writeGameProfile(new net.minecraft.nbt.CompoundTag(), profile));
        return stack;
    }
}
