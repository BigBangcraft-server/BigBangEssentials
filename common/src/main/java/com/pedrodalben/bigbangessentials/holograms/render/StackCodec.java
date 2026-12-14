package com.pedrodalben.bigbangessentials.holograms.render;

import com.pedrodalben.bigbangessentials.holograms.api.HologramLine;
import com.pedrodalben.bigbangessentials.util.Platform;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.List;

public final class StackCodec {
    private StackCodec() {}

    public static HologramLine capture(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem().copy();
        if (stack.isEmpty()) throw new IllegalArgumentException("Segure um item na mão principal");
        String data = stack.save(player.registryAccess()).toString();
        if (data.length() > 65536) throw new IllegalArgumentException("Dados do item excedem 64 KiB");
        return HologramLine.item(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
            .withExtras(new HologramLine.Extras(List.of(), data, ""));
    }

    public static ItemStack restore(String data) {
        try {
            var tag = TagParser.parseTag(data);
            return ItemStack.parseOptional(Platform.getCurrentServer().registryAccess(), tag);
        } catch (Exception invalid) {
            return new ItemStack(Items.BARRIER);
        }
    }
}
