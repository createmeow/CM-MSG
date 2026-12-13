package com.createmeow.cm_msg.client;

import com.createmeow.cm_msg.CommunicatorFrequencies;
import com.createmeow.cm_msg.CommunicatorItem;
import com.createmeow.cm_msg.Config;
import com.createmeow.cm_msg.RequestSendTargetsPayload;
import com.createmeow.cm_msg.SetFrequenciesPayload;
import com.createmeow.cm_msg.SetSendTargetsPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * 聊天界面右侧的发送列表面板：
 * 行 0 = 附近，行 1~5 = 主/副频率（勾选决定消息发往的目标，输入框可快捷修改频率并同步至背包中所有通讯器）。
 */
public class FrequencyPanel {
    /** 行数：0 = 附近，1~5 = 主/副频率槽位 */
    public static final int ROWS = 6;
    private static final int ROW_HEIGHT = 14;
    private static final int PANEL_PADDING = 4;
    private static final int PANEL_WIDTH = 112;
    private static final int FIELD_WIDTH = 52;
    private static final int FIELD_HEIGHT = 12;

    /** 勾选状态（跨界面保留）：下标 0 = 附近，1~5 = 频率槽位行 */
    private static final boolean[] CHECKED = new boolean[ROWS];
    /** 最近一次同步到服务端的频率列表，避免重复发包 */
    private static List<Float> lastSynced = null;

    static {
        for (int i = 0; i < ROWS; i++) {
            CHECKED[i] = true;
        }
    }

    /** 接收服务端同步的勾选状态（玩家加入世界时由主类触发） */
    public static void applyTargets(byte bits) {
        for (int i = 0; i < ROWS; i++) {
            CHECKED[i] = (bits & (1 << i)) != 0;
        }
    }

    private final EditBox[] freqFields = new EditBox[CommunicatorFrequencies.MAX_FREQUENCIES];
    private int x;
    private int y;
    private int panelHeight;

    public void init(int screenWidth, int screenHeight, Font font) {
        this.panelHeight = PANEL_PADDING * 2 + ROWS * ROW_HEIGHT + 10;
        this.x = screenWidth - PANEL_WIDTH - 4;
        this.y = screenHeight - 24 - this.panelHeight;

        List<Float> current = CommunicatorFrequencies.get(findCommunicator());
        lastSynced = List.copyOf(current);

        for (int i = 0; i < freqFields.length; i++) {
            EditBox box = new EditBox(font, this.x + 16, this.y + PANEL_PADDING + (i + 1) * ROW_HEIGHT + 1,
                    FIELD_WIDTH, FIELD_HEIGHT, Component.empty());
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
            box.setHint(Component.translatable("cm_msg.panel.hint"));
            final int index = i;
            box.setResponder(s -> onFrequencyEdited(index, s));
            this.freqFields[i] = box;
        }

        // 向服务端请求已保存的勾选状态（不依赖登录同步包的送达时机）
        PacketDistributor.sendToServer(new RequestSendTargetsPayload());
    }

    /** 输入框内容变化：解析完整且有效时，同步至背包中的所有通讯器 */
    private void onFrequencyEdited(int index, String text) {
        if (findCommunicator().isEmpty()) {
            return; // 无通讯器时不同步
        }
        List<Float> frequencies = buildFrequencyList();
        if (frequencies == null || frequencies.equals(lastSynced)) {
            return;
        }
        lastSynced = frequencies;
        PacketDistributor.sendToServer(new SetFrequenciesPayload(frequencies));
    }

    /** 由 5 个输入框构建固定 5 槽位频率列表；主频率为空或值非法时返回 null（不同步） */
    private List<Float> buildFrequencyList() {
        List<Float> frequencies = new ArrayList<>(CommunicatorFrequencies.MAX_FREQUENCIES);
        for (int i = 0; i < freqFields.length; i++) {
            String raw = freqFields[i] == null ? "" : freqFields[i].getValue().trim();
            if (raw.isEmpty()) {
                if (i == 0) {
                    return null; // 主频率不能为空
                }
                frequencies.add(CommunicatorFrequencies.UNUSED);
                continue;
            }
            float freq;
            try {
                freq = Float.parseFloat(raw);
            } catch (NumberFormatException e) {
                return null; // 未输入完成，暂不同步
            }
            if (!CommunicatorFrequencies.isValid(freq)) {
                return null; // 超出范围，不同步
            }
            frequencies.add(freq);
        }
        return frequencies;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseX < x || mouseX >= x + PANEL_WIDTH || mouseY < y || mouseY >= y + panelHeight) {
            return false;
        }
        // 面板内的所有点击都不透传给聊天界面
        if (button != 0) {
            return true;
        }
        boolean hasComm = !findCommunicator().isEmpty();
        int row = rowAt(mouseY);
        if (row < 0) {
            unfocusAll();
            return true;
        }
        int rowY = y + PANEL_PADDING + row * ROW_HEIGHT;
        boolean overCheckbox = mouseX >= x + 4 && mouseX <= x + 14;

