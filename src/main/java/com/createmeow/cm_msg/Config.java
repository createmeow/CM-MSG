package com.createmeow.cm_msg;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue CUSTOM_MODEL_DATA = BUILDER
            .comment("Custom model data for the communicator item")
            .defineInRange("customModelData", 10001, 0, Integer.MAX_VALUE);

    public static final ModConfigSpec.DoubleValue NEARBY_RANGE = BUILDER
            .comment("Range (in blocks) of nearby chat for players without a communicator")
            .defineInRange("nearbyMessageRange", 20.0, 1.0, 1000.0);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TEAM_COLORS = BUILDER
            .comment("Team color mappings (format: team_name:color_code, e.g. 红队:§c)")
            .defineListAllowEmpty("teamColors", List.of(
                    "红队:§c",
                    "蓝队:§9",
                    "绿队:§a",
                    "黄队:§e",
                    "紫队:§5",
                    "灰队:§7",
                    "default:§f"
            ), entry -> entry instanceof String);

    static final ModConfigSpec SPEC = BUILDER.build();
}
