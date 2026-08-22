package me.RedEagle3.playerInitialization;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.HashMap;
import java.util.Map;

public class  PlayerRegistrationHandler implements Listener {

    private final Set<UUID> waitingForInput = new HashSet<>();
    private final Map<UUID, Integer> pollingTasks = new HashMap<>();
    private final Set<UUID> allowedToLink = new HashSet<>();

    private final PlayerInitialization plugin;
    private final DatabaseManager databaseManager;

    public PlayerRegistrationHandler(PlayerInitialization plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    public void allowLinking(Player player) {
        allowedToLink.add(player.getUniqueId());
    }

    public void askForInput(Player player) {
        if (!allowedToLink.contains(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "You must agree to the rules before linking your account.");
            return;
        }

        allowedToLink.remove(player.getUniqueId()); // Prevent spamming
        waitingForInput.add(player.getUniqueId());
        player.sendMessage("");
        player.sendMessage(ChatColor.YELLOW + "Please enter your ERAU email address...");
    }

    public void askForEmail(Player player) {
        UUID uuid = player.getUniqueId();
        waitingForInput.add(uuid);
        player.sendMessage("");
        player.sendMessage(ChatColor.YELLOW + "Please enter your ERAU email address.");
    }

    @EventHandler
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // If they’re waiting for input, treat chat as email entry
        if (waitingForInput.contains(uuid)) {
            event.setCancelled(true);
            String input = event.getMessage().toLowerCase();

            if (isValidEmail(input)) {
                // Check if the email is already approved
                if (databaseManager.isEmailAlreadyApproved(input)) {
                    player.sendMessage("");
                    player.sendMessage(ChatColor.RED + "That email is already linked with a Minecraft account.");

                    String link = plugin.getConfig().getString("discord-link", "https://discord.com/invite/XvKYDe3pGX");
                    boolean isPlayerOnBedrock = player.getName().startsWith(".");

                    if (!isPlayerOnBedrock) {
                        TextComponent linkText = new TextComponent("Discord.");
                        linkText.setColor(net.md_5.bungee.api.ChatColor.DARK_AQUA);
                        linkText.setUnderlined(true);
                        linkText.setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, link));
                        linkText.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                new ComponentBuilder("Click to join our Discord.")
                                        .color(net.md_5.bungee.api.ChatColor.DARK_AQUA)
                                        .create()));

                        player.spigot().sendMessage(new ComponentBuilder("If you believe this is a mistake, please reach out to our staff on ")
                                .color(net.md_5.bungee.api.ChatColor.YELLOW)
                                .append(linkText)
                                .create());
                    } else {
                        player.sendMessage(ChatColor.WHITE + "If you believe this is a mistake, please reach out to our staff by typing "
                                + ChatColor.GOLD + "/discord" + ChatColor.WHITE + " in chat.");
                    }