        if (overCheckbox) {
            if (row == 0 || hasComm) {
                toggle(row);
            }
            unfocusAll();
        } else if (row > 0 && hasComm) {
            // 点击输入框区域：聚焦该输入框
            EditBox clicked = freqFields[row - 1];
            for (EditBox box : freqFields) {
                box.setFocused(false);
            }
            clicked.setFocused(true);
        } else {
            unfocusAll();
        }
        return true;
    }

    private void toggle(int row) {
        CHECKED[row] = !CHECKED[row];
        byte bits = 0;
        for (int i = 0; i < ROWS; i++) {
            if (CHECKED[i]) {
                bits |= (byte) (1 << i);
            }
        }
        PacketDistributor.sendToServer(new SetSendTargetsPayload(bits));
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        for (EditBox box : freqFields) {
            if (box != null && box.isFocused()) {
                if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                    box.setFocused(false);
                    return false; // 交给聊天界面关闭
                }
                if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_TAB) {
                    box.setFocused(false);
                    return true;
                }
                return box.keyPressed(keyCode, scanCode, modifiers);
            }
        }
        return false;
    }

    public boolean charTyped(char ch, int modifiers) {
        for (EditBox box : freqFields) {
            if (box != null && box.isFocused()) {
                return box.charTyped(ch, modifiers);
            }
        }
        return false;
    }

    public void unfocusAll() {
        for (EditBox box : freqFields) {
            if (box != null) {
                box.setFocused(false);
            }
        }
    }

    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        boolean hasComm = !findCommunicator().isEmpty();

        // 面板背景与边框
        graphics.fill(x, y, x + PANEL_WIDTH, y + panelHeight, 0xB0000000);
        graphics.fill(x, y, x + PANEL_WIDTH, y + 1, 0xFF555555);
        graphics.fill(x, y + panelHeight - 1, x + PANEL_WIDTH, y + panelHeight, 0xFF555555);
        graphics.fill(x, y, x + 1, y + panelHeight, 0xFF555555);
        graphics.fill(x + PANEL_WIDTH - 1, y, x + PANEL_WIDTH, y + panelHeight, 0xFF555555);

        // 行 0：附近
        int row0Y = y + PANEL_PADDING;
        drawCheckbox(graphics, x + 4, row0Y + 2, CHECKED[0], true);
        graphics.drawString(font, Component.translatable("cm_msg.panel.row.nearby"), x + 16, row0Y + 3, 0xFFFFFF, true);

        // 行 1~5：频率输入框
        for (int i = 1; i < ROWS; i++) {
            int rowY = y + PANEL_PADDING + i * ROW_HEIGHT;
            EditBox box = freqFields[i - 1];
            box.setEditable(hasComm);
            box.setTextColor(hasComm ? 0xE0E0E0 : 0x707070);
            drawCheckbox(graphics, x + 4, rowY + 2, hasComm && CHECKED[i], hasComm);
            box.render(graphics, mouseX, mouseY, partialTick);
            graphics.drawString(font, "Hz", x + 16 + FIELD_WIDTH + 4, rowY + 3, 0xA0A0A0, false);
        }

        // 无通讯器红字警告
        if (!hasComm) {
            graphics.drawString(font, Component.translatable("cm_msg.panel.tooltip.no_comm"),
                    x + PANEL_PADDING, y + panelHeight - 12, 0xFF5555, true);
        }

        // 悬停描述（正在编辑的行不显示，避免干扰输入）
        int row = hoveredRow(mouseX, mouseY);
        if (row >= 0 && !(row >= 1 && freqFields[row - 1] != null && freqFields[row - 1].isFocused())) {
            graphics.renderComponentTooltip(font, buildTooltip(row, hasComm), mouseX, mouseY);
        }
    }

    private void drawCheckbox(GuiGraphics graphics, int cx, int cy, boolean checked, boolean enabled) {
        graphics.fill(cx, cy, cx + 9, cy + 9, 0xFFA0A0A0);
        graphics.fill(cx + 1, cy + 1, cx + 8, cy + 8, 0xFF000000);
        if (checked) {
            graphics.fill(cx + 2, cy + 2, cx + 7, cy + 7, enabled ? 0xFF3BD13B : 0xFF707070);
        }
    }

    private int rowAt(double mouseY) {
        int row = (int) ((mouseY - y - PANEL_PADDING) / ROW_HEIGHT);
        if (row < 0 || row >= ROWS || mouseY >= y + panelHeight - 12) {
            return -1; // 底部红字区域不属于任何行
        }
        return row;
    }

    private int hoveredRow(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + PANEL_WIDTH || mouseY < y || mouseY >= y + panelHeight) {
            return -1;
        }
        return rowAt(mouseY);
    }

    private List<Component> buildTooltip(int row, boolean hasComm) {
        List<Component> lines = new ArrayList<>();
        if (row == 0) {
            lines.add(Component.translatable("cm_msg.panel.row.nearby").withStyle(ChatFormatting.YELLOW));
            lines.add(Component.translatable("cm_msg.panel.tooltip.nearby1",
                    CommunicatorFrequencies.format(Config.NEARBY_RANGE.get().floatValue())).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("cm_msg.panel.tooltip.nearby2").withStyle(ChatFormatting.GRAY));
        } else {
            net.minecraft.network.chat.MutableComponent title = row == 1
                    ? Component.translatable("cm_msg.panel.row.main")
                    : Component.translatable("cm_msg.panel.row.sub", row - 1);
            lines.add(title.withStyle(ChatFormatting.AQUA));
            lines.add(Component.translatable("cm_msg.panel.tooltip.freq1").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("cm_msg.panel.tooltip.freq2").withStyle(ChatFormatting.GRAY));
            if (!hasComm) {
                lines.add(Component.translatable("cm_msg.panel.tooltip.no_comm").withStyle(ChatFormatting.RED));
            }
        }
        return lines;
    }

    /** 查找本地玩家背包中的通讯器（含副手） */
    private ItemStack findCommunicator() {
        Inventory inv = Minecraft.getInstance().player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof CommunicatorItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
