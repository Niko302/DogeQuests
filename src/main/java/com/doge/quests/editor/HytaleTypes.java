package com.doge.quests.editor;

import com.doge.quests.model.QuestAction;

import java.util.*;

/**
 * Registry of known Hytale block / entity type IDs used in the target picker.
 *
 * <p>Organised by action type.  Each entry has an {@code id} (the raw target string),
 * a {@code display} name (shown in the picker), and a {@code category} label.
 *
 * <p>The lists are intentionally broad — admins can always type a custom ID.
 */
public final class HytaleTypes {

    private HytaleTypes() {}

    public record TargetEntry(String id, String display, String category) {}

    // ── BREAK targets ─────────────────────────────────────────────────────────

    public static final List<TargetEntry> BREAK = List.of(
        // Rocks
        new TargetEntry("rock_stone",     "Stone",     "Rock"),
        new TargetEntry("rock_limestone", "Limestone", "Rock"),
        new TargetEntry("rock_shale",     "Shale",     "Rock"),
        new TargetEntry("rock_basalt",    "Basalt",    "Rock"),
        new TargetEntry("rock_sandstone", "Sandstone", "Rock"),
        new TargetEntry("rock_granite",   "Granite",   "Rock"),
        new TargetEntry("rock_calcite",   "Calcite",   "Rock"),
        new TargetEntry("rock_marble",    "Marble",    "Rock"),
        // Ores
        new TargetEntry("ore_copper_stone", "Copper Ore",  "Ore"),
        new TargetEntry("ore_iron_stone",   "Iron Ore",    "Ore"),
        new TargetEntry("ore_silver_stone", "Silver Ore",  "Ore"),
        new TargetEntry("ore_gold_stone",   "Gold Ore",    "Ore"),
        new TargetEntry("ore_ruby_stone",   "Ruby Ore",    "Ore"),
        // Wood
        new TargetEntry("wood_oak_trunk",    "Oak Log",    "Wood"),
        new TargetEntry("wood_birch_trunk",  "Birch Log",  "Wood"),
        new TargetEntry("wood_fir_trunk",    "Fir Log",    "Wood"),
        new TargetEntry("wood_maple_trunk",  "Maple Log",  "Wood"),
        new TargetEntry("wood_cedar_trunk",  "Cedar Log",  "Wood"),
        new TargetEntry("wood_ash_trunk",    "Ash Log",    "Wood"),
        new TargetEntry("wood_beech_trunk",  "Beech Log",  "Wood"),
        new TargetEntry("wood_willow_trunk", "Willow Log", "Wood"),
        new TargetEntry("wood_palm_trunk",   "Palm Log",   "Wood"),
        // Soil
        new TargetEntry("soil_dirt",   "Dirt",  "Soil"),
        new TargetEntry("soil_gravel", "Gravel","Soil"),
        new TargetEntry("soil_sand",   "Sand",  "Soil")
    );

    // ── PLACE targets ─────────────────────────────────────────────────────────

    public static final List<TargetEntry> PLACE = List.of(
        // Seeds
        new TargetEntry("plant_seeds_wheat",       "Wheat Seeds",       "Seeds"),
        new TargetEntry("plant_seeds_corn",        "Corn Seeds",        "Seeds"),
        new TargetEntry("plant_seeds_cauliflower", "Cauliflower Seeds", "Seeds"),
        new TargetEntry("plant_seeds_berry",       "Berry Seeds",       "Seeds"),
        new TargetEntry("plant_seeds_sunflower",   "Sunflower Seeds",   "Seeds"),
        new TargetEntry("plant_seeds_carrot",      "Carrot Seeds",      "Seeds"),
        new TargetEntry("plant_seeds_aubergine",   "Aubergine Seeds",   "Seeds"),
        new TargetEntry("plant_seeds_chilli",      "Chilli Seeds",      "Seeds"),
        new TargetEntry("plant_seeds_pumpkin",     "Pumpkin Seeds",     "Seeds"),
        // Soil
        new TargetEntry("soil_dirt",   "Dirt",   "Soil"),
        new TargetEntry("soil_gravel", "Gravel", "Soil"),
        new TargetEntry("soil_sand",   "Sand",   "Soil"),
        // Rocks
        new TargetEntry("rock_stone",     "Stone",     "Rock"),
        new TargetEntry("rock_limestone", "Limestone", "Rock"),
        new TargetEntry("rock_shale",     "Shale",     "Rock"),
        new TargetEntry("rock_basalt",    "Basalt",    "Rock"),
        new TargetEntry("rock_sandstone", "Sandstone", "Rock"),
        new TargetEntry("rock_granite",   "Granite",   "Rock"),
        new TargetEntry("rock_calcite",   "Calcite",   "Rock"),
        new TargetEntry("rock_marble",    "Marble",    "Rock")
    );

