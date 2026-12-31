package com.pedrodalben.bigbangessentials.economy.gems.wings;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Private server snapshot. No purchases, identity, or controls are sent over this channel. */
public record BenefitFrame(String wing, String bonus, String state, int seconds,
                           String head, String skill, List<Boost> boosts) implements CustomPacketPayload {
    public record Boost(String title, String detail, int seconds) {}
    public static final Type<BenefitFrame> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
            "bigbangessentials", "benefits/v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BenefitFrame> CODEC = StreamCodec.of(
            (buf, data) -> {
                buf.writeUtf(data.wing, 40).writeUtf(data.bonus, 128).writeUtf(data.state, 128);
                buf.writeVarInt(data.seconds);
                buf.writeUtf(data.head, 40).writeUtf(data.skill, 128);
                buf.writeVarInt(data.boosts.size());
                for (var b : data.boosts) {
                    buf.writeUtf(b.title, 96).writeUtf(b.detail, 192);
                    buf.writeVarInt(b.seconds);
                }
            }, buf -> {
                var wing = buf.readUtf(40);
                var bonus = buf.readUtf(128);
                var state = buf.readUtf(128);
                int seconds = buf.readVarInt();
                var head = buf.readUtf(40);
                var skill = buf.readUtf(128);
                int count = buf.readVarInt();
                if (count < 0 || count > 12 || seconds < 0) throw new IllegalArgumentException("benefits");
                var boosts = new java.util.ArrayList<Boost>();
                for (int i = 0; i < count; i++) {
                    boosts.add(new Boost(buf.readUtf(96), buf.readUtf(192), buf.readVarInt()));
                }
                return new BenefitFrame(wing, bonus, state, seconds, head, skill, List.copyOf(boosts));
            });
    @Override public Type<BenefitFrame> type() { return TYPE; }
}
