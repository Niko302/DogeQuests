# DogeQuests

Action-based quest and challenge system for Hytale. Quests are defined by what players **do** — break blocks, place blocks, craft items, kill mobs — rather than what they collect. Supports rotating quest pools, global server-wide quests, NPC quest givers, a monthly leaderboard with prizes, a challenge system with token rewards, and a built-in GUI editor.

## Requirements

| Dependency | Required | Purpose |
|---|---|---|
| Hytale Server | Yes | — |
| [DogeGui](https://github.com/Niko302/DogeGui) | Optional | Quest, challenge & leaderboard GUIs (chat fallback if missing) |
| HyCitizens | Optional | NPC linking for quest givers |
| MultipleHUD | Optional | Quest progress HUD overlay |

The plugin loads and tracks progress without any optional dependencies. Without DogeGui the `/quest` command falls back to chat output.

## Installation

1. Drop `DogeQuests-*.jar` into your server's `mods/` folder.
2. Optionally drop `DogeGui-*.jar`, `HyCitizens-*.jar`, and `MultipleHUD-*.jar` alongside it.
3. Start the server — a `DogeQuests/` data folder is created with `config.yml`, `quests/`, and `challenges/` subfolders.
4. Edit `config.yml` and add quest/challenge YAML files.
5. Link quests to NPCs in-game with `/dq link <questId>`.

## Commands

### Player Commands

| Command | Description |
|---|---|
| `/quest` | Open the active quests GUI |
| `/quest leaderboard` | Open the leaderboard tab |
| `/quest challenges [categoryId]` | Open the challenges GUI |
| `/quest claimchallenge <challengeId>` | Claim a completed challenge reward |
| `/quest togglehud` | Toggle the quest progress HUD on/off |
| `/dq progress` | Show your raw progress on all active quests in chat |
| `/challengetokens` | View your challenge token balance |

`/quests` is an alias for `/quest`. `/dogequests` and `/bq` are aliases for `/dq`.

**Permission:** `dogequests.open`

### Admin Commands

All admin commands require the `dogequests.admin` permission.

| Command | Description |
|---|---|
| `/dq link <questId>` | Start a 30-second NPC link session — right-click any HyCitizens NPC to link it |
| `/dq unlink <questId>` | Remove all NPC links for a quest |
| `/dq links` | List all current NPC → quest links |
| `/dq resetplayer <player> <questId\|all>` | Reset a player's progress and accept status |
| `/dq resetchallenge <player> <challengeId\|all>` | Reset a player's challenge progress |
| `/dq reload` | Reload `config.yml` and all quest/challenge YAML files live |
| `/dq editor` | Open the quest editor GUI |
| `/dq bypass` | Toggle anti-abuse bypass for yourself (testing tool) |
| `/challengetokens give <player> <amount>` | Give challenge tokens to a player |
| `/challengetokens set <player> <amount>` | Set a player's challenge token balance |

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

## Quest YAML Format

Each file in `quests/` defines one **rotation group** — a pool of quests that rotate on a schedule.

### Rotation Header

```yaml
rotation:
  base-id: miner          # Prefix for all quest IDs in this file (e.g. miner_0, miner_1)
  npc-name: "Miner Mike"  # NPC display name shown in the GUI
  weekly: false           # true = weekly rotation, false = daily rotation
```

### Quest Fields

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
        anti-abuse: true         # Prevents farming the same block position repeatedly
    rewards:
      - command: "eco give 500 %player%"
        display: "500$"          # Text shown in the GUI reward section
```

### Quest Types

| Type | How it completes |
|---|---|
| `INDIVIDUAL` | Each player must personally reach all objective amounts |
| `GLOBAL` | The whole server contributes to shared counters. A player must also meet `participation-min` personally to claim the reward |

### Supported Actions

| Action | Trigger | Target |
|---|---|---|
| `break` | Player breaks a block | Block type ID (e.g. `rock_stone`, `ore_copper_stone`) |
| `place` | Player places a block | Item ID (e.g. `rock_sandstone`, `plant_seeds_wheat`) |
| `kill` | Player kills an entity | Entity ID (e.g. `goblin`, `wolf`, `bear_grizzly`) |
| `craft` | Player completes a crafting recipe | Recipe ID |

### Full YAML Example

```yaml
rotation:
  base-id: miner
  npc-name: "Miner Mike"
  weekly: false

quests:
  - name: "Stone Clearing"
    name-color: "#55AAFF"
    description: "Miner Mike needs an extra hand. Break 60 stone blocks and earn your pay."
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

## Challenge YAML Format

Each file in `challenges/` defines one **category**. Default categories created automatically: Building, Farming, Hunting, Logging, Mining, Exploring.

```yaml
category:
  id: mining
  name: "Mining"

challenges:
  - id: first_stone                 # Full ID becomes: mining_first_stone
    name: "Rock Solid"
    name-color: "#55AAFF"
    description: "Break your first stone block."
    objectives:
      - action: break
        target: rock_stone
        amount: 1
    rewards:
      - command: "eco give 100 %player%"
        display: "100$"
```

## Data Files

Progress is saved every **5 minutes** and on clean shutdown. All files stored in `DogeQuests/`.

| File | Contents |
|---|---|
| `config.yml` | Rotation hours and monthly leaderboard rewards |
| `quests/*.yml` | Quest definitions (one rotation group per file) |
| `challenges/*.yml` | Challenge definitions (one category per file) |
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
| `challenge_progress.json` | Per-player challenge progress |
| `challenge_tokens.json` | Per-player token balances |

## Leaderboard

The `/quest leaderboard` tab shows:
- **Monthly Prizes** — configured rewards for the top 5 players
- **Monthly Rankings** — top 10 players by quests completed this month, with reset countdown
- **All Time Rankings** — top 10 players by total quests completed
- **Your Rankings** — your own rank in both categories

At the end of each calendar month the top 5 players automatically receive their configured rewards, monthly counts reset to zero, and the new month begins.
