package com.createmeow.cm_msg.client;

import com.createmeow.cm_msg.createmeowsMsg;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.lang.reflect.Field;

/**
 * 将原版聊天界面替换为带发送列表面板的聊天界面。
 * 注意：睡觉时的 InBedChatScreen 不能替换，否则会丢失"Leave Bed"按钮和 sendWakeUp() 调用。
 */
@EventBusSubscriber(modid = createmeowsMsg.MODID, value = Dist.CLIENT)
public class ChatPanelHandler {
    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        // 仅替换普通 ChatScreen，排除 InBedChatScreen（睡觉界面）和已替换的 FreqChatScreen
        if (event.getNewScreen() instanceof ChatScreen
                && !(event.getNewScreen() instanceof InBedChatScreen)
                && !(event.getNewScreen() instanceof FreqChatScreen)) {
            event.setNewScreen(new FreqChatScreen(readInitialText((ChatScreen) event.getNewScreen())));
        }
    }

    /** 读取被替换聊天界面的初始文本（如 "/" 前缀），兼容不同版本字段名 */
    private static String readInitialText(ChatScreen screen) {
        // 优先从输入框读取（若已 init）
        try {
            Field input = ChatScreen.class.getDeclaredField("input");
            input.setAccessible(true);
            if (input.get(screen) instanceof EditBox box) {
                return box.getValue();
            }
        } catch (Exception ignored) {
        }
        // Opening 事件触发时尚未 init，退回到构造时保存的文本字段
        for (String name : new String[]{"initial", "originalText"}) {
            try {
                Field field = ChatScreen.class.getDeclaredField(name);
                field.setAccessible(true);
                if (field.get(screen) instanceof String text) {
                    return text;
                }
            } catch (Exception ignored) {
            }
        }
        return "";
    }
}
