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
        try {
            return parseBlock(line.blockId());
        } catch (IllegalArgumentException e) {
            return Blocks.BARRIER.defaultBlockState();
        }
    }

    public static BlockState parseBlock(String input) {
        int split = input.indexOf('[');
        var id = ResourceLocation.tryParse(split < 0 ? input : input.substring(0,split));
        if (id == null) throw new IllegalArgumentException("ID de bloco inválido");
        var block = BuiltInRegistries.BLOCK.getOptional(id).orElseThrow(() -> new IllegalArgumentException("Bloco desconhecido"));
        BlockState state = block.defaultBlockState();
        if (split < 0) return state;
        if (!input.endsWith("]")) throw new IllegalArgumentException("Estado de bloco inválido");
        for (String token : input.substring(split+1,input.length()-1).split(",")) {
            var parts = token.split("=",2);
            var property = block.getStateDefinition().getProperty(parts[0]);
            if (parts.length != 2 || property == null) throw new IllegalArgumentException("Propriedade inválida " + token);
            state = apply(state, property, parts[1]);
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState apply(BlockState state,
            net.minecraft.world.level.block.state.properties.Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow(() -> new IllegalArgumentException("Valor inválido " + value)));
    }

    public static ItemStack item(HologramLine line) {
        if (line.contentType() == HologramContentType.ITEM) {
            if (!line.extras().itemData().isEmpty()) return StackCodec.restore(line.extras().itemData());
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