                    player.sendMessage(ChatColor.YELLOW + "Please try again with a different ERAU email address:");
                    return;
                }

                waitingForInput.remove(uuid);
                player.sendMessage("");

                if (input.endsWith("@erau.edu") && !input.endsWith("@my.erau.edu")) {
                    player.sendMessage(ChatColor.YELLOW + "Please verify your email domain. Students typically use '@my.erau.edu', while '@erau.edu' is for ERAU staff. If you entered the wrong email, reconnect to restart the registration.");
                }

                player.sendMessage(ChatColor.GREEN + "A registration request has been sent to your email. Please check your inbox to approve or deny the request.");
                player.sendMessage(ChatColor.GREEN + "Please note the approval request may take up to a few minutes to process.");

                databaseManager.upsertRegistration(player.getName(), input, player.getUniqueId().toString());
                startApprovalPolling(player);
            } else {
                player.sendMessage("");
                player.sendMessage(ChatColor.RED + "Invalid email, make sure you are using an ERAU email address.");
                player.sendMessage(ChatColor.YELLOW + "Please try again:");
            }
            return; // stop here so they don't fall through
        }

        // If they’re not registered, block chat completely
        if (!plugin.isRegistered(player)) {
            player.sendMessage(ChatColor.RED + "You must register before chatting.");
            event.setCancelled(true);
            return;
        }

        // Filter recipients so only registered players see chat
        event.getRecipients().removeIf(p -> !plugin.isRegistered((Player) p));
    }

    @EventHandler
    public void onPlayerChatBroadcast(AsyncPlayerChatEvent event) {
        event.getRecipients().removeIf(p -> !plugin.isRegistered((Player) p));
    }

    private void startApprovalPolling(Player player) {
        UUID uuid = player.getUniqueId();

        // Cancel any existing polling task for this UUID
        cancelPolling(uuid);

        int taskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(plugin, () -> {
            plugin.getLogger().info("Polling for player " + player.getName() + " (" + uuid + ")");

            String status = databaseManager.getRegistrationStatus(uuid.toString());

            if (status == null) {
                cancelPolling(uuid);
                plugin.getLogger().warning("Stopped polling for " + player.getName() + " — no registration row found.");
                return;
            }

            if ("APPROVED".equalsIgnoreCase(status)) {
                cancelPolling(uuid);
                Bukkit.getScheduler().runTask(plugin, () -> handleApproval(player));
            } else if ("DENIED".equalsIgnoreCase(status)) {
                cancelPolling(uuid);
                Bukkit.getScheduler().runTask(plugin, () -> handleDenial(player));
            } else if ("TIMEOUT".equalsIgnoreCase(status)) {
                cancelPolling(uuid);
                Bukkit.getScheduler().runTask(plugin, () -> handleTimeout(player));
            }  else if ("INVALID".equalsIgnoreCase(status)) {
                cancelPolling(uuid);
                Bukkit.getScheduler().runTask(plugin, () -> handleInvalid(player));
            }

        }, 0L, 100L); // check every 5 seconds (100 ticks)

        pollingTasks.put(uuid, taskId);
    }

    private void cancelPolling(UUID uuid) {
        Integer taskId = pollingTasks.remove(uuid);
        if (taskId != null) {
            Bukkit.getScheduler().cancelTask(taskId);
            plugin.getLogger().info("Stopped polling for player " + uuid);
        }
    }

    private final Set<UUID> alreadyApproved = new HashSet<>();

    private void handleApproval(Player player) {
        UUID uuid = player.getUniqueId();

        if (alreadyApproved.contains(uuid)) {
            plugin.getLogger().warning("Approval already processed for " + player.getName());
            return;
        }

        alreadyApproved.add(uuid);

        // double-check DB status (defensive)
        String status = databaseManager.getRegistrationStatus(uuid.toString());
        if (!"APPROVED".equalsIgnoreCase(status)) {
            plugin.getLogger().warning("Tried to approve " + player.getName() + " but DB status = " + status);
            return;
        }

        plugin.playerSuccessfullyRegistered(player);

        // Optional: clear after success
        Bukkit.getScheduler().runTaskLater(plugin, () -> alreadyApproved.remove(uuid), 20L * 60); // 1 minute later
    }

    private void handleDenial(Player player) {
        UUID uuid = player.getUniqueId();

        // double-check DB status (defensive)
        String status = databaseManager.getRegistrationStatus(uuid.toString());
        if (!"DENIED".equalsIgnoreCase(status)) {
            plugin.getLogger().warning("Tried to deny " + player.getName() + " but DB status = " + status);
            return;
        }

        player.sendMessage(ChatColor.RED + "Your registration request was denied.");
        player.sendMessage(ChatColor.YELLOW + "If you believe this was a mistake, you may try again.");

        askForEmail(player);
    }

    private void handleTimeout(Player player) {
        UUID uuid = player.getUniqueId();

        // double-check DB status (defensive)
        String status = databaseManager.getRegistrationStatus(uuid.toString());
        if (!"TIMEOUT".equalsIgnoreCase(status)) {
            plugin.getLogger().warning("Tried to timeout " + player.getName() + " but DB status = " + status);
            return;
        }

        player.sendMessage(ChatColor.RED + "Your registration request timed out due to inactivity.");
        player.sendMessage(ChatColor.YELLOW + "If you believe this was a mistake, you may try again.");

        askForEmail(player);
    }

    private void handleInvalid(Player player) {
        UUID uuid = player.getUniqueId();

        // Double-check DB status (defensive)
        String status = databaseManager.getRegistrationStatus(uuid.toString());
        if (!"INVALID".equalsIgnoreCase(status)) {
            plugin.getLogger().warning("Tried to process INVALID for " + player.getName() + " but DB status = " + status);
            return;
        }

        player.sendMessage("");
        player.sendMessage(ChatColor.RED + "The email address you entered is not associated with a valid Microsoft account.");
        player.sendMessage(ChatColor.YELLOW + "Please make sure you entered the correct ERAU email address and try again.");
        player.sendMessage(ChatColor.YELLOW + "If you continue to experience issues, please contact our staff on Discord.");
        player.sendMessage("");

        askForEmail(player);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        cancelPolling(uuid); // Cancel any polling task
        waitingForInput.remove(uuid); // Clean up tracking maps

        // mark as denied if they never finished
        String status = databaseManager.getRegistrationStatus(uuid.toString());
        if ("PENDING".equalsIgnoreCase(status) || status == null || status.isEmpty()) {
            databaseManager.updateStatus(uuid.toString(), "DENIED");
            plugin.getLogger().info("Player " + event.getPlayer().getName() + " disconnected before approval, set to DENIED.");
        }
    }

    private boolean isValidEmail(String email) {
        return Pattern.compile("^[A-Za-z0-9+_.-]+@((my\\.)?erau\\.edu)$", Pattern.CASE_INSENSITIVE)
                .matcher(email)
                .matches();
    }

    public int cancelAllPolling() {
        int count = pollingTasks.size();

        // Cancel all scheduled tasks
        for (int taskId : pollingTasks.values()) {
            Bukkit.getScheduler().cancelTask(taskId);
        }

        pollingTasks.clear();
        alreadyApproved.clear();

        plugin.getLogger().warning("Cancelled all polling tasks (" + count + " total).");
        return count;
    }
}
