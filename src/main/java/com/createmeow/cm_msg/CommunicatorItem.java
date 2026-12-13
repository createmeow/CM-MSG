package com.createmeow.cm_msg;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

public class CommunicatorItem extends Item {
    public CommunicatorItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("§6便携式通讯器");
    }

    /** 手持右键打开频率设置界面 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            com.createmeow.cm_msg.client.FrequencyScreen.open(hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cm_msg.tooltip.usage").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cm_msg.tooltip.encryption").withStyle(ChatFormatting.DARK_GRAY));

        List<Float> frequencies = CommunicatorFrequencies.getActive(stack);
        if (frequencies.isEmpty()) {
            return;
        }

        tooltip.add(Component.translatable("cm_msg.tooltip.frequency",
                CommunicatorFrequencies.format(frequencies.get(0))).withStyle(ChatFormatting.AQUA));

        if (frequencies.size() > 1) {
            StringBuilder subs = new StringBuilder();
            for (int i = 1; i < frequencies.size(); i++) {
                if (i > 1) {
                    subs.append(", ");
                }
                subs.append(CommunicatorFrequencies.format(frequencies.get(i))).append(" Hz");
            }
            tooltip.add(Component.translatable("cm_msg.tooltip.subfrequency", subs.toString())
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
