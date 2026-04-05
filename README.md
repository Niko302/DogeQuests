# DogeQuests

Action-based quest system for Hytale. Quests are defined by what players **do** — break blocks, place blocks, craft items — rather than what they collect.

---

## Installation

1. Drop `DogeQuests-1.1.0.jar` into your server's `mods/` folder.
2. Optionally drop `HyCitizens-*.jar` into `mods/` as well to enable NPC linking.
3. Start the server. A `DogeQuests/quests/` folder is created in your plugin data directory, with `miner_bob.yml` as an example.
4. Edit or add quest YAML files, then link them to NPCs using the command below.

---

## How quests work

Each quest is defined in a YAML file inside the `quests/` folder. One file = one quest. You then link that quest to any HyCitizens NPC using `/dq link`. When a player interacts with a linked NPC they see their progress and can claim their reward once complete.

### Quest types

| Type | How it completes |
|---|---|
| `INDIVIDUAL` | Each player must personally reach the objective amounts |
| `GLOBAL` | The whole server contributes to shared counters. Players also need a minimum personal contribution to be eligible for the reward |

---

## Linking a quest to an NPC

NPC linking uses **HyCitizens**. If HyCitizens is not installed the plugin still loads and all quest tracking still works — NPC interaction just won't be available.

**To link a quest to an NPC:**

1. Run `/dq link <questId>` in-game as an admin.
2. Right-click any HyCitizens NPC within **30 seconds**.
3. Done — the link is saved to `npc_links.json` and persists across restarts.

```
/dq link stone_master
> Right-click any NPC within 30 seconds to link it to quest "stone_master".
[right-click NPC]
> Linked NPC "Miner Bob" to quest "stone_master".
```

A single NPC can only be linked to one quest. A quest can have multiple NPCs linked to it. When a player interacts with a linked NPC they automatically see their quest progress. If the quest is complete, the reward is granted on the spot.

---

## Commands

| Command | Permission | Description |
|---|---|---|
| `/dq progress` | — | Show your progress on all active quests |
| `/dq link <questId>` | `dogequests.admin` | Start a 30s NPC link session |
| `/dq unlink <questId>` | `dogequests.admin` | Remove all NPC links for a quest |
| `/dq links` | `dogequests.admin` | List all current NPC → quest links |

`/dogequests` also works. `/dq` is the short alias.

**Example `/dq progress` output:**

```
=== Quest Progress ===

[stone_master] (GLOBAL)
  - Break rock stone: 320 / 10000
  - Place torch: 40 / 500
  Your contribution: 360 / 100 required
  *** COMPLETE — find the linked NPC to claim your reward! ***
```

---

## Config format

```
quests/
├── miner_bob.yml
├── farmer_jane.yml
└── hunter_rex.yml
```

### Full example

```yaml
quest:
  id: stone_master          # Unique ID — used for /dq link and progress tracking
  type: GLOBAL              # GLOBAL or INDIVIDUAL
  participation-min: 100    # Only for GLOBAL — minimum personal actions to claim reward

  objectives:
    - action: break
      target: rock_stone    # Block/item ID to match (as used in Hytale assets)
      amount: 10000

    - action: place
      target: torch
      amount: 500

rewards:
  - "give %player% gold 100"   # Commands run when reward is claimed. %player% = player name
  - "give %player% xp 500"
```

> The `npc` field is no longer required. NPC linking is done in-game with `/dq link`.

### Fields reference

| Field | Required | Description |
|---|---|---|
| `quest.id` | Yes | Unique string identifier for this quest |
| `quest.type` | Yes | `GLOBAL` or `INDIVIDUAL` |
| `quest.participation-min` | GLOBAL only | Minimum personal actions a player must contribute before they can claim |
| `quest.objectives` | Yes | List of objectives (see below) |
| `rewards` | No | Server commands run on reward claim. `%player%` is replaced with the player's name |

### Objective fields

| Field | Description |
|---|---|
| `action` | `break`, `place`, `craft` (see [Supported Actions](#supported-actions)) |
| `target` | Asset ID to match. For `break`/`place` this is the block type ID. For `craft` this is the recipe ID |
| `amount` | How many times the action must occur |

All objectives must be completed for the quest to be considered complete.

---

## Supported actions

| Action | Trigger | Target value |
|---|---|---|
| `break` | Player breaks a block | Block type ID (e.g. `rock_stone`, `ore_copper_basalt`) |
| `place` | Player places a block | Item ID of the item placed (e.g. `torch`, `wood_pine_plank`) |
| `craft` | Player completes a crafting recipe | Recipe ID (e.g. `pickaxe_iron`) |
| `kill` | Player kills an entity | ⚠️ Pending — see note below |
| `fish` | Player catches a fish | ⚠️ Pending — see note below |

> **KILL and FISH** are defined in the action system and will be tracked automatically once the relevant Hytale server events are available. Quest configs using these actions can be written now — they just won't increment until the listeners are wired up in a future update.

---

## Progress tracking

Progress is saved to JSON files in the plugin data directory and reloaded on startup.

| File | Contents |
|---|---|
| `progress_individual.json` | Per-player, per-quest, per-objective counts |
| `progress_global.json` | Server-wide per-quest, per-objective counts |
| `progress_participation.json` | Per-player contribution totals for GLOBAL quests |
| `claimed_rewards.json` | Which players have already claimed each quest's reward |
| `npc_links.json` | Citizen ID → quest ID links set via `/dq link` |

---

## Adding a new action type

1. Add a value to `QuestAction` enum:
   ```java
   // QuestAction.java
   SMELT,
   ```

2. Create a listener that calls the dispatcher:
   ```java
   dispatcher.dispatch(playerUUID, QuestAction.SMELT, itemId);
   ```

3. Register it in `DogeQuestsPlugin.start()`.

Any quest config using `action: smelt` will automatically start tracking.

---

## Example: individual quest

```yaml
quest:
  id: iron_crafter
  type: INDIVIDUAL

  objectives:
    - action: craft
      target: pickaxe_iron
      amount: 5

rewards:
  - "give %player% emerald 3"
```

Every player must personally craft 5 iron pickaxes. Link it to an NPC with `/dq link iron_crafter`.

---

## Example: global event quest

```yaml
quest:
  id: defend_the_town
  type: GLOBAL
  participation-min: 50

  objectives:
    - action: kill
      target: goblin_warrior
      amount: 5000

rewards:
  - "give %player% gold 500"
  - "give %player% reputation 10"
```

The whole server must kill 5000 goblin warriors together. Each player who contributed at least 50 kills can claim the reward.
