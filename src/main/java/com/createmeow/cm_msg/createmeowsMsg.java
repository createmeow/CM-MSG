package com.createmeow.cm_msg;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.logging.LogUtils;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.MessageArgument;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mod(createmeowsMsg.MODID)
public class createmeowsMsg {
    public static final String MODID = "cm_msg";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MODID);

    public static final DeferredItem<CommunicatorItem> COMMUNICATOR = ITEMS.register("communicator",
            () -> new CommunicatorItem(new Item.Properties()
                    .stacksTo(1)
                    .component(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(10001))));

    /** 通讯器频率数据组件（固定 5 槽位：主频率 + 副频率，0 = 未使用） */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CommunicatorFrequencies>> FREQUENCIES =
            DATA_COMPONENTS.register("frequencies", () -> DataComponentType.<CommunicatorFrequencies>builder()
                    .persistent(CommunicatorFrequencies.CODEC)
                    .networkSynchronized(CommunicatorFrequencies.STREAM_CODEC)
                    .build());

    /** 玩家持久化数据中保存发送目标勾选状态的键（随玩家 NBT 存档，跨重启保留） */
    private static final String SEND_TARGETS_TAG = "cm_msg_send_targets";
    /** 默认全部勾选 */
    public static final byte DEFAULT_SEND_TARGETS = 0x3F;

    public createmeowsMsg(IEventBus modEventBus, ModContainer modContainer) {
        ITEMS.register(modEventBus);
        DATA_COMPONENTS.register(modEventBus);
        // 载荷注册是 mod 总线事件，用 addListener 监听（本类其余事件在游戏总线）
        modEventBus.addListener(this::onRegisterPayloads);
        NeoForge.EVENT_BUS.register(this);
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    /** 注册客户端 <-> 服务端的数据包 */
    private void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(SetFrequenciesPayload.TYPE, SetFrequenciesPayload.STREAM_CODEC, this::handleSetFrequencies);
        registrar.playToServer(SetSendTargetsPayload.TYPE, SetSendTargetsPayload.STREAM_CODEC, this::handleSetSendTargets);
        registrar.playToServer(RequestSendTargetsPayload.TYPE, RequestSendTargetsPayload.STREAM_CODEC, this::handleRequestSendTargets);
        // S2C：用 lambda 包裹客户端调用，避免服务端类加载时引用 client 包中的 FrequencyPanel
        registrar.playToClient(SyncSendTargetsPayload.TYPE, SyncSendTargetsPayload.STREAM_CODEC, this::handleSyncSendTargets);
    }

    /** 客户端处理服务端同步的勾选状态：仅在客户端执行 */
    private void handleSyncSendTargets(final SyncSendTargetsPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                com.createmeow.cm_msg.client.FrequencyPanel.applyTargets(payload.targets());
            }
        });
    }

    /**
     * 保存频率设置：主频率必须有效；副频率允许为未使用（0）。
     * 同步至玩家背包中的所有通讯器（含副手）。
     */
    private void handleSetFrequencies(final SetFrequenciesPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            List<Float> in = payload.frequencies();
            if (in.size() != CommunicatorFrequencies.MAX_FREQUENCIES) {
                return;
            }
            // 服务端校验：主频率必须有效，副频率允许 0（未使用）
            float main = in.get(0);
            if (!CommunicatorFrequencies.isValid(main)) {
                return;
            }
            List<Float> frequencies = new ArrayList<>(CommunicatorFrequencies.MAX_FREQUENCIES);
            frequencies.add(main);
            for (int i = 1; i < in.size(); i++) {
                float f = in.get(i);
                boolean usable = f == CommunicatorFrequencies.UNUSED || CommunicatorFrequencies.isValid(f);
                frequencies.add(usable ? f : CommunicatorFrequencies.UNUSED);
            }

            Inventory inv = player.getInventory();
            boolean applied = false;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = inv.getItem(i);
                if (!stack.isEmpty() && stack.getItem() instanceof CommunicatorItem) {
                    stack.set(FREQUENCIES.get(), new CommunicatorFrequencies(frequencies));
                    applied = true;
                }
            }
        });
    }

    /** 保存玩家的发送目标勾选状态（写入玩家持久化 NBT，跨退出/服务器重启保留），并回显给客户端 */
    private void handleSetSendTargets(final SetSendTargetsPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                byte targets = (byte) (payload.targets() & DEFAULT_SEND_TARGETS);
                setSendTargets(player, targets);
                // 回显服务端最终值，保证客户端显示与服务端一致
                PacketDistributor.sendToPlayer(player, new SyncSendTargetsPayload(targets));
            }
        });
    }

    /** 客户端请求当前勾选状态：直接读取持久化数据返回 */
    private void handleRequestSendTargets(final RequestSendTargetsPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                PacketDistributor.sendToPlayer(player, new SyncSendTargetsPayload(getSendTargets(player)));
            }
        });
    }

    /** 读取玩家持久化的发送目标勾选状态，未设置过时返回默认全选 */
    private static byte getSendTargets(ServerPlayer player) {
        var data = player.getPersistentData();
        return data.contains(SEND_TARGETS_TAG) ? data.getByte(SEND_TARGETS_TAG) : DEFAULT_SEND_TARGETS;
    }

    /** 写入玩家持久化的发送目标勾选状态 */
    private static void setSendTargets(ServerPlayer player, byte targets) {
        player.getPersistentData().putByte(SEND_TARGETS_TAG, targets);
    }

    /** 玩家加入世界时同步已保存的发送目标勾选状态到客户端 */
    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new SyncSendTargetsPayload(getSendTargets(player)));
        }
    }

    /** 死亡重生时实体重建，手动复制持久化的勾选状态 */
    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer newPlayer
                && event.getOriginal() instanceof ServerPlayer oldPlayer) {
            setSendTargets(newPlayer, getSendTargets(oldPlayer));
        }
    }

    /**
     * 聊天分发：HIGHEST 优先级先于 cm_plugins（HIGH）执行。
     * - 玩家被禁言时不取消事件，交给 cm_plugins 处理禁言提示
     * - 消息含 [item] 关键词时，把关键词替换为带 hover 的物品 Component，按勾选目标分发
     * - 其余消息按勾选目标（附近/频率）分发
     */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public void onServerChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        String rawText = event.getRawText();

        // cm_plugins 禁言检查：被禁言时不拦截，交给 cm_plugins 处理
        if (com.createmeow.cm_msg.integration.CmPluginsIntegration.isMuted(player.getUUID())) {
            return;
        }

        // 拦截原生聊天，按发送目标自行分发
        event.setCanceled(true);

        byte targets = getSendTargets(player);
        ItemStack communicator = getCommunicatorStack(player);
        List<Float> frequencies = CommunicatorFrequencies.get(communicator);
        List<ServerPlayer> players = player.getServer().getPlayerList().getPlayers();

        // 构造消息内容：检测 [item] 关键词，有则替换为带 hover 的物品 Component
        Component messageContent = buildMessageContent(player, rawText);

        // 无线电广播：按勾选的主/副频率发送（bit1~bit5 对应频率槽位）
        Set<Float> broadcast = new HashSet<>();
        for (int row = 1; row <= CommunicatorFrequencies.MAX_FREQUENCIES; row++) {
            if ((targets & (1 << row)) == 0 || frequencies.size() < row) {
                continue;
            }
            float freq = frequencies.get(row - 1);
            if (freq <= CommunicatorFrequencies.UNUSED || !broadcast.add(freq)) {
                continue;
            }
            Component radioMessage = buildRadioMessage(player, freq, messageContent);
            for (ServerPlayer recipient : players) {
                if (receivesFrequency(recipient, freq)) {
                    recipient.sendSystemMessage(radioMessage);
                }
            }
        }

        // 附近广播（bit0）：仅 20 格内可见，不显示发送者
        if ((targets & 0x1) != 0) {
            Component nearbyMessage = Component.literal("\u00A77附近: \u00A7f").append(messageContent);
            double rangeSq = Config.NEARBY_RANGE.get() * Config.NEARBY_RANGE.get();
            for (ServerPlayer recipient : players) {
                if (recipient.level() == player.level() && recipient.distanceToSqr(player) <= rangeSq) {
                    recipient.sendSystemMessage(nearbyMessage);
                }
            }
            // 附近聊天会吸引范围内的敌对生物
            attractHostileMobs(player, Config.NEARBY_RANGE.get());
        }
    }

    /**
     * 构造消息内容 Component：如果消息包含 cm_plugins 的 [item] 关键词，
     * 把关键词替换为带 HoverEvent.SHOW_ITEM 的物品组件（空手时用 cm_plugins 的空气占位物品）。
     * 不含关键词或 cm_plugins 未加载时，返回普通文本 Component。
     */
    private Component buildMessageContent(ServerPlayer player, String rawText) {
        String keyword = com.createmeow.cm_msg.integration.CmPluginsIntegration.getItemKeyword();
        if (keyword.isEmpty() || !rawText.contains(keyword)) {
            return Component.literal(rawText);
        }

        int idx = rawText.indexOf(keyword);
        String left = idx > 0 ? rawText.substring(0, idx) : "";
        String right = idx >= 0 ? rawText.substring(idx + keyword.length()) : "";

        ItemStack held = player.getMainHandItem();
        ItemStack show = held.isEmpty()
                ? com.createmeow.cm_msg.integration.CmPluginsIntegration.getAirItemStack()
                : held;

        if (show.isEmpty()) {
            // cm_plugins 未加载且空手，不展示物品
            return Component.literal(rawText);
        }

        Component itemComponent = Component.literal("[")
                .append(show.getHoverName())
                .append(show.getCount() > 1 ? " x" + show.getCount() : "")
                .append("]")
                .withStyle(style -> style.withHoverEvent(
                        new net.minecraft.network.chat.HoverEvent(
                                net.minecraft.network.chat.HoverEvent.Action.SHOW_ITEM,
                                new net.minecraft.network.chat.HoverEvent.ItemStackInfo(show))));

        MutableComponent result = Component.literal(left);
        result.append(itemComponent);
        result.append(Component.literal(right));
        return result;
    }

    /** 让范围内敌对生物以发送者为攻击目标 */
    private void attractHostileMobs(ServerPlayer player, double range) {
        for (Monster monster : player.level().getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(range))) {
            monster.setTarget(player);
        }
    }

    /** 接收者是否调到指定频率（主频率或任意副频率） */
    private boolean receivesFrequency(ServerPlayer recipient, float freq) {
        ItemStack communicator = getCommunicatorStack(recipient);
        if (communicator.isEmpty()) {
            return false;
        }
        for (float f : CommunicatorFrequencies.get(communicator)) {
            if (f > CommunicatorFrequencies.UNUSED && Math.abs(f - freq) < 1.0E-4F) {
                return true;
            }
        }
        return false;
    }

    /** 格式：[频率] 玩家名: 消息（消息为 Component，支持物品 hover） */
    private Component buildRadioMessage(ServerPlayer player, float freq, Component message) {
        MutableComponent component = Component.literal("");
        component.append(Component.literal("\u00A79[" + CommunicatorFrequencies.format(freq) + "]\u00A7r "));
        component.append(Component.literal(getTeamColor(player) + player.getScoreboardName()));
        component.append(Component.literal("\u00A7f: "));
        component.append(message);
        return component;
    }

    private String getTeamColor(ServerPlayer player) {
        Map<String, String> teamColors = parseTeamColors(Config.TEAM_COLORS.get());

        // Try to get player's scoreboard team
        var scoreboard = player.getScoreboard();
        var team = scoreboard.getPlayersTeam(player.getScoreboardName());

        if (team != null) {
            String teamName = team.getName();
            if (teamColors.containsKey(teamName)) {
                return teamColors.get(teamName);
            }

            // Try Minecraft's team color
            ChatFormatting color = team.getColor();
            if (color != ChatFormatting.RESET) {
                return color.toString();
            }
        }

        // Fallback to default color
        return teamColors.getOrDefault("default", "§f");
    }

    private static Map<String, String> parseTeamColors(List<? extends String> rawList) {
        Map<String, String> result = new HashMap<>();
        for (String entry : rawList) {
            int colonIndex = entry.indexOf(':');
            if (colonIndex > 0) {
                String key = entry.substring(0, colonIndex);
                String value = entry.substring(colonIndex + 1);
                if (!key.isEmpty()) {
                    result.put(key, value);
                }
            }
        }
        return result;
    }

    /** 查找玩家背包中的通讯器（含副手），无则返回 ItemStack.EMPTY */
    private ItemStack getCommunicatorStack(ServerPlayer player) {
        Inventory inv = player.getInventory();
        // Check main inventory
        for (ItemStack stack : inv.items) {
            if (!stack.isEmpty() && stack.getItem() instanceof CommunicatorItem) {
                return stack;
            }
        }
        // Check offhand
        ItemStack offhand = inv.offhand.get(0);
        if (!offhand.isEmpty() && offhand.getItem() instanceof CommunicatorItem) {
            return offhand;
        }
        return ItemStack.EMPTY;
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        dispatcher.register(Commands.literal("getcommunicator")
                .requires(source -> source.hasPermission(2))
                .executes(context -> {
                    CommandSourceStack source = context.getSource();
                    ServerPlayer player = source.getPlayerOrException();
                    player.getInventory().add(createCommunicatorStack());
                    source.sendSuccess(() -> Component.literal("§a你获得了一个通讯器！默认频率为公共频道 "
                            + CommunicatorFrequencies.format(CommunicatorFrequencies.DEFAULT_FREQ) + "，手持右键或聊天栏右侧面板可设置。"), false);
                    return 1;
                })
        );

        registerPrivateMessageCommands(dispatcher);
    }

    /**
     * 接管原版 /msg、/tell、/w：私信按通讯器频段隔离。
     * 发送者必须持有通讯器；接收者必须持有通讯器且与发送者至少共享一个频率。
     */
    private void registerPrivateMessageCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        // 移除原版节点后重新注册（命令结构保持一致，仅替换执行逻辑）
        dispatcher.getRoot().getChildren().removeIf(node ->
                node.getName().equals("msg") || node.getName().equals("tell") || node.getName().equals("w"));

        LiteralCommandNode<CommandSourceStack> msg = dispatcher.register(Commands.literal("msg")
                .then(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.argument("message", MessageArgument.message())
                                .executes(this::executePrivateMessage))));
        dispatcher.register(Commands.literal("tell").redirect(msg));
        dispatcher.register(Commands.literal("w").redirect(msg));
    }

    /** 私信执行逻辑：按频段隔离投递 */
    private int executePrivateMessage(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        Component message = MessageArgument.getMessage(context, "message");

        // 非玩家来源（命令方块/控制台）不做频段限制，保持原版行为
        if (!(source.getEntity() instanceof ServerPlayer sender)) {
            return deliverPrivateMessage(source, source.getDisplayName(), message, targets);
        }

        ItemStack senderComm = getCommunicatorStack(sender);
        if (senderComm.isEmpty()) {
            source.sendFailure(Component.translatable("cm_msg.private.need_communicator"));
            return 0;
        }

        List<Float> senderFreqs = CommunicatorFrequencies.getActive(senderComm);
        List<ServerPlayer> allowed = new ArrayList<>();
        for (ServerPlayer target : targets) {
            if (sharesFrequency(senderFreqs, target)) {
                allowed.add(target);
            }
        }
        if (allowed.isEmpty()) {
            source.sendFailure(Component.translatable("cm_msg.private.no_frequency"));
            return 0;
        }
        return deliverPrivateMessage(source, sender.getDisplayName(), message, allowed);
    }

    /** 按原版格式投递私信：接收方看到 incoming，发送方看到 outgoing */
    private int deliverPrivateMessage(CommandSourceStack source, Component senderName,
                                      Component message, Collection<ServerPlayer> targets) {
        for (ServerPlayer target : targets) {
            Component incoming = Component.translatable("commands.message.display.incoming",
                    senderName, message).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
            Component outgoing = Component.translatable("commands.message.display.outgoing",
                    target.getDisplayName(), message).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
            target.sendSystemMessage(incoming);
            source.sendSuccess(() -> outgoing, false);
        }
        return targets.size();
    }

    /** 目标是否与给定频率列表至少共享一个频率（目标必须持有通讯器） */
    private boolean sharesFrequency(List<Float> freqs, ServerPlayer target) {
        ItemStack targetComm = getCommunicatorStack(target);
        if (targetComm.isEmpty()) {
            return false;
        }
        for (float targetFreq : CommunicatorFrequencies.getActive(targetComm)) {
            for (float freq : freqs) {
                if (Math.abs(targetFreq - freq) < 1.0E-4F) {
                    return true;
                }
            }
        }
        return false;
    }

    public static ItemStack createCommunicatorStack() {
        ItemStack stack = new ItemStack(COMMUNICATOR.get());
        // Apply custom model data from config (overrides the default)
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(Config.CUSTOM_MODEL_DATA.get()));
        return stack;
    }
}
