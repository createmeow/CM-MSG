package com.createmeow.cm_msg;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端 -> 服务端：保存通讯器频率设置（固定 5 槽位，0 = 未使用）
 */
public record SetFrequenciesPayload(List<Float> frequencies) implements CustomPacketPayload {
    public static final Type<SetFrequenciesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(createmeowsMsg.MODID, "set_frequencies"));

    public static final StreamCodec<FriendlyByteBuf, SetFrequenciesPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SetFrequenciesPayload decode(FriendlyByteBuf buf) {
            List<Float> frequencies = new ArrayList<>(CommunicatorFrequencies.MAX_FREQUENCIES);
            for (int i = 0; i < CommunicatorFrequencies.MAX_FREQUENCIES; i++) {
                frequencies.add(buf.readFloat());
            }
            return new SetFrequenciesPayload(frequencies);
        }

        @Override
        public void encode(FriendlyByteBuf buf, SetFrequenciesPayload payload) {
            for (int i = 0; i < CommunicatorFrequencies.MAX_FREQUENCIES; i++) {
                float f = i < payload.frequencies().size() ? payload.frequencies().get(i) : CommunicatorFrequencies.UNUSED;
                buf.writeFloat(f);
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
