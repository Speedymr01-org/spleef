# Spleef

A classic Spleef minigame plugin for Paper Minecraft servers. Break snow beneath other players to eliminate them — last player (or team) standing wins.

## Features

- **Multiple game modes** — FFA, Solos, Duos, Trios, Quads
- **Arena management** — Create arenas in-game with selection tools
- **Particle bounding box** — While an arena is being built its bounds are outlined with particles: the box follows you after `pos1`, stays for a few seconds after `pos2`, and `/spleef arena outline <name> [seconds]` redraws the bounds of an existing arena on demand
- **Team support** — Color-coded teams with friendly-fire immunity
- **Block-based economy** — Break a block → get a snowball
- **Snowball knockback** — Snowballs knock opponents away (no friendly fire)
- **Full arena snapshot** — Entire arena volume is saved and restored after each game
- **Glass platforms** — Players stand on glass above the snow floor; platforms removed at start
- **Player freeze** — Horizontal movement locked during lobby/countdown (jumping allowed)
- **Auto floor fill** — Snow floor auto-generates on first join, clears on last leave
- **Tournament support** — Registers as a [TournamentManager](https://modrinth.com/plugin/tournament-manager) provider, and shows a clickable link to it in chat when a game ends (toggle with `tournament-link` in `config.yml`)
- **Automatic update checks** – Detects newer releases on Modrinth, downloads them to `plugins/Spleef/update/` and keeps telling the console and operators until you install them

## Commands

All commands use the `/spleef` namespace. Admin commands require `spleef.admin` permission (default: OP).

### Player Commands

| Command | Description |
|---------|-------------|
| `/spleef join [arena]` | Join a game (auto-creates if none exists) |
| `/spleef leave` | Leave your current game |
| `/spleef list` | List all arenas and their status |
| `/spleef info <arena>` | Show arena details |

### Admin Commands

| Command | Description |
|---------|-------------|
| `/spleef arena create <name>` | Create a new arena |
| `/spleef arena pos1 <name>` | Set first corner of arena bounds |
| `/spleef arena pos2 <name>` | Set second corner (auto-finalizes bounds) |
| `/spleef arena addspawn <name>` | Add a spawn point at your location |
| `/spleef arena type <name> <type>` | Set game type (ffa/solos/duos/trios/quads) |
| `/spleef arena players-needed <name> <n>` | Override minimum players |
| `/spleef arena outline <name> [seconds]` | Show an arena's bounds with particles (run again to hide) |
| `/spleef start [arena]` | Force-start a game |
| `/spleef stop [arena]` | Stop a game |

## Game Types

| Type | Min Players | Team Size | Description |
|------|-------------|-----------|-------------|
| `ffa` | 2 | 1 | Free-for-all |
| `solos` | 2 | 1 | Free-for-all (alias) |
| `duos` | 4 | 2 | Teams of 2 |
| `trios` | 6 | 3 | Teams of 3 |
| `quads` | 8 | 4 | Teams of 4 |

## Arena Bounds Preview

While an arena is being created its bounds are outlined with particles so you can see the region
you are selecting:

- After `/spleef arena pos1 <name>` a particle box follows your position (from `pos1` to where you
  stand) until you run `/spleef arena pos2 <name>`.
- When `pos2` is set the finished box stays visible for `show-seconds` so you can check the bounds.
- `/spleef arena outline <name> [seconds]` shows the bounds of an existing arena again; run it a
  second time to hide them.

```yaml
arena-preview:
  enabled: true          # draw the bounds with particles
  show-seconds: 10       # how long the finished box stays visible after pos2 (1-300)
  particle: END_ROD      # any particle name (e.g. END_ROD, HAPPY_VILLAGER, GLOW)
  spacing: 1.0           # distance between particles along an edge, 0.25-4.0 blocks
```

Particles that need extra data (`DUST`, `BLOCK`, `ITEM`, ...) cannot be drawn as bare dots and fall
back to `END_ROD`. Very large boxes are sampled more coarsely so one redraw never sends more than
about 1200 particles.

## How to Play

1. **Set up an arena:**
   ```
   /spleef arena create myarena
   /spleef arena pos1 myarena     (stand at one corner)
   /spleef arena pos2 myarena     (stand at opposite corner)
   /spleef arena addspawn myarena (stand where players should spawn)
   /spleef arena type myarena duos
   ```
   While you build it a particle box shows the bounds: after `pos1` it follows you until you set
   `pos2`, and the finished box stays visible for a few seconds so you can check it. Use
   `/spleef arena outline myarena` any time to see the bounds again (run it twice to hide them).

2. **Add more spawn points** — one per player (run `/spleef arena addspawn myarena` at each spawn location)

3. **Join and play:**
   ```
   /spleef join myarena
   ```
   The game auto-starts when enough players join. An admin can also `/spleef start myarena`.

4. **Break snow blocks** beneath opponents to make them fall. Each broken block gives you a snowball.

5. **Hit opponents with snowballs** to knock them back (horizontal knockback, 1.2 strength). No friendly fire on teams.

6. **Last player/team standing wins!**

## Permissions

| Permission | Default | Description |
|------------|---------|-------------|
| `spleef.admin` | OP | Admin commands (arena setup, start/stop) |
| `spleef.update` | OP | Receive update notices in chat |


## Automatic Updates

Spleef checks [Modrinth](https://modrinth.com/plugin/spleef-paper) for a newer release when the server starts and then every 10 minutes while it runs. When one is found it is downloaded to `plugins/Spleef/update/`, printed to the console, and shown to operators when they join. A version is announced once, so the periodic checks do not spam the console.

Nothing is installed automatically and the server is never stopped. To update, replace the old Spleef jar in `plugins/` with the downloaded file and restart. The notice keeps appearing until the running version is no longer older than the downloaded jar; the plugin removes already-applied jars from the update folder on startup, so the message stops by itself once you have updated.

There is no update command — the download and the notices are automatic.

### Update configuration

```yaml
update-checking:
  enabled: true                # check on startup
  interval-minutes: 10         # poll Modrinth while running (0 = startup only)
  notify-ops-on-join: true     # remind operators when they join
  notice-message: "&6[Spleef] &7v%latest% has been downloaded to &f%folder%&7. Replace the old Spleef jar with &f%file%&7 and restart the server. This notice stays until you update."
  join-message: "&6[Spleef] &7Update v%latest% is waiting in &f%folder%&7. Install &f%file%&7 and restart to stop this message."
```

Both messages accept `&` colour codes and these placeholders:

| Placeholder | Replaced with |
|-------------|---------------|
| `%current%` | The version that is running |
| `%latest%` | The new version |
| `%folder%` | Folder the new jar was downloaded to |
| `%file%` | File name of the new jar |
| `%download%` | Clickable link to the Modrinth version page |
| `%url%` | Plain Modrinth version page URL |

`config.yml` is upgraded in place on startup: new keys are added with their defaults, the values you edited are kept, and keys the plugin no longer uses are dropped. When a bundled default changes in a new release, a value that still holds the old default is migrated as well, tracked by `config-version`. Update notices are only sent to players with `spleef.update` (default: OP).


## Installation

1. Download the JAR from [Modrinth](https://modrinth.com/plugin/spleef-paper/versions) or [GitHub Releases](https://github.com/Speedymr01-org/spleef/releases)
2. Place in your server's `plugins/` folder
3. Start (or restart) the server
4. Configure arenas using `/spleef arena create`

## Building from Source

```bash
git clone https://github.com/Speedymr01-org/spleef.git
cd spleef
pwsh ./build.ps1   # Windows
# or
mvn clean package  # any OS
```

Requires JDK 21+ and Maven 3.8+.

## Technical Details

- Built on Paper API 26.1.2+
- Full 3D arena snapshot at game start restores all block changes on game end
- No natural block drops — blocks broken in the arena give snowballs directly
- Void damage eliminated players; all other damage is cancelled
- Player locations are saved on join and restored on leave/game end
- Arena data persists to `arenas.yml` via the Paper configuration API (existing arena data is moved out of `config.yml` automatically on first start)
- Downloaded updates are written to `plugins/Spleef/update/` and never installed while the server is running
