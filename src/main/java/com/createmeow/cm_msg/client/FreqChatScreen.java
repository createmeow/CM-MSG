package com.createmeow.cm_msg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * 带发送列表面板的聊天界面：面板绘制在右侧，优先处理面板区域的鼠标与键盘输入。
 */
public class FreqChatScreen extends ChatScreen {
    private final FrequencyPanel panel = new FrequencyPanel();

    public FreqChatScreen(String originalText) {
        super(originalText);
    }

    @Override
    protected void init() {
        super.init();
        this.panel.init(this.width, this.height, this.font);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.panel.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.panel.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        this.panel.unfocusAll();
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.panel.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (this.panel.charTyped(character, modifiers)) {
            return true;
        }
        return super.charTyped(character, modifiers);
    }
}
