package com.doge.quests.editor;

import com.doge.quests.model.QuestAction;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.npc.NPCPlugin;

import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Registry of Hytale block / entity type IDs used in the target picker.
 *
 * BREAK and PLACE entries are loaded dynamically from the live Hytale block-type
 * asset map. KILL entries are loaded from NPCPlugin's builderManager, which holds
 * every registered NPC role ID. Both fall back to hardcoded lists if unavailable.
 *
 * Call {@link #clearCache()} on reload to force a fresh scan.
 */
public final class HytaleTypes {

    private HytaleTypes() {}

    private static final Logger LOG = Logger.getLogger("DogeQuests");

    public record TargetEntry(String id, String display, String category) {}

    // ── Dynamic block cache ───────────────────────────────────────────────────

    private static List<TargetEntry> blockCache   = null;
    private static List<TargetEntry> harvestCache = null;

    /** Returns every block type from the live Hytale asset map, sorted by ID. */
    public static synchronized List<TargetEntry> getBlockTargets() {
        if (blockCache == null) blockCache = loadBlockTargets();
        return blockCache;
    }

    /** Returns harvestable StageFinal crop blocks with short display names (e.g. "Wheat"). */
    public static synchronized List<TargetEntry> getHarvestTargets() {
        if (harvestCache == null) harvestCache = loadHarvestTargets();
        return harvestCache;
    }

    /** Call on plugin reload so the next picker open rescans both asset maps. */
    public static synchronized void clearCache() {
        blockCache   = null;
        harvestCache = null;
        killCache    = null;
        iconCache    = null;
    }

    private static List<TargetEntry> loadBlockTargets() {
        try {
            Map<String, BlockType> map = BlockType.getAssetMap().getAssetMap();
            List<TargetEntry> result = map.entrySet().stream()
                .filter(e -> !isInternalBlock(e.getKey())
                    && (!e.getKey().contains("*") || e.getKey().contains("StageFinal")))
                .sorted(Map.Entry.comparingByKey())
                .map(e -> {
                    String id    = e.getKey();
                    String group = e.getValue().getGroup();
                    String cat   = (group != null && !group.isBlank())
                                   ? toDisplay(group) : "Block";
                    return new TargetEntry(id, toDisplay(id), cat);
                })
                .collect(Collectors.toList());

            LOG.log(Level.INFO, "DogeQuests: loaded " + result.size() + " block types from asset map.");
            return result;
        } catch (Exception ex) {
            LOG.log(Level.WARNING,
                "DogeQuests: could not load block types from asset map, using fallback list. " + ex.getMessage());
            return BLOCK_FALLBACK;
        }
    }

    private static List<TargetEntry> loadHarvestTargets() {
        try {
            Map<String, BlockType> map = BlockType.getAssetMap().getAssetMap();
            List<TargetEntry> result = map.entrySet().stream()
                .filter(e -> e.getKey().contains("StageFinal") && !isInternalBlock(e.getKey()))
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new TargetEntry(e.getKey().replace("*", ""),
                                          toHarvestDisplay(e.getKey()),
                                          "Crop"))
                .collect(Collectors.toList());
            LOG.log(Level.INFO, "DogeQuests: loaded " + result.size() + " harvest targets from asset map.");
            return result;
        } catch (Exception ex) {
            LOG.log(Level.WARNING,
                "DogeQuests: could not load harvest targets from asset map, using fallback. " + ex.getMessage());
            return HARVEST_FALLBACK;
        }
    }

    /** "plant_seeds_wheat_StageFinal4" → "Wheat", falls back to toDisplay if pattern doesn't match. */
    private static String toHarvestDisplay(String id) {
        String s = id.replaceAll("(?i)^plant_seeds_", "");
        s = s.replaceAll("(?i)_?StageFinal.*$", "");
        s = s.replace("*", "").trim();
        if (s.isEmpty()) return toDisplay(id);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase();
    }

    private static boolean isInternalBlock(String id) {
        if (id == null || id.isBlank()) return true;
        try {
            String empty   = BlockType.EMPTY_KEY;
            String unknown = BlockType.UNKNOWN_KEY;
            String dbgCube = BlockType.DEBUG_CUBE_KEY;
            String dbgMdl  = BlockType.DEBUG_MODEL_KEY;
            return id.equals(empty) || id.equals(unknown)
                || id.equals(dbgCube) || id.equals(dbgMdl);
        } catch (Exception ignored) {
            return false;
        }
    }

    /** "rock_stone" → "Rock Stone",  "ore_copper_stone" → "Ore Copper Stone" */
    private static String toDisplay(String id) {
        String[] parts = id.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!p.isEmpty()) {
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
            }
        }
        return sb.toString().trim();
    }

    // ── Dynamic KILL cache ────────────────────────────────────────────────────

    private static List<TargetEntry> killCache = null;

    /** Returns every NPC role from NPCPlugin's builderManager, sorted by ID. */
    public static synchronized List<TargetEntry> getKillTargets() {
        if (killCache == null) killCache = loadKillTargets();
        return killCache;
    }

    private static List<TargetEntry> loadKillTargets() {
        try {
            NPCPlugin npcPlugin = NPCPlugin.get();
            if (npcPlugin == null) throw new IllegalStateException("NPCPlugin not loaded");
            java.lang.reflect.Field f = NPCPlugin.class.getDeclaredField("builderManager");
            f.setAccessible(true);
            com.hypixel.hytale.server.npc.asset.builder.BuilderManager bm =
                (com.hypixel.hytale.server.npc.asset.builder.BuilderManager) f.get(npcPlugin);
            Set<String> names = bm.getNameToIndexMap().keySet();
            List<TargetEntry> result = names.stream()
                .filter(n -> n != null && !n.isBlank() && !n.contains("Component"))
                .sorted()
                .map(n -> new TargetEntry(n, toDisplay(n), "NPC"))
                .collect(Collectors.toList());
            LOG.log(Level.INFO, "DogeQuests: loaded " + result.size() + " NPC types from builderManager.");
            return result;
        } catch (Exception ex) {
            LOG.log(Level.WARNING,
                "DogeQuests: could not load NPC types from builderManager, using fallback list. " + ex.getMessage());
            return KILL_FALLBACK;
        }
    }

    // ── Lookup ────────────────────────────────────────────────────────────────

    public static List<TargetEntry> forAction(QuestAction action) {
        return switch (action) {
            case BREAK, PLACE -> getBlockTargets();
            case KILL         -> getKillTargets();
            case HARVEST      -> getHarvestTargets();
            case EXPLORE      -> ZONE_LIST;
            case WALK, SWIM   -> DISTANCE_LIST;
        };
    }

    public static boolean hasTargetPicker(QuestAction action) {
        return action != QuestAction.WALK && action != QuestAction.SWIM;
    }

    /** Default item/block icon ID for each action type (shown on action picker buttons). */
    public static String actionIcon(QuestAction action) {
        return switch (action) {
            case BREAK   -> "Tool_Pickaxe_Iron";
            case PLACE   -> "Rock_Stone";
            case KILL    -> "Weapon_Longsword_Flame";
            case HARVEST -> "Plant_Crop_Wheat_Item";
            case EXPLORE -> "Plant_Cactus_3";
            case WALK    -> "Armor_Wool_Legs";
            case SWIM    -> "Fluid_Water";
        };
    }

    /** Human-readable label for an action type (used in GUI headers). */
    public static String actionLabel(QuestAction action) {
        return switch (action) {
            case BREAK   -> "Break Block";
            case PLACE   -> "Place Block";
            case KILL    -> "Kill Entity";
            case HARVEST -> "Harvest Crop";
            case EXPLORE -> "Explore Zone";
            case WALK    -> "Walk Blocks";
            case SWIM    -> "Swim Blocks";
        };
    }

    // ── Icon picker ──────────────────────────────────────────────────────────

    private static volatile List<TargetEntry> iconCache = null;

    /**
     * Returns all usable icon entries: every block from the live Hytale asset map
     * plus curated weapon/tool/armor/fluid entries (which aren't blocks).
     */
    public static synchronized List<TargetEntry> getIconEntries() {
        if (iconCache == null) iconCache = buildIconList();
        return iconCache;
    }

    private static List<TargetEntry> buildIconList() {
        List<TargetEntry> result = getBlockTargets().stream()
            .filter(e -> !e.id().contains("*"))
            .collect(Collectors.toCollection(java.util.ArrayList::new));
        result.addAll(EQUIPMENT_ICONS);
        return java.util.Collections.unmodifiableList(result);
    }

    private static final List<TargetEntry> EQUIPMENT_ICONS = List.of(
        // Weapons
        new TargetEntry("Weapon_Longsword_Wood",        "Longsword (Wood)",         "Weapon"),
        new TargetEntry("Weapon_Longsword_Iron",        "Longsword (Iron)",         "Weapon"),
        new TargetEntry("Weapon_Longsword_Flame",       "Longsword (Flame)",        "Weapon"),
        new TargetEntry("Weapon_Longsword_Adamantite",  "Longsword (Adamantite)",   "Weapon"),
        new TargetEntry("Weapon_Shortsword_Wood",       "Shortsword (Wood)",        "Weapon"),
        new TargetEntry("Weapon_Shortsword_Iron",       "Shortsword (Iron)",        "Weapon"),
        new TargetEntry("Weapon_Longbow_Wood",          "Longbow (Wood)",           "Weapon"),
        new TargetEntry("Weapon_Longbow_Iron",          "Longbow (Iron)",           "Weapon"),
        new TargetEntry("Weapon_Crossbow_Wood",         "Crossbow (Wood)",          "Weapon"),
        new TargetEntry("Weapon_Shield_Wood",           "Shield (Wood)",            "Weapon"),
        new TargetEntry("Weapon_Staff_Wood",            "Staff (Wood)",             "Weapon"),
        // Tools
        new TargetEntry("Tool_Pickaxe_Wood",            "Pickaxe (Wood)",           "Tool"),
        new TargetEntry("Tool_Pickaxe_Iron",            "Pickaxe (Iron)",           "Tool"),
        new TargetEntry("Tool_Pickaxe_Adamantite",      "Pickaxe (Adamantite)",     "Tool"),
        new TargetEntry("Tool_Hatchet_Wood",            "Hatchet (Wood)",           "Tool"),
        new TargetEntry("Tool_Hatchet_Iron",            "Hatchet (Iron)",           "Tool"),
        new TargetEntry("Tool_Hatchet_Adamantite",      "Hatchet (Adamantite)",     "Tool"),
        new TargetEntry("Tool_Shovel_Wood",             "Shovel (Wood)",            "Tool"),
        new TargetEntry("Tool_Shovel_Iron",             "Shovel (Iron)",            "Tool"),
        new TargetEntry("Tool_Hammer_Wood",             "Hammer (Wood)",            "Tool"),
        new TargetEntry("Tool_Hammer_Iron",             "Hammer (Iron)",            "Tool"),
        new TargetEntry("Tool_Sickle_Wood",             "Sickle (Wood)",            "Tool"),
        new TargetEntry("Tool_Sickle_Iron",             "Sickle (Iron)",            "Tool"),
        // Armor
        new TargetEntry("Armor_Wool_Helmet",            "Wool Helmet",              "Armor"),
        new TargetEntry("Armor_Wool_Chest",             "Wool Chest",               "Armor"),
        new TargetEntry("Armor_Wool_Legs",              "Wool Leggings",            "Armor"),
        new TargetEntry("Armor_Wool_Feet",              "Wool Boots",               "Armor"),
        new TargetEntry("Armor_Leather_Helmet",         "Leather Helmet",           "Armor"),
        new TargetEntry("Armor_Leather_Chest",          "Leather Chest",            "Armor"),
        new TargetEntry("Armor_Leather_Legs",           "Leather Leggings",         "Armor"),
        new TargetEntry("Armor_Leather_Feet",           "Leather Boots",            "Armor"),
        new TargetEntry("Armor_Iron_Helmet",            "Iron Helmet",              "Armor"),
        new TargetEntry("Armor_Iron_Chest",             "Iron Chestplate",          "Armor"),
        new TargetEntry("Armor_Iron_Legs",              "Iron Leggings",            "Armor"),
        new TargetEntry("Armor_Iron_Feet",              "Iron Boots",               "Armor"),
        // Crop items (not in block map)
        new TargetEntry("Plant_Crop_Wheat_Item",        "Wheat Item",               "Crop"),
        new TargetEntry("Plant_Crop_Corn_Item",         "Corn Item",                "Crop"),
        new TargetEntry("Plant_Crop_Pumpkin_Item",      "Pumpkin Item",             "Crop"),
        new TargetEntry("Plant_Crop_Carrot_Item",       "Carrot Item",              "Crop"),
        new TargetEntry("Plant_Crop_Potato_Item",       "Potato Item",              "Crop"),
        new TargetEntry("Plant_Crop_Tomato_Item",       "Tomato Item",              "Crop"),
        // Fluids
        new TargetEntry("Fluid_Water",                  "Water",                    "Fluid"),
        new TargetEntry("Fluid_Lava",                   "Lava",                     "Fluid")
    );

    // ── Fallbacks ─────────────────────────────────────────────────────────────

    private static final List<TargetEntry> KILL_FALLBACK = List.of(
        new TargetEntry("boar",         "Boar",          "Animal"),
        new TargetEntry("wolf",         "Wolf",          "Animal"),
        new TargetEntry("bear_grizzly", "Bear Grizzly",  "Animal"),
        new TargetEntry("toad_rhino",   "Toad Rhino",    "Animal"),
        new TargetEntry("deer",         "Deer",          "Animal"),
        new TargetEntry("rabbit",       "Rabbit",        "Animal"),
        new TargetEntry("goblin",       "Goblin",        "Monster"),
        new TargetEntry("cave_spider",  "Cave Spider",   "Monster"),
        new TargetEntry("klops",        "Klops",         "Monster"),
        new TargetEntry("trork",        "Trork",         "Monster"),
        new TargetEntry("scorpion",     "Scorpion",      "Monster"),
        new TargetEntry("skeleton",     "Skeleton",      "Monster"),
        new TargetEntry("zombie",       "Zombie",        "Monster")
    );

    public static final List<TargetEntry> ZONE_LIST = List.of(
        new TargetEntry("Emerald_Wilds",          "Zone 1 - Emerald Wilds",          "Zone"),
        new TargetEntry("Howling_Sands",           "Zone 2 - Howling Sands",          "Zone"),
        new TargetEntry("Whisperfrost_Frontiers",  "Zone 3 - Whisperfrost Frontiers", "Zone"),
        new TargetEntry("Devastated_Lands",        "Zone 4 - Devastated Lands",       "Zone"),
        new TargetEntry("Oceans",                  "Oceans",                          "Zone")
    );

    public static final List<TargetEntry> DISTANCE_LIST = List.of();

    private static final List<TargetEntry> HARVEST_FALLBACK = List.of(
        new TargetEntry("plant_seeds_wheat_StageFinal4",   "Wheat",   "Crop"),
        new TargetEntry("plant_seeds_carrot_StageFinal4",  "Carrot",  "Crop"),
        new TargetEntry("plant_seeds_corn_StageFinal4",    "Corn",    "Crop"),
        new TargetEntry("plant_seeds_pumpkin_StageFinal4", "Pumpkin", "Crop")
    );

    private static final List<TargetEntry> BLOCK_FALLBACK = List.of(
        new TargetEntry("rock_stone",          "Rock Stone",          "Rock"),
        new TargetEntry("rock_limestone",      "Rock Limestone",      "Rock"),
        new TargetEntry("rock_shale",          "Rock Shale",          "Rock"),
        new TargetEntry("rock_basalt",         "Rock Basalt",         "Rock"),
        new TargetEntry("rock_sandstone",      "Rock Sandstone",      "Rock"),
        new TargetEntry("rock_granite",        "Rock Granite",        "Rock"),
        new TargetEntry("rock_calcite",        "Rock Calcite",        "Rock"),
        new TargetEntry("rock_marble",         "Rock Marble",         "Rock"),
        new TargetEntry("ore_copper_stone",    "Ore Copper Stone",    "Ore"),
        new TargetEntry("ore_iron_stone",      "Ore Iron Stone",      "Ore"),
        new TargetEntry("ore_silver_stone",    "Ore Silver Stone",    "Ore"),
        new TargetEntry("ore_gold_stone",      "Ore Gold Stone",      "Ore"),
        new TargetEntry("ore_ruby_stone",      "Ore Ruby Stone",      "Ore"),
        new TargetEntry("wood_oak_trunk",      "Wood Oak Trunk",      "Wood"),
        new TargetEntry("wood_birch_trunk",    "Wood Birch Trunk",    "Wood"),
        new TargetEntry("wood_fir_trunk",      "Wood Fir Trunk",      "Wood"),
        new TargetEntry("wood_maple_trunk",    "Wood Maple Trunk",    "Wood"),
        new TargetEntry("wood_cedar_trunk",    "Wood Cedar Trunk",    "Wood"),
        new TargetEntry("wood_ash_trunk",      "Wood Ash Trunk",      "Wood"),
        new TargetEntry("wood_beech_trunk",    "Wood Beech Trunk",    "Wood"),
        new TargetEntry("wood_willow_trunk",   "Wood Willow Trunk",   "Wood"),
        new TargetEntry("wood_palm_trunk",     "Wood Palm Trunk",     "Wood"),
        new TargetEntry("soil_dirt",           "Soil Dirt",           "Soil"),
        new TargetEntry("soil_gravel",         "Soil Gravel",         "Soil"),
        new TargetEntry("soil_sand",           "Soil Sand",           "Soil"),
        new TargetEntry("plant_seeds_wheat",   "Plant Seeds Wheat",   "Plant"),
        new TargetEntry("plant_seeds_corn",    "Plant Seeds Corn",    "Plant"),
        new TargetEntry("plant_seeds_carrot",  "Plant Seeds Carrot",  "Plant"),
        new TargetEntry("plant_seeds_pumpkin", "Plant Seeds Pumpkin", "Plant")
    );
}
