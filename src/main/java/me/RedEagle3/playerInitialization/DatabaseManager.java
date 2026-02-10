package me.RedEagle3.playerInitialization;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import java.sql.*;

public class DatabaseManager {

    private final JavaPlugin plugin;

    private String URL;
    private String USER;
    private String PASSWORD;

    public DatabaseManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void init() {
        setupDatabase();
        testConnection(); // just to confirm it's working during plugin enable
    }

    private void setupDatabase() {
        FileConfiguration config = plugin.getConfig();
        String host = config.getString("database.host");
        int port = config.getInt("database.port");
        String database = config.getString("database.name");
        USER = config.getString("database.user");
        PASSWORD = config.getString("database.password");
        URL = "jdbc:mysql://" + host + ":" + port + "/" + database + "?useSSL=false";
    }

    private void testConnection() {
        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD)) {
            plugin.getLogger().info("Successfully connected to MySQL.");
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to connect to MySQL.");
            plugin.getLogger().severe("URL: " + URL);
            plugin.getLogger().severe("User: " + USER);
            e.printStackTrace();
        }
    }

    public void upsertRegistration(String username, String email, String uuid) {
        String sql = "INSERT INTO player_registrations (player_uuid, minecraft_username, erau_email, status) " +
                "VALUES (?, ?, ?, 'PENDING') " +
                "ON DUPLICATE KEY UPDATE minecraft_username = VALUES(minecraft_username), " +
                "erau_email = VALUES(erau_email), " +
                "status = 'PENDING'";

        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, uuid);
            stmt.setString(2, username);
            stmt.setString(3, email);
            stmt.executeUpdate();

            plugin.getLogger().info("Upserted registration for: " + username + " (" + uuid + ")");

        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to upsert registration for: " + username);
            e.printStackTrace();
        }
    }


    public String getRegistrationStatus(String uuid) {
        String sql = "SELECT status FROM player_registrations WHERE player_uuid = ? ORDER BY id DESC LIMIT 1";

        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, uuid);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                return rs.getString("status");
            }

        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to get registration status for: " + uuid);
            e.printStackTrace();
        }

        return null;
    }

    public void updateStatus(String uuid, String status) {
        String sql = "UPDATE player_registrations SET status = ? WHERE player_uuid = ?";

        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, status);
            stmt.setString(2, uuid);
            stmt.executeUpdate();

            plugin.getLogger().info("Updated " + uuid + " to status: " + status);

        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to update status for " + uuid);
            e.printStackTrace();
        }
    }

    public boolean isEmailAlreadyApproved(String email) {
        String sql = "SELECT COUNT(*) FROM player_registrations WHERE erau_email = ? AND status = 'APPROVED'";

        try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, email);
            ResultSet resultSet = stmt.executeQuery();

            if (resultSet.next()) {
                int count = resultSet.getInt(1);
                return count > 0;
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Error checking if email is already approved: " + email);
            e.printStackTrace();
        }
        return false;
    }
}