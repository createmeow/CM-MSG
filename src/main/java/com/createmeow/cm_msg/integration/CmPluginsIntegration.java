package com.createmeow.cm_msg.integration;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredItem;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * cm_plugins 模组集成：通过反射访问 cm_plugins 的 [item] 物品展示相关 API。
 * 类隔离：不硬依赖 cm_plugins，仅在运行时通过反射读取。
 */
public final class CmPluginsIntegration {
    private static final String MODID = "cm_plugins";
    private static final String DEFAULT_KEYWORD = "[item]";

    private static Boolean loaded = null;
    private static String cachedKeyword = null;
    private static Item cachedAirItem = null;

    private CmPluginsIntegration() {
    }

    /** cm_plugins 是否已加载 */
    public static boolean isLoaded() {
        if (loaded == null) {
            loaded = ModList.get() != null && ModList.get().isLoaded(MODID);
        }
        return loaded;
    }

    /**
     * 获取 [item] 触发关键词（从 cm_plugins 的配置读取）。
     * cm_plugins 未加载时返回空字符串（不处理 [item]）。
     */
    public static String getItemKeyword() {
        if (!isLoaded()) {
            return "";
        }
        if (cachedKeyword == null) {
            try {
                Class<?> configClass = Class.forName("com.createmeow.cm_plugins.Config");
                Field field = configClass.getField("LITE_ITEM_SHOW_KEYWORD");
                ModConfigSpec.ConfigValue<?> cv = (ModConfigSpec.ConfigValue<?>) field.get(null);
                Object raw = cv.get();
                cachedKeyword = raw != null ? raw.toString() : "";
            } catch (Exception e) {
                // 配置读取失败，用默认关键词
                cachedKeyword = DEFAULT_KEYWORD;
            }
        }
        return cachedKeyword;
    }

    /**
     * 获取 cm_plugins 注册的「空气」占位物品（手上为空时用它作为合法 hover）。
     * cm_plugins 未加载时返回 null（调用方需自行处理空手情况）。
     */
    public static ItemStack getAirItemStack() {
        if (!isLoaded()) {
            return ItemStack.EMPTY;
        }
        if (cachedAirItem == null) {
            try {
                Class<?> pluginClass = Class.forName("com.createmeow.cm_plugins.createmeowsplugins");
                Field field = pluginClass.getField("AIR_ITEM");
                DeferredItem<?> di = (DeferredItem<?>) field.get(null);
                Object itemObj = di.get();
                if (itemObj instanceof Item item) {
                    cachedAirItem = item;
                }
            } catch (Exception e) {
                // 忽略
            }
        }
        return cachedAirItem != null ? new ItemStack(cachedAirItem) : ItemStack.EMPTY;
    }

    /**
     * 检查玩家是否被禁言（cm_plugins 的 LegacyPluginData.isMuted）。
     * cm_plugins 未加载时返回 false。
     */
    public static boolean isMuted(UUID uuid) {
        if (!isLoaded()) {
            return false;
        }
        try {
            Class<?> dataClass = Class.forName("com.createmeow.cm_plugins.LegacyPluginData");
            Method method = dataClass.getMethod("isMuted", UUID.class);
            return (boolean) method.invoke(null, uuid);
        } catch (Exception e) {
            return false;
        }
    }
}
