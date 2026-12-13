package com.createmeow.cm_msg;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 通讯器频率数据组件：固定 5 个槽位（主频率 + 4 个副频率），0 表示槽位未使用。
 * 固定槽位保证聊天面板勾选行与频率一一对应。
 */
public record CommunicatorFrequencies(List<Float> values) {
    public static final int MAX_FREQUENCIES = 5;
    public static final float MIN_FREQ = 5.0F;
    public static final float MAX_FREQ = 958.0F;
    /** 公共频道默认频率 */
    public static final float DEFAULT_FREQ = 127.0F;
    /** 槽位未使用标记 */
    public static final float UNUSED = 0.0F;

    public static final Codec<CommunicatorFrequencies> CODEC = Codec.FLOAT.listOf()
            .xmap(CommunicatorFrequencies::fromList, CommunicatorFrequencies::values);

    private static CommunicatorFrequencies fromList(List<Float> raw) {
        return new CommunicatorFrequencies(normalize(raw));
    }

    public static final StreamCodec<ByteBuf, CommunicatorFrequencies> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public CommunicatorFrequencies decode(ByteBuf buf) {
            List<Float> values = new ArrayList<>(MAX_FREQUENCIES);
            for (int i = 0; i < MAX_FREQUENCIES; i++) {
                values.add(buf.readFloat());
            }
            return new CommunicatorFrequencies(normalize(values));
        }

        @Override
        public void encode(ByteBuf buf, CommunicatorFrequencies value) {
            for (int i = 0; i < MAX_FREQUENCIES; i++) {
                buf.writeFloat(i < value.values().size() ? value.values().get(i) : UNUSED);
            }
        }
    };

    /** 归一化为固定 5 槽位，非法值置为未使用 */
    private static List<Float> normalize(List<Float> raw) {
        List<Float> values = new ArrayList<>(Collections.nCopies(MAX_FREQUENCIES, UNUSED));
        for (int i = 0; i < Math.min(raw.size(), MAX_FREQUENCIES); i++) {
            float f = raw.get(i);
            values.set(i, (f == UNUSED || isValid(f)) ? f : UNUSED);
        }
        return values;
    }

    /** 读取通讯器频率，无组件时返回默认公共频道 */
    public static List<Float> get(ItemStack stack) {
        CommunicatorFrequencies comp = stack.get(createmeowsMsg.FREQUENCIES.get());
        return comp != null ? comp.values() : defaultFrequencies();
    }

    public static List<Float> defaultFrequencies() {
        List<Float> values = new ArrayList<>(Collections.nCopies(MAX_FREQUENCIES, UNUSED));
        values.set(0, DEFAULT_FREQ);
        return values;
    }

    /** 主频率（发送频道），无组件时返回默认公共频道 */
    public static float getMain(ItemStack stack) {
        return get(stack).get(0);
    }

    /** 所有启用的频率（主频率 + 非零副频率），用于 tooltip 展示 */
    public static List<Float> getActive(ItemStack stack) {
        List<Float> active = new ArrayList<>();
        for (float f : get(stack)) {
            if (f > UNUSED) {
                active.add(f);
            }
        }
        return active;
    }

    /** 频率显示格式：整数不带小数点，带小数保留 1 位 */
    public static String format(float freq) {
        if (freq == Math.rint(freq)) {
            return String.valueOf((int) freq);
        }
        return String.format(Locale.ROOT, "%.1f", freq);
    }

    public static boolean isValid(float freq) {
        return freq >= MIN_FREQ && freq <= MAX_FREQ;
    }
}
