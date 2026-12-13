package com.example.msg;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;

public class Msg extends JavaPlugin implements Listener {

    private static final NamespacedKey COMMUNICATOR_KEY = new NamespacedKey("msg", "communicator");
    private int customModelData;
    private String noCommMessage;
    private ItemStack communicatorItem;
    private ShapelessRecipe communicatorRecipe;
    private Map<String, String> teamColors;
    private boolean teamColorsEnabled;

    @Override
    public void onEnable() {
        // 保存默认配置
        saveDefaultConfig();

        // 加载配置
        customModelData = getConfig().getInt("custom-model-data", 10001);
        noCommMessage = getConfig().getString("no-communicator-message",
                "§c你需要背包中有通讯器才能发送消息！");

        // 加载队伍颜色配置
        loadTeamColors();

        // 创建通讯器物品
        communicatorItem = createCommunicator();

        // 注册合成表
        registerRecipes();

        // 注册事件监听器
        getServer().getPluginManager().registerEvents(this, this);

        getLogger().info("[Msg] 通讯插件已启用！支持队伍颜色功能！");
    }

    private void loadTeamColors() {
        teamColors = new HashMap<>();
        if (getConfig().isConfigurationSection("team-colors")) {
            for (String team : getConfig().getConfigurationSection("team-colors").getKeys(false)) {
                String colorCode = getConfig().getString("team-colors." + team, "§f");
                teamColors.put(team.toLowerCase(), colorCode);
            }
        }

        // 确保默认颜色存在
        teamColors.put("默认", teamColors.getOrDefault("默认", "§f"));
        teamColorsEnabled = !teamColors.isEmpty();
    }

    private void registerRecipes() {
        // 创建无序合成配方
        communicatorRecipe = new ShapelessRecipe(
                new NamespacedKey(this, "communicator_recipe"),
                communicatorItem
        );

        // 添加配方材料
        communicatorRecipe.addIngredient(Material.REDSTONE_TORCH);
        communicatorRecipe.addIngredient(Material.COAL);
        communicatorRecipe.addIngredient(Material.STICK);
        communicatorRecipe.addIngredient(Material.COMPARATOR);
        communicatorRecipe.addIngredient(Material.HEAVY_WEIGHTED_PRESSURE_PLATE);
        communicatorRecipe.addIngredient(Material.GOLD_NUGGET);
        communicatorRecipe.addIngredient(Material.BLACK_DYE);

        // 注册配方
        getServer().addRecipe(communicatorRecipe);
    }

    private ItemStack createCommunicator() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            // 设置中文显示名称
            meta.setDisplayName("§6便携式通讯器");

            // 设置中文Lore说明
            List<String> lore = new ArrayList<>();
            lore.add("§7将此物品放入背包即可通讯");
            lore.add("§8特殊加密通讯设备");
            lore.add("§9频率: 128.7MHz");
            meta.setLore(lore);

            // 设置自定义模型数据
            meta.setCustomModelData(customModelData);

            // 添加轻微损坏效果（视觉上）
            meta.addEnchant(Enchantment.DURABILITY, 1, true);

            // 添加持久化NBT标记
            meta.getPersistentDataContainer().set(
                    COMMUNICATOR_KEY,
                    PersistentDataType.BYTE,
                    (byte) 1
            );

            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player sender = event.getPlayer();

        // 检查发送者背包中是否有通讯器
        if (!hasCommunicatorInInventory(sender)) {
            event.setCancelled(true);
            sender.sendMessage(noCommMessage); // 中文提示消息
            return;
        }

        // 应用队伍颜色
        if (teamColorsEnabled) {
            String teamColor = getPlayerTeamColor(sender);
            event.setFormat(teamColor + "%1$s§f: %2$s");
        }

        // 过滤没有通讯器的接收者
        Iterator<Player> recipients = event.getRecipients().iterator();
        while (recipients.hasNext()) {
            Player recipient = recipients.next();
            if (!hasCommunicatorInInventory(recipient)) {
                recipients.remove();
            }
        }
    }

    private String getPlayerTeamColor(Player player) {
        Scoreboard scoreboard = player.getScoreboard();
        Team team = scoreboard.getEntryTeam(player.getName());

        if (team != null) {
            String teamName = team.getName().toLowerCase();
            if (teamColors.containsKey(teamName)) {
                return teamColors.get(teamName);
            }

            // 检查颜色前缀
            ChatColor color = team.getColor();
            if (color != ChatColor.RESET) {
                return color.toString();
            }
        }

        return teamColors.get("默认");
    }

    private boolean hasCommunicatorInInventory(Player player) {
        // 检查背包
        for (ItemStack item : player.getInventory().getContents()) {
            if (isCommunicator(item)) {
                return true;
            }
        }
        return false;
    }

    private boolean isCommunicator(ItemStack item) {
        if (item == null || item.getType() != Material.PAPER) {
            return false;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }

        // 检查自定义模型数据和NBT标记
        return meta.hasCustomModelData() &&
                meta.getCustomModelData() == customModelData &&
                meta.getPersistentDataContainer().has(COMMUNICATOR_KEY, PersistentDataType.BYTE);
    }

    // 防止玩家使用普通潜影壳伪造通讯器
    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        Recipe recipe = event.getRecipe();
        if (recipe != null && recipe.getResult().isSimilar(communicatorItem)) {
            for (ItemStack ingredient : event.getInventory().getMatrix()) {
                if (ingredient != null && isCommunicator(ingredient)) {
                    event.getInventory().setResult(null);
                    break;
                }
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (cmd.getName().equalsIgnoreCase("getcommunicator")) {
            if (sender instanceof Player) {
                Player player = (Player) sender;
                player.getInventory().addItem(communicatorItem.clone());
                player.sendMessage("§a你获得了一个通讯器！"); // 中文反馈
                return true;
            }
        }
        return false;
    }

    @Override
    public void onDisable() {
        // 清理合成表
        removeRecipes();
        getLogger().info("[Msg] 通讯插件已禁用！");
    }

    private void removeRecipes() {
        Iterator<Recipe> it = Bukkit.recipeIterator();
        while (it.hasNext()) {
            Recipe recipe = it.next();
            if (recipe instanceof ShapelessRecipe) {
                NamespacedKey key = ((ShapelessRecipe) recipe).getKey();
                if (key != null && key.getNamespace().equals("msg")) {
                    it.remove();
                }
            }
        }
    }
}