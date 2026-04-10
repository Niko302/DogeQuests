# DogeQuests

Action-based quest system for Hytale. Quests are defined by what players **do** — break blocks, place blocks, craft items, kill mobs — rather than what they collect. Supports NPC-linked quest givers, quest rotation, a monthly leaderboard with prizes, and a full GUI via DogeGui.

---

## Requirements

| Dependency | Required | Purpose |
|---|---|---|
| Hytale Server | Yes | — |
| [DogeGui](https://github.com/Niko302/DogeGui) | Optional | Quest & leaderboard GUI |
| HyCitizens | Optional | NPC linking for quest givers |

The plugin loads and tracks progress without DogeGui or HyCitizens. Without DogeGui the `/quest` command falls back to chat output. Without HyCitizens NPC interaction is unavailable but commands still work.

---

## Installation

1. Drop `DogeQuests-*.jar` into your server's `mods/` folder.
2. Optionally drop `DogeGui-*.jar` and `HyCitizens-*.jar` alongside it.
3. Start the server. A `DogeQuests/` data folder is created with `config.yml` and a `quests/` subfolder.
4. Edit `config.yml` and add quest YAML files to `quests/`.
5. Link quests to NPCs in-game with `/dq link <questId>`.

---

## Commands

### Player commands

| Command | Description |
|---|---|
| `/quest` | Open the active quests GUI (or chat list without DogeGui) |
| `/quest leaderboard` | Open the leaderboard tab directly |
| `/dq progress` | Show your raw progress on all active quests in chat |

`/quests` is an alias for `/quest`. `/dogequests` and `/bq` are aliases for `/dq`.

### Admin commands

All admin commands require the `dogequests.admin` permission.

| Command | Description |
|---|---|
| `/dq link <questId>` | Start a 30-second NPC link session — right-click any HyCitizens NPC to link it to the quest |
| `/dq unlink <questId>` | Remove all NPC links for a quest |
| `/dq links` | List all current NPC → quest links |
| `/dq resetplayer <player> <questId\|all>` | Reset a player's progress and accept status for one quest or all quests |
| `/dq reload` | Reload `config.yml` and all quest YAML files live without restarting the server |

### Permissions

| Permission | Description |
|---|---|
| `dogequests.admin` | Access to all admin commands (`link`, `unlink`, `links`, `resetplayer`, `reload`) |

---

## config.yml

```yaml
# Hours each daily quest group stays active before rotating to the next quest
daily-rotation-hours: 24

# Hours the weekly quest stays active before rotating
weekly-rotation-hours: 168

# Monthly leaderboard rewards — handed out to the top 5 players at month end.
# %player% = that rank's username. %player_1% ... %player_5% = positional names.
monthly-leaderboard:
  top-rewards:
    - command: "eco give 5000 %player%"
      display: "1st Place — $5,000"
    - command: "eco give 4000 %player%"
      display: "2nd Place — $4,000"
    - command: "eco give 3000 %player%"
      display: "3rd Place — $3,000"
    - command: "eco give 2000 %player%"
      display: "4th Place — $2,000"
    - command: "eco give 1000 %player%"
      display: "5th Place — $1,000"
```

---

## Quest YAML format

Each file in `quests/` defines one **rotation group** — a pool of quests that rotate on a schedule. The active quest from each group changes every `daily-rotation-hours` (or `weekly-rotation-hours` if `weekly: true`). 7 quests from the pool are shown per rotation week.

### Rotation header

```yaml
rotation:
  base-id: miner          # Prefix for all quest IDs in this file (e.g. miner_0, miner_1)
  npc-name: "Miner Mike"  # NPC display name shown in the GUI
  weekly: false           # true = weekly rotation, false = daily rotation
```

### Quest entry fields

```yaml
quests:
  - name: "Stone Clearing"
    name-color: "#55AAFF"        # Hex color for the quest title in the GUI
    description: "Break 60 stone blocks."
    type: INDIVIDUAL             # INDIVIDUAL or GLOBAL
    participation-min: 20        # GLOBAL only — minimum personal actions to claim reward
    objectives:
      - action: break
        target: rock_stone
        amount: 60
        anti-abuse: true         # Optional — prevents farming the same block repeatedly
    rewards:
      - command: "eco give 500 %player%"
        display: "500$"          # Text shown in the GUI reward section
```

### Quest types

| Type | How it completes |
|---|---|
| `INDIVIDUAL` | Each player must personally reach all objective amounts |
| `GLOBAL` | The whole server contributes to shared counters. A player must also meet `participation-min` personally to claim the reward |

### Supported actions

| Action | Trigger | Target |
|---|---|---|
| `break` | Player breaks a block | Block type ID (e.g. `rock_stone`, `ore_copper_stone`) |
| `place` | Player places a block | Item ID (e.g. `rock_sandstone`, `plant_seeds_wheat`) |
| `kill` | Player kills an entity | Entity ID (e.g. `goblin`, `wolf`, `bear_grizzly`) |
| `craft` | Player completes a crafting recipe | Recipe ID |

### `anti-abuse` flag

Adding `anti-abuse: true` to an objective prevents players from breaking and re-placing the same block to farm progress. Each block position can only count once per player per quest.

---

## Full YAML example

```yaml
rotation:
  base-id: miner
  npc-name: "Miner Mike"
  weekly: false

quests:
  - name: "Stone Clearing"
    name-color: "#55AAFF"
    description: "Miner Mike has a rock-clearing job on the books and needs an extra hand. Break 60 stone blocks and earn your pay."
    type: INDIVIDUAL
    objectives:
      - action: break
        target: rock_stone
        amount: 60
        anti-abuse: true
    rewards:
      - command: "eco give 500 %player%"
        display: "500$"

  - name: "Community Stone Drive"
    name-color: "#55AAFF"
    description: "The whole server must chip in. Break 3000 stone together. Contribute at least 60 to claim your share."
    type: GLOBAL
    participation-min: 60
    objectives:
      - action: break
        target: rock_stone
        amount: 3000
        anti-abuse: true
    rewards:
      - command: "eco give 750 %player%"
        display: "750$"
```

---

## Data files

Progress is saved every **5 minutes** and on clean shutdown. Files are stored in the `DogeQuests/` data directory.

| File | Contents |
|---|---|
| `config.yml` | Rotation hours and monthly leaderboard rewards |
| `quests/*.yml` | Quest definitions (one rotation group per file) |
| `progress_individual.json` | Per-player, per-quest, per-objective counts |
| `progress_global.json` | Server-wide per-quest, per-objective counts |
| `progress_participation.json` | Per-player contribution totals for GLOBAL quests |
| `claimed_rewards.json` | Which players have already claimed each quest reward |
| `leaderboard_alltime.json` | All-time quest completion counts per player |
| `leaderboard_monthly.json` | Monthly quest completion counts per player |
| `leaderboard_state.json` | Timestamp of last monthly reset |
| `player_names.json` | UUID → username cache for leaderboard display |
| `accepted_quests.json` | Which quests each player has accepted |
| `npc_links.json` | HyCitizens NPC ID → quest ID links |
| `rotation_state.json` | Current rotation position per quest group |

---

## Leaderboard

The `/quest leaderboard` tab shows:
- **Monthly Prizes** — configured rewards for the top 5 players
- **Monthly Rankings** — top 10 players by quests completed this month, with reset countdown
- **All Time Rankings** — top 10 players by total quests completed
- **Your Rankings** — your own rank and quest count in both categories at the bottom

At the end of each calendar month the top 5 players automatically receive their configured rewards (run as console), monthly counts reset to zero, and the new month begins.
