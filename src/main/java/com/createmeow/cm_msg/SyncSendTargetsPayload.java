package com.createmeow.cm_msg;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 服务端 -> 客户端：同步玩家保存的发送目标勾选状态。
 * 通常在玩家加入世界时发送，让客户端恢复上次的选择。
 */
public record SyncSendTargetsPayload(byte targets) implements CustomPacketPayload {
    public static final Type<SyncSendTargetsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(createmeowsMsg.MODID, "sync_send_targets"));

    public static final StreamCodec<FriendlyByteBuf, SyncSendTargetsPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncSendTargetsPayload decode(FriendlyByteBuf buf) {
            return new SyncSendTargetsPayload(buf.readByte());
        }

        @Override
        public void encode(FriendlyByteBuf buf, SyncSendTargetsPayload payload) {
            buf.writeByte(payload.targets());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
