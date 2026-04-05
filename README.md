# DogeQuests

Action-based quest system for Hytale. Quests are defined by what players **do** — break blocks, place blocks, craft items — rather than what they collect.

---

## Installation

1. Drop `DogeQuests-1.0.0.jar` into your server's `mods/` folder.
2. Start the server. A `DogeQuests/quests/` folder is created in your plugin data directory, with `miner_bob.yml` as an example.
3. Edit or add quest files, then restart.

---

## How quests work

Each quest is defined in a YAML file inside the `quests/` folder. One file = one quest, bound to one NPC. When a player interacts with that NPC they can see their progress and claim their reward once complete.

### Quest types

| Type | How it completes |
|---|---|
| `INDIVIDUAL` | Each player must personally reach the objective amounts |
| `GLOBAL` | The whole server contributes to shared counters. Players also need a minimum personal contribution to be eligible for the reward |

---

## Linking a quest to an NPC

Set the `npc` field at the top of the YAML file to the NPC's asset ID (the string identifier used in the Hytale asset editor, e.g. `miner_bob`).

```yaml
npc: miner_bob   # ← NPC asset ID
```

When a player talks to that NPC, DogeQuests looks up quests where `npc` matches and shows progress / handles reward claiming.

> One NPC = one quest file. If you want an NPC to offer multiple quests, create multiple files with the same `npc` value.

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
npc: miner_bob

quest:
  id: stone_master          # Unique ID — used internally for progress tracking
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

### Fields reference

| Field | Required | Description |
|---|---|---|
| `npc` | Yes | NPC asset ID this quest belongs to |
| `quest.id` | Yes | Unique string identifier for this quest |
| `quest.type` | Yes | `GLOBAL` or `INDIVIDUAL` |
| `quest.participation-min` | GLOBAL only | How many total actions a player must personally contribute before they can claim |
| `quest.objectives` | Yes | List of objectives (see below) |
| `rewards` | No | List of server commands run on reward claim. `%player%` is replaced with the player's name |

### Objective fields

| Field | Description |
|---|---|
| `action` | `break`, `place`, `craft` (see [Supported Actions](#supported-actions)) |
| `target` | The asset ID to match. For `break`/`place` this is the block type ID. For `craft` this is the recipe ID |
| `amount` | How many times the action must occur |

All objectives must be completed for the quest to be complete.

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

Progress is saved to JSON files in the plugin data directory and loaded on startup, so progress survives server restarts.

| File | Contents |
|---|---|
| `progress_individual.json` | Per-player, per-quest, per-objective counts |
| `progress_global.json` | Server-wide per-quest, per-objective counts |
| `progress_participation.json` | Per-player contribution totals for GLOBAL quests |
| `claimed_rewards.json` | Which players have already claimed each quest's reward |

---

## Commands

| Command | Description |
|---|---|
| `/dogequests progress` | Shows your current progress on all active quests |

Example output:

```
=== Quest Progress ===

[stone_master] (GLOBAL)
  - Break rock stone: 320 / 10000
  - Place torch: 40 / 500
  Your contribution: 360 / 100 required
  *** COMPLETE — speak to NPC 'miner_bob' to claim your reward! ***
```

---

## Adding a new action type

1. Add a value to `QuestAction` enum:
   ```java
   // QuestAction.java
   SMELT,
   ```

2. Create a listener that calls the dispatcher:
   ```java
   // In your new listener or via registerGlobal:
   dispatcher.dispatch(playerUUID, QuestAction.SMELT, itemId);
   ```

3. Register it in `DogeQuestsPlugin.start()`.

That's it — any quest config using `action: smelt` will automatically start tracking.

---

## Example: individual quest

```yaml
npc: crafting_npc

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

Every player must personally craft 5 iron pickaxes to complete this quest.

---

## Example: global event quest

```yaml
npc: town_elder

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

The whole server must kill 5000 goblin warriors together. Each player who personally contributed at least 50 kills can claim the reward.