    // ── KILL targets ──────────────────────────────────────────────────────────

    public static final List<TargetEntry> KILL = List.of(
        // Animals
        new TargetEntry("boar",         "Boar",          "Animal"),
        new TargetEntry("wolf",         "Wolf",          "Animal"),
        new TargetEntry("bear_grizzly", "Grizzly Bear",  "Animal"),
        new TargetEntry("toad_rhino",   "Rhino Toad",    "Animal"),
        new TargetEntry("deer",         "Deer",          "Animal"),
        new TargetEntry("rabbit",       "Rabbit",        "Animal"),
        // Monsters
        new TargetEntry("goblin",      "Goblin",      "Monster"),
        new TargetEntry("cave_spider", "Cave Spider", "Monster"),
        new TargetEntry("klops",       "Klops",       "Monster"),
        new TargetEntry("trork",       "Trork",       "Monster"),
        new TargetEntry("scorpion",    "Scorpion",    "Monster"),
        new TargetEntry("skeleton",    "Skeleton",    "Monster"),
        new TargetEntry("zombie",      "Zombie",      "Monster")
    );

    // ── CRAFT targets ─────────────────────────────────────────────────────────

    public static final List<TargetEntry> CRAFT = List.of(
        // Weapons / tools (common recipe IDs — adjust to match your server's recipe registry)
        new TargetEntry("pickaxe_stone", "Stone Pickaxe", "Tool"),
        new TargetEntry("pickaxe_iron",  "Iron Pickaxe",  "Tool"),
        new TargetEntry("axe_stone",     "Stone Axe",     "Tool"),
        new TargetEntry("axe_iron",      "Iron Axe",      "Tool"),
        new TargetEntry("sword_stone",   "Stone Sword",   "Weapon"),
        new TargetEntry("sword_iron",    "Iron Sword",    "Weapon"),
        new TargetEntry("bow",           "Bow",           "Weapon"),
        new TargetEntry("torch",         "Torch",         "Block"),
        new TargetEntry("chest",         "Chest",         "Block"),
        new TargetEntry("furnace",       "Furnace",       "Block")
    );

    // ── FISH targets ──────────────────────────────────────────────────────────

    public static final List<TargetEntry> FISH = List.of(
        new TargetEntry("fish_salmon", "Salmon",  "Fish"),
        new TargetEntry("fish_trout",  "Trout",   "Fish"),
        new TargetEntry("fish_bass",   "Bass",    "Fish"),
        new TargetEntry("fish_carp",   "Carp",    "Fish"),
        new TargetEntry("fish_pike",   "Pike",    "Fish")
    );

    // ── Lookup ────────────────────────────────────────────────────────────────

    public static List<TargetEntry> forAction(QuestAction action) {
        return switch (action) {
            case BREAK -> BREAK;
            case PLACE -> PLACE;
            case KILL  -> KILL;
            case CRAFT -> CRAFT;
            case FISH  -> FISH;
        };
    }

    /** Human-readable label for an action type (used in GUI headers). */
    public static String actionLabel(QuestAction action) {
        return switch (action) {
            case BREAK -> "Break Block";
            case PLACE -> "Place Block";
            case KILL  -> "Kill Entity";
            case CRAFT -> "Craft Item";
            case FISH  -> "Catch Fish";
        };
    }
}
