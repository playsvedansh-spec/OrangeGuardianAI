
package com.orangemc.orangeguardian;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class OrangeGuardian extends JavaPlugin implements Listener {

    private final Map<UUID, Integer> oreCounts = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newHttpClient();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("OrangeGuardian AI enabled!");
    }

    @Override
    public void onDisable() {
        getLogger().info("OrangeGuardian AI disabled!");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        sendDiscord("🟢 Player joined: " + player.getName());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        sendDiscord("🔴 Player left: " + player.getName());
        oreCounts.remove(player.getUniqueId());
    }

    @EventHandler
    public void onMine(BlockBreakEvent event) {
        Material type = event.getBlock().getType();

        if (type != Material.DIAMOND_ORE
                && type != Material.DEEPSLATE_DIAMOND_ORE
                && type != Material.ANCIENT_DEBRIS) {
            return;
        }

        Player player = event.getPlayer();
        int count = oreCounts.merge(player.getUniqueId(), 1, Integer::sum);
        int limit = getConfig().getInt("alerts.rare-ore-limit", 8);

        if (count == limit) {
            String message = "⚠️ Unusual rare-ore mining count: "
                    + player.getName() + " (" + count + ")";
            getLogger().warning(message);
            sendDiscord(message);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {

        if (!sender.hasPermission("orangeguardian.admin")) {
            sender.sendMessage(ChatColor.RED + "No permission.");
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sender.sendMessage(ChatColor.GOLD + "OrangeGuardian AI Commands:");
            sender.sendMessage("/og help");
            sender.sendMessage("/og status");
            sender.sendMessage("/og inspect <player>");
            sender.sendMessage("/og reload");
            sender.sendMessage("/og discord test");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "status":
                sender.sendMessage(ChatColor.GREEN
                        + "OrangeGuardian is running!");
                sender.sendMessage("Online players: "
                        + Bukkit.getOnlinePlayers().size());
                break;

            case "inspect":
                if (args.length < 2) {
                    sender.sendMessage("/og inspect <player>");
                    return true;
                }

                Player target = Bukkit.getPlayerExact(args[1]);

                if (target == null) {
                    sender.sendMessage(ChatColor.RED + "Player not online.");
                    return true;
                }

                sender.sendMessage(ChatColor.GOLD + "Player: "
                        + target.getName());
                sender.sendMessage("UUID: " + target.getUniqueId());
                sender.sendMessage("Rare ores mined this session: "
                        + oreCounts.getOrDefault(target.getUniqueId(), 0));
                break;

            case "reload":
                reloadConfig();
                sender.sendMessage(ChatColor.GREEN + "Config reloaded!");
                break;

            case "discord":
                if (args.length > 1 && args[1].equalsIgnoreCase("test")) {
                    sendDiscord("OrangeGuardian test alert!");
                    sender.sendMessage("Discord test alert requested.");
                } else {
                    sender.sendMessage("/og discord test");
                }
                break;

            default:
                sender.sendMessage(ChatColor.RED
                        + "Unknown command. Use /og help");
        }

        return true;
    }

    private void sendDiscord(String message) {
        if (!getConfig().getBoolean("discord.enabled", false)
                || !getConfig().getBoolean("discord.alerts", true)) {
            return;
        }

        String webhook = getConfig().getString("discord.webhook-url", "");

        if (webhook == null || webhook.isBlank()
                || !webhook.startsWith("https://discord.com/api/webhooks/")) {
            return;
        }

        String safeMessage = message.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", " ");

        String json = "{\"content\":\"" + safeMessage + "\"}";

        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(webhook))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build();

                http.send(request, HttpResponse.BodyHandlers.discarding());
            } catch (Exception exception) {
                getLogger().warning("Discord alert could not be sent.");
            }
        });
    }
}
