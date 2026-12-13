package com.createmeow.cm_msg;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端 -> 服务端：请求当前玩家的发送目标勾选状态。
 * 聊天面板每次打开时发送，保证客户端显示的始终是服务端保存的真实状态。
 */
public record RequestSendTargetsPayload() implements CustomPacketPayload {
    public static final Type<RequestSendTargetsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(createmeowsMsg.MODID, "request_send_targets"));

    public static final StreamCodec<FriendlyByteBuf, RequestSendTargetsPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public RequestSendTargetsPayload decode(FriendlyByteBuf buf) {
            return new RequestSendTargetsPayload();
        }

        @Override
        public void encode(FriendlyByteBuf buf, RequestSendTargetsPayload payload) {
            // 无字段
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
