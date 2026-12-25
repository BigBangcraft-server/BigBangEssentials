package com.pedrodalben.bigbangessentials.fabric.regions;

import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Wire contract with BigBangEssentials Fabric. Send only effective noPush chunks.
record Frame(Map<ResourceLocation, Set<Long>> chunks) implements CustomPacketPayload {
    static final Type<Frame> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("bigminecraftaddons", "regions/no_push_v1"));
    static final StreamCodec<RegistryFriendlyByteBuf, Frame> CODEC = StreamCodec.of(
        (buf, frame) -> {
            buf.writeVarInt(frame.chunks.size());
            frame.chunks.forEach((dimension, positions) -> {
                buf.writeResourceLocation(dimension);
                buf.writeCollection(positions, (out, pos) -> out.writeLong(pos));
            });
        },
        buf -> {
            int count = buf.readVarInt();
            if (count < 0 || count > 128) throw new IllegalArgumentException("Invalid dimension count");
            var result = new HashMap<ResourceLocation, Set<Long>>();
            int remaining = 65536;
            for (int i = 0; i < count; i++) {
                var dim = buf.readResourceLocation();
                int size = buf.readVarInt();
                if (size < 0 || size > remaining) throw new IllegalArgumentException("Invalid chunk count");
                remaining -= size;
                var positions = new HashSet<Long>();
                for (int j = 0; j < size; j++) positions.add(buf.readLong());
                result.put(dim, positions);
            }
            return new Frame(result);
        }
    );

    @Override public Type<Frame> type() { return TYPE; }
}
