package me.RedEagle3.playerInitialization;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.*;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import net.luckperms.api.track.*;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import java.nio.file.Path;
import java.util.UUID;

public final class PlayerInitialization extends JavaPlugin implements Listener {

    private LuckPerms luckPerms;
    private DatabaseManager databaseManager;
    private PlayerRegistrationHandler registrationHandler;

    @Override
    public @NotNull Path getDataPath() {
        return super.getDataPath();
    }

    @Override
    public void onEnable() {
        saveDefaultConfig(); // Saves the default config if not already present

        this.getCommand("agree").setExecutor(this);
        this.getCommand("disagree").setExecutor(this);
        this.getCommand("register").setExecutor(this);

        Bukkit.getPluginManager().registerEvents(this, this); // Registers this class as an event listener (only needed if it has @EventHandlers)

        luckPerms = getServer().getServicesManager().load(LuckPerms.class);

        databaseManager = new DatabaseManager(this); // Initializes the DB manager
        databaseManager.init();

        registrationHandler = new PlayerRegistrationHandler(this, databaseManager);
        getServer().getPluginManager().registerEvents(registrationHandler, this); // Registers the chat listener for registration
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        User user = luckPerms.getUserManager().getUser(uuid);

        // Only act if player is in the default group
        if (user != null && user.getPrimaryGroup().equalsIgnoreCase("default")) {
            String status = databaseManager.getRegistrationStatus(uuid.toString());

            if ("APPROVED".equalsIgnoreCase(status)) {
                // Delay 2 seconds (40 ticks) before applying promotion + teleport
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    if (player.isOnline()) {
                        this.getLogger().info("Player " + player.getName() + " already approved in SQL, applying promotion.");
                        playerSuccessfullyRegistered(player);
                    }
                }, 40L); // 40 ticks = 2 seconds
            } else {
                // Still pending/denied/new → continue registration flow
                newPlayerJoin(player);
            }
        }
    }


    public void newPlayerJoin(Player player) {

        boolean isPlayerOnBedrock = player.getName().startsWith(".");

        // Delay 1 second (20 ticks) to let other join messages finish
        Bukkit.getScheduler().runTaskLater(this, () -> {
            // Clear the chat (sending 100 empty lines to only this player)
            for (int i = 0; i < 100; i++) {player.sendMessage("");}

            // Teleport and welcome messages
            player.teleport(getConfiguredSpawnLocation());
            player.sendMessage(ChatColor.WHITE + "Welcome to the ERRSA Minecraft server!");
            player.sendMessage(ChatColor.WHITE + "To get started, you must complete a quick registration process.");
            player.sendMessage(ChatColor.WHITE + "Need help? Type "+ ChatColor.GOLD + "/discord" + ChatColor.WHITE + " in the chat to reach our staff.");
            player.sendMessage("");
            player.sendMessage(ChatColor.WHITE + "To continue, you must agree to and follow the server rules.");
            player.sendMessage(ChatColor.WHITE + "Please review them by typing " + ChatColor.GOLD + "/rules" + ChatColor.WHITE + " in the chat.");
            if (!isPlayerOnBedrock) {
                player.sendMessage(ChatColor.WHITE + "Do you agree to the server rules? Please open the chat and click the button below.");
                player.sendMessage("");

                // Buttons
                TextComponent agree = new TextComponent("[Agree]");
                agree.setColor(ChatColor.GREEN);
                agree.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/agree"));
                agree.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder("Click to agree to the server rules.").create()));

                TextComponent disagree = new TextComponent("[Disagree]");
                disagree.setColor(ChatColor.RED);
                disagree.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/disagree"));
                disagree.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder("Click to disagree to the server rules.").create()));

                player.spigot().sendMessage(new ComponentBuilder("")
                        .append(agree)
                        .append(ChatColor.WHITE + " or ")
                        .append(disagree)
                        .create());
            } else {
                player.sendMessage(ChatColor.WHITE + "Do you agree to the server rules? Please type " + ChatColor.GREEN +
                        "/agree" + ChatColor.WHITE + " or " + ChatColor.RED + "/disagree" + ChatColor.WHITE + " in chat.");
            }
        }, 20L); // 20 ticks = 1 second
    }

    public Location getConfiguredSpawnLocation() {

        String worldName = getConfig().getString("spawn-location.world", "world");
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            getLogger().severe("Configured world not found!");
        }

        double x = getConfig().getDouble("spawn-location.x");
        double y = getConfig().getDouble("spawn-location.y");
        double z = getConfig().getDouble("spawn-location.z");
        float yaw = (float) getConfig().getDouble("spawn-location.yaw");
        float pitch = (float) getConfig().getDouble("spawn-location.pitch");

        return new Location(world, x, y, z, yaw, pitch);
    }

    public void playerSuccessfullyRegistered(Player player) {
        // Promote to user and unlock their access
        User user = luckPerms.getUserManager().getUser(player.getUniqueId());

        Track track = luckPerms.getTrackManager().getTrack("main"); if (user != null && track != null) {
            track.promote(user, luckPerms.getContextManager().getStaticContext());
            luckPerms.getUserManager().saveUser(user);
        }

        player.setGameMode(GameMode.SURVIVAL);
        Location spawn = new Location(Bukkit.getWorld("world"), 0.5, 0, 0.5);
        spawn.setDirection(new Vector(0,0,-1));
        player.teleport(spawn);
        player.sendMessage("");
        player.sendMessage(ChatColor.AQUA + "You have successfully registered your account!");
        player.sendMessage("");
        player.sendMessage(ChatColor.GREEN + "To help you get started, visit " + ChatColor.GOLD + "/tutorial " + ChatColor.GREEN + "for guides on plot claiming, creating shops, and other quality of life changes.");
        player.sendMessage("");
        Bukkit.broadcastMessage(ChatColor.GOLD + "Welcome to the ERRSA Minecraft server " + ChatColor.AQUA + player.getName() + ChatColor.GOLD + "!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Only players can run this command.");
            return true;
        }

        Player player = (Player) sender;

        switch (cmd.getName().toLowerCase()) {
            case "agree":
                registerPlayer(player);
                registrationHandler.allowLinking(player);
                return true;

            case "disagree":
                player.kickPlayer("You must agree to the rules to play on the server.");
                return true;

            case "register":
                if (registrationHandler != null) {
                    registrationHandler.askForInput(player);
                } else {
                    player.sendMessage(ChatColor.RED + "Registration handler not initialized.");
                }
                return true;

            case "cancelpolling":
                int cancelled = registrationHandler.cancelAllPolling();
                player.sendMessage(ChatColor.DARK_RED + "Cancelled " + ChatColor.GOLD + cancelled + ChatColor.DARK_RED+ " active polling tasks.");
                return true;

            default:
                return false;
        }
    }


    public void registerPlayer(Player player) {

        boolean isPlayerOnBedrock = player.getName().startsWith(".");

        // Register Account button
        TextComponent registerAccount = new TextComponent("[Register Account]");
        registerAccount.setColor(ChatColor.GOLD);
        registerAccount.setBold(true);
        registerAccount.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/register"));
        registerAccount.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder("Click here to register your student account.").create()));

        // Send the messages
        player.sendMessage("");
        player.sendMessage(ChatColor.WHITE + "Thank you for agreeing to the server rules. To play on the ERRSA MC server, you must also be an Embry-Riddle student.");
        if (!isPlayerOnBedrock) {
            player.sendMessage(ChatColor.WHITE + "Please open chat and click the button below to register your account and gain access to the server.");
            player.sendMessage("");
            player.spigot().sendMessage(registerAccount);
        } else {
            player.sendMessage(ChatColor.WHITE + "Please type " + ChatColor.GOLD + "/register" + ChatColor.WHITE + " in chat to register your account and gain access to the server.");
        }
    }

    public boolean isRegistered(Player player) {
        User user = luckPerms.getUserManager().getUser(player.getUniqueId());
        return user != null && !user.getPrimaryGroup().equalsIgnoreCase("default");
    }
}