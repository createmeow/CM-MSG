package com.createmeow.cm_msg;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端 -> 服务端：同步聊天面板的发送目标勾选状态。
 * bit0 = 附近，bit1~bit5 = 主频率 / 副频率 1~4 行。
 */
public record SetSendTargetsPayload(byte targets) implements CustomPacketPayload {
    public static final Type<SetSendTargetsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(createmeowsMsg.MODID, "set_send_targets"));

    public static final StreamCodec<FriendlyByteBuf, SetSendTargetsPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SetSendTargetsPayload decode(FriendlyByteBuf buf) {
            return new SetSendTargetsPayload(buf.readByte());
        }

        @Override
        public void encode(FriendlyByteBuf buf, SetSendTargetsPayload payload) {
            buf.writeByte(payload.targets());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
