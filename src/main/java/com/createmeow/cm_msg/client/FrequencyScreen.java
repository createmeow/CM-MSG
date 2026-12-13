package com.createmeow.cm_msg.client;

import com.createmeow.cm_msg.CommunicatorFrequencies;
import com.createmeow.cm_msg.SetFrequenciesPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * 通讯器频率设置界面：主频率 + 4 个可选副频率，范围 5.0~958.0，支持 1 位小数
 */
public class FrequencyScreen extends Screen {
    private static final int FIELD_COUNT = CommunicatorFrequencies.MAX_FREQUENCIES;
    /** 每行高度（输入框实际渲染含边框约 20px，需留出标签空间） */
    private static final int ROW_HEIGHT = 34;

    private final InteractionHand hand;
    private final EditBox[] fields = new EditBox[FIELD_COUNT];
    private Component error;
    private int startY;

    public FrequencyScreen(InteractionHand hand) {
        super(Component.translatable("cm_msg.screen.frequency.title"));
        this.hand = hand;
    }

    public static void open(InteractionHand hand) {
        Minecraft.getInstance().setScreen(new FrequencyScreen(hand));
    }

    @Override
    protected void init() {
        ItemStack stack = this.minecraft.player.getItemInHand(this.hand);
        List<Float> current = CommunicatorFrequencies.get(stack);

        // 整体垂直居中，最小留 36px 顶部空间（避开标题）
        this.startY = Math.max(36, (this.height - (FIELD_COUNT * ROW_HEIGHT + 38)) / 2 + 6);
        int x = this.width / 2 - 100;
        for (int i = 0; i < FIELD_COUNT; i++) {
            Component label = i == 0
                    ? Component.translatable("cm_msg.screen.frequency.main")
                    : Component.translatable("cm_msg.screen.frequency.sub", i);
            EditBox box = new EditBox(this.font, x, this.startY + i * ROW_HEIGHT, 200, 18, label);
            box.setMaxLength(6);
            // 仅允许数字和最多 1 位小数点
            box.setFilter(s -> s.isEmpty() || s.matches("\\d{0,3}(\\.\\d?)?"));
            float cur = i < current.size() ? current.get(i) : CommunicatorFrequencies.UNUSED;
            String value = cur > CommunicatorFrequencies.UNUSED ? CommunicatorFrequencies.format(cur) : "";
            if (value.isEmpty() && i == 0) {
                // 主频率预填充公共频道
                value = CommunicatorFrequencies.format(CommunicatorFrequencies.DEFAULT_FREQ);
            }
            box.setValue(value);
            if (i > 0) {
                box.setHint(Component.translatable("cm_msg.screen.frequency.hint"));
            }
            addRenderableWidget(box);
            this.fields[i] = box;
        }

        int buttonY = this.startY + FIELD_COUNT * ROW_HEIGHT + 8;
        addRenderableWidget(Button.builder(Component.translatable("cm_msg.screen.save"), b -> this.save())
                .bounds(this.width / 2 - 102, buttonY, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("cm_msg.screen.cancel"), b -> this.onClose())
                .bounds(this.width / 2 + 4, buttonY, 98, 20).build());
    }

    private void save() {
        this.error = null;
        List<Float> frequencies = new ArrayList<>(java.util.Collections.nCopies(FIELD_COUNT, CommunicatorFrequencies.UNUSED));
        for (int i = 0; i < FIELD_COUNT; i++) {
            String raw = this.fields[i].getValue().trim();
            if (raw.isEmpty()) {
                if (i == 0) {
                    this.error = Component.translatable("cm_msg.screen.error.empty");
                    return;
                }
                continue; // 副频率可选，留空即不使用
            }
            float freq;
            try {
                freq = Float.parseFloat(raw);
            } catch (NumberFormatException e) {
                freq = -1.0F;
            }
            if (!CommunicatorFrequencies.isValid(freq)) {
                this.error = Component.translatable("cm_msg.screen.error.range",
                        CommunicatorFrequencies.format(CommunicatorFrequencies.MIN_FREQ),
                        CommunicatorFrequencies.format(CommunicatorFrequencies.MAX_FREQ));
                return;
            }
            frequencies.set(i, freq);
        }

        PacketDistributor.sendToServer(new SetFrequenciesPayload(frequencies));
        this.onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 14, 0xFFFFFF);

        for (int i = 0; i < FIELD_COUNT; i++) {
            Component label = i == 0
                    ? Component.translatable("cm_msg.screen.frequency.main")
                    : Component.translatable("cm_msg.screen.frequency.sub", i);
            EditBox box = this.fields[i];
            graphics.drawString(this.font, label, box.getX(), box.getY() - 12, 0xA0A0A0);
        }

        if (this.error != null) {
            graphics.drawCenteredString(this.font, this.error, this.width / 2, this.height - 49, 0xFF5555);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
