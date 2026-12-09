# PlayerInitialization

**A custom player registration plugin developed for the ERRSA Minecraft network to link players' Minecraft usernames with their ERAU email addresses and verify their student status.**

PlayerInitialization is a custom plugin developed for the ERRSA Minecraft server. It manages new player onboarding, requiring players to agree to server rules before submitting their ERAU email for verification.

Through a centralized MySQL database and Microsoft Power Automate workflow, registration requests are processed and verified. Once approved, the plugin automatically updates player permissions and grants server access.

---

## Features

- **Player Onboarding:** Guides new players through the registration process.
- **Rules Agreement:** Requires players to review and accept server rules.
- **ERAU Email Verification:** Links Minecraft accounts to ERAU email addresses.
- **Automated Registration:** Processes verification requests through Microsoft Power Automate.
- **SQL Integration:** Stores registration information and verification status.
- **Automatic Access:** Updates player permissions and completes onboarding upon approval.

---

## Commands & Permissions

| Command | Permission | Description |
|---|---|---|
| `/agree` | `playerinit.agree` | Accepts the server rules and begins registration. |
| `/disagree` | `playerinit.disagree` | Declines the server rules and disconnects the player. |
| `/register` | `playerinit.register` | Initiates the ERAU email registration process. |
| `/cancelpolling` | `playerinit.cancelpolling` | **Admin command** to cancel all active registration polling tasks. |

---

## Registration Workflow

The registration process follows a series of steps to ensure that new players are properly verified before receiving server access.

1. **Player Joins:** New players are identified through their LuckPerms group.
2. **Rules Agreement:** Players must review and agree to the server rules.
3. **Email Submission:** Players submit a valid ERAU email address.
4. **Database Entry:** The registration request is inserted or updated in the MySQL database with a `PENDING` status.
5. **Email Verification:** Microsoft Power Automate processes the request and updates its status.
6. **Registration Processing:** The plugin detects the updated status and executes the appropriate registration logic.

### Registration Statuses

| Status | Description |
|---|---|
| `PENDING` | Registration request has been submitted and is awaiting verification. |
| `APPROVED` | Email verification was successful. Player receives server access. |
| `DENIED` | Registration request was explicitly denied. |
| `INVALID` | Submitted email is not associated with a valid Microsoft account. |
| `TIMEOUT` | Registration request expired before completion. |

---

## Database Structure

The plugin uses a MySQL table named `player_registrations` to maintain registration information.

| Column | Description |
|---|---|
| `id` | Unique registration record identifier. |
| `player_uuid` | Minecraft player's UUID. |
| `minecraft_username` | Player's Minecraft username. |
| `erau_email` | Submitted ERAU email address. |
| `status` | Current registration status. |
| `updated_at` | Timestamp of the most recent database entry update. |
| `created_at` | Timestamp of when the database entry was created. |

Each player is maintained as a single database entry, identified by their Minecraft UUID. New registration attempts update the existing record rather than creating duplicate entries.

---

## Configuration

Database connection information and other plugin settings are managed through `config.yml`.

```yaml
# ===========================================
# Player Initialization Configuration  v1.5.5
# ===========================================

# LuckPerms track name
track-name: "main"

# Discord link
discord-link: https://discord.com/invite/...

# SQL Database information
database:
  host: hostname
  port: 0000
  name: database_name
  user: database_user
  password: database_password

# Location players get sent after registering
spawn-location:
  world: "PlayerInit"
  x: 0
  y: 0
  z: 0
  yaw: 90.0
  pitch: 0.0
```

**Note:** Replace the example database credentials and Discord link with the appropriate server values.

---

## Technical Details

- Registration requests are associated with Minecraft UUIDs rather than usernames.
- Database operations use prepared statements to prevent SQL injection.
- Registration records use an SQL upsert to maintain a single entry per player.
- Registration polling runs every 5 seconds while a request is pending.
- Existing polling tasks are cancelled before new polling tasks are created.
- Terminal registration statuses stop polling and trigger their corresponding handlers.
- Approval processing includes additional safeguards against duplicate execution.
- Database timestamps are maintained automatically through MySQL.

---

## Requirements

- Java 21
- Paper 1.21.4 or compatible version
- LuckPerms plugin installed and configured with the specified track from the plugin's config
- MySQL database configured and accessible by the server
- Microsoft Power Automate workflow configured for registration verification
- Database table and columns configured to match the plugin's expected schema

---

## Installation

1. Build both the Paper and Velocity modules or download the latest version from the release section.
2. Place the `PlayerInitialization.jar` file into the server's `plugins` directory.
3. Start the network and allow the plugin to generate it's configuration file.
4. Update the plugin configuration with your MySQL connection details and other relevant settings.
5. Ensure Power Automate and the SQL database are running and communicating properly.
6. It's always recommended to do a test run of the full system to ensure all components are working seemlessly.

---

## Credits

**Developed by:** The ERRSA MC Dev Team

**Organization:** Embry-Riddle Student Association (ERRSA)

**Website:** https://errsa-minecraft-handbook.onrender.com/
