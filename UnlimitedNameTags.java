package com.kingdomog.unlimitednametags;

import me.clip.placeholderapi.PlaceholderAPI;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class UnlimitedNameTags extends JavaPlugin implements Listener {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private YamlConfiguration groups;
    private YamlConfiguration messages;
    private YamlConfiguration playerTags;
    private File playerTagsFile;
    private LuckPerms luckPerms;

    @Override public void onEnable() {
        saveDefaultConfig();
        saveResourceIfMissing("groups.yml");
        saveResourceIfMissing("messages.yml");
        saveResourceIfMissing("player-tags.yml");
        loadFiles();
        hookLuckPerms();
        getServer().getPluginManager().registerEvents(this, this);
        long interval = Math.max(20L, getConfig().getLong("settings.refresh-interval-ticks", 40L));
        Bukkit.getScheduler().runTaskTimer(this, this::refreshAll, 20L, interval);
        for (Player player : Bukkit.getOnlinePlayers()) Bukkit.getScheduler().runTask(this, () -> updatePlayer(player));
        getLogger().info("UnlimitedNameTags v2.0.4 enabled.");
    }

    @Override public void onDisable() {
        if (Bukkit.getScoreboardManager() == null) return;
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team team : new ArrayList<>(board.getTeams())) {
            if (team.getName().startsWith("unt")) team.unregister();
        }
    }

    private void saveResourceIfMissing(String name) {
        if (!new File(getDataFolder(), name).exists()) saveResource(name, false);
    }

    private void loadFiles() {
        groups = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "groups.yml"));
        messages = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "messages.yml"));
        playerTagsFile = new File(getDataFolder(), "player-tags.yml");
        playerTags = YamlConfiguration.loadConfiguration(playerTagsFile);
    }

    private void hookLuckPerms() {
        RegisteredServiceProvider<LuckPerms> provider = getServer().getServicesManager().getRegistration(LuckPerms.class);
        luckPerms = provider == null ? null : provider.getProvider();
        if (luckPerms == null && Bukkit.getPluginManager().isPluginEnabled("LuckPerms"))
            getLogger().warning("LuckPerms is enabled but its API service was not found; automatic rank mapping is disabled.");
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(this, () -> updatePlayer(event.getPlayer()));
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        // The main scoreboard entry is removed on the next refresh if the player is offline.
        Bukkit.getScheduler().runTask(this, this::refreshAll);
    }

    @EventHandler public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof TagGuiHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String id = holder.tagsBySlot.get(event.getRawSlot());
        if (id == null || event.getRawSlot() >= event.getInventory().getSize()) return;
        String permission = groups.getString("tags." + id + ".permission", "unlimitednametags.tag." + id);
        if (!player.hasPermission(permission) && !player.hasPermission("unlimitednametags.admin")) {
            send(player, "settings.no-permission-message", "<red>You cannot use this nametag.");
            player.closeInventory();
            return;
        }
        playerTags.set("players." + player.getUniqueId(), id);
        savePlayerTags();
        updatePlayer(player);
        send(player, "settings.selected-message", "<green>Nametag updated.");
        player.closeInventory();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("gui")) {
            if (!(sender instanceof Player player)) { sender.sendMessage("Only players can open the GUI."); return true; }
            if (!player.hasPermission("unlimitednametags.use") && !player.hasPermission("unlimitednametags.admin")) { send(player, "admin-only", "<red>No permission."); return true; }
            openGui(player); return true;
        }
        if (args[0].equalsIgnoreCase("reload")) {
            if (!isAdmin(sender)) return true;
            reloadConfig(); loadFiles(); hookLuckPerms(); refreshAll();
            send(sender, "reloaded", "<green>Reloaded."); return true;
        }
        if (args[0].equalsIgnoreCase("list")) {
            ConfigurationSection section = groups.getConfigurationSection("tags");
            if (section == null) { sender.sendMessage("No tags configured."); return true; }
            sender.sendMessage(color("<gold>Available tag IDs: <white>" + String.join(", ", section.getKeys(false)))); return true;
        }
        if (args[0].equalsIgnoreCase("set") && args.length >= 3) {
            if (!isAdmin(sender)) return true;
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) { send(sender, "player-not-found", "<red>Player not found."); return true; }
            String id = args[2].toLowerCase(Locale.ROOT);
            if (!groups.contains("tags." + id)) { send(sender, "unknown-tag", "<red>Unknown tag."); return true; }
            playerTags.set("players." + target.getUniqueId(), id); savePlayerTags(); updatePlayer(target);
            send(sender, "set", "<green>Tag set.", "<player>", target.getName(), "<tag>", id); return true;
        }
        if (args[0].equalsIgnoreCase("clear") && args.length >= 2) {
            if (!isAdmin(sender)) return true;
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) { send(sender, "player-not-found", "<red>Player not found."); return true; }
            playerTags.set("players." + target.getUniqueId(), null); savePlayerTags(); updatePlayer(target);
            send(sender, "cleared", "<green>Manual tag cleared.", "<player>", target.getName()); return true;
        }
        send(sender, "usage", "<yellow>Usage: /untags gui | set <player> <tagId> | clear <player> | list | reload");
        return true;
    }

    private boolean isAdmin(CommandSender sender) {
        if (sender.hasPermission("unlimitednametags.admin")) return true;
        send(sender, "admin-only", "<red>You do not have permission."); return false;
    }

    private void openGui(Player player) {
        int size = getConfig().getInt("settings.gui-size", 27);
        if (size < 9 || size > 54 || size % 9 != 0) size = 27;
        TagGuiHolder holder = new TagGuiHolder();
        Component title = MINI.deserialize(getConfig().getString("settings.gui-title", "<gold>Nametag Selector</gold>"));
        Inventory inventory = Bukkit.createInventory(holder, size, title);
        holder.setInventory(inventory);
        ConfigurationSection section = groups.getConfigurationSection("tags");
        if (section != null) {
            int slot = 0;
            for (String id : section.getKeys(false)) {
                if (slot >= size) break;
                String permission = section.getString(id + ".permission", "unlimitednametags.tag." + id);
                if (!player.hasPermission(permission) && !player.hasPermission("unlimitednametags.admin")) continue;
                ItemStack item = new ItemStack(Material.NAME_TAG);
                ItemMeta meta = item.getItemMeta();
                meta.displayName(parse(section.getString(id + ".display", id), player));
                meta.lore(List.of(MINI.deserialize("<gray>Click to select this nametag")));
                item.setItemMeta(meta);
                inventory.setItem(slot, item);
                holder.tagsBySlot.put(slot, id);
                slot++;
            }
        }
        player.openInventory(inventory);
    }

    private void refreshAll() { for (Player player : Bukkit.getOnlinePlayers()) updatePlayer(player); }

    private void updatePlayer(Player player) {
        if (!player.isOnline() || Bukkit.getScoreboardManager() == null) return;
        String id = playerTags.getString("players." + player.getUniqueId());
        if (id == null || !groups.contains("tags." + id)) id = automaticTag(player);
        String rawPrefix = id == null ? "" : groups.getString("tags." + id + ".prefix", "");
        String prefix = rawPrefix.isBlank() ? "" : LEGACY.serialize(parse(rawPrefix, player));
        int max = Math.max(1, getConfig().getInt("settings.prefix-max-length", 64));
        if (prefix.length() > max) prefix = prefix.substring(0, max);

        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName = "unt" + player.getUniqueId().toString().replace("-", "").substring(0, 13);
        Team team = board.getTeam(teamName);
        if (team == null) team = board.registerNewTeam(teamName);
        for (String entry : new ArrayList<>(team.getEntries())) if (!entry.equals(player.getName())) team.removeEntry(entry);
        if (!team.hasEntry(player.getName())) team.addEntry(player.getName());
        team.setPrefix(prefix);
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
    }

    private String automaticTag(Player player) {
        if (!getConfig().getBoolean("settings.auto-detect-luckperms-group", true) || luckPerms == null) return null;
        User user = luckPerms.getUserManager().getUser(player.getUniqueId());
        if (user == null) return null;
        String group = user.getPrimaryGroup().toLowerCase(Locale.ROOT);
        String id = groups.getString("rank-mapping." + group);
        return id != null && groups.contains("tags." + id) ? id : null;
    }

    private Component parse(String input, Player player) {
        String text = input.replace("{player}", player.getName());
        if (getConfig().getBoolean("settings.use-placeholderapi", true) && Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI"))
            text = PlaceholderAPI.setPlaceholders(player, text);
        return MINI.deserialize(text);
    }

    private String color(String text) { return LEGACY.serialize(MINI.deserialize(text)); }

    private void send(CommandSender sender, String key, String fallback, String... replacements) {
        String value = messages.getString(key, fallback);
        for (int i = 0; i + 1 < replacements.length; i += 2) value = value.replace(replacements[i], replacements[i + 1]);
        String prefix = messages.getString("prefix", "");
        sender.sendMessage(color(prefix + value));
    }

    private void savePlayerTags() {
        try { playerTags.save(playerTagsFile); }
        catch (IOException exception) { getLogger().severe("Could not save player-tags.yml: " + exception.getMessage()); }
    }
}
