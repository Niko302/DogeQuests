package com.doge.quests.config;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestAction;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
import com.doge.quests.model.QuestType;
import com.doge.quests.rotation.QuestRotationGroup;
import com.hypixel.hytale.logger.HytaleLogger;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Loads quest definitions from YAML files in the quests/ data directory.
 *
 * <p>Two file formats are supported:
 *
 * <p><b>Rotation format</b> (preferred) — used for NPC groups with cycling quests:
 * <pre>
 * rotation:
 *   base-id: farmer
 *   npc-name: "Farmer Jane"
 *   weekly: false
 * quests:
 *   - name: "Wheat Planting Season"
 *     name-color: "#AAFFAA"
 *     description: "..."
 *     type: INDIVIDUAL
 *     objectives:
 *       - action: place
 *         target: plant_seeds_wheat
 *         amount: 15
 *     rewards:
 *       - command: "eco give 10 %player%"
 *         display: "10 coins"
 * </pre>
 *
 * <p><b>Legacy format</b> — single quest per file, no rotation:
 * <pre>
 * quest:
 *   id: miner
 *   name: "The Miner's Task"
 *   ...
 * rewards:
 *   - command: "..."
 * </pre>
 */
public class QuestConfigLoader {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");

    /** Default rotation files shipped with the mod. */
    private static final String[] DEFAULT_ROTATION_FILES =
        {"farmer.yml", "miner.yml", "logger.yml", "builder.yml", "hunter.yml", "shared_cause.yml"};

    /** Legacy file that was replaced by logger.yml. */
    private static final String LEGACY_WOODCUTTER = "woodcutter.yml";

    private final Path questsDir;

    public QuestConfigLoader(Path dataDirectory) {
        this.questsDir = dataDirectory.resolve("quests");
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Loads all rotation-format files ({@code rotation:} key) as {@link QuestRotationGroup}s.
     * Also handles first-boot defaults and migrates legacy files.
     */
    public List<QuestRotationGroup> loadGroups() {
        ensureQuestsDir();
        migrateDefaults();

        List<QuestRotationGroup> groups = new ArrayList<>();
        forEachYaml(path -> {
            Map<String, Object> root = parseYaml(path);
            if (root != null && root.containsKey("rotation")) {
                QuestRotationGroup group = loadRotationGroup(path, root);
                if (group != null) groups.add(group);
            }
        });

        LOGGER.at(Level.INFO).log("DogeQuests: Loaded " + groups.size() + " rotation group(s).");
        return groups;
    }

    /**
     * Loads all legacy-format files ({@code quest:} key) as plain {@link Quest}s.
     * Returns an empty list if no legacy files are present.
     */
    public List<Quest> loadSingles() {
        if (!Files.exists(questsDir)) return Collections.emptyList();

        List<Quest> quests = new ArrayList<>();
        forEachYaml(path -> {
            Map<String, Object> root = parseYaml(path);
            if (root != null && root.containsKey("quest") && !root.containsKey("rotation")) {
                Quest q = loadSingleQuest(path, root);
                if (q != null) quests.add(q);
            }
        });

        if (!quests.isEmpty()) {
            LOGGER.at(Level.INFO).log("DogeQuests: Loaded " + quests.size() + " legacy single quest(s).");
        }
        return quests;
    }

    // ── Initialisation helpers ────────────────────────────────────────────────

    private void ensureQuestsDir() {
        if (!Files.exists(questsDir)) {
            try {
                Files.createDirectories(questsDir);
            } catch (IOException e) {
                LOGGER.at(Level.SEVERE).log("DogeQuests: Failed to create quests directory: " + e.getMessage());
                return;
            }
            copyAllDefaults();
        }
    }

    /**
     * Migrates old-format default files to the new rotation format.
     * Deletes the obsolete woodcutter.yml, and replaces any legacy default
     * file (one with a {@code quest:} key instead of {@code rotation:}) with the
     * bundled rotation version.
     */
    private void migrateDefaults() {
        // Remove old woodcutter.yml — it is superseded by logger.yml
        Path oldLogger = questsDir.resolve(LEGACY_WOODCUTTER);
        if (Files.exists(oldLogger)) {
            try {
                Files.delete(oldLogger);
                LOGGER.at(Level.INFO).log("DogeQuests: Removed legacy woodcutter.yml (replaced by logger.yml).");
            } catch (IOException e) {
                LOGGER.at(Level.WARNING).log("DogeQuests: Could not delete woodcutter.yml: " + e.getMessage());
            }
        }

        // For each bundled default: if the on-disk file is still in legacy format, overwrite it
        for (String name : DEFAULT_ROTATION_FILES) {
            Path file = questsDir.resolve(name);
            if (!Files.exists(file)) {
                copyDefault(name);
                continue;
            }
            Map<String, Object> root = parseYaml(file);
            if (root != null && root.containsKey("quest") && !root.containsKey("rotation")) {
                LOGGER.at(Level.INFO).log("DogeQuests: Migrating legacy quest file: " + name);
                copyDefaultOverwrite(name);
            }
        }
    }

    private void copyAllDefaults() {
        for (String name : DEFAULT_ROTATION_FILES) {
            copyDefault(name);
        }
    }

    private void copyDefault(String name) {
        try (InputStream in = getClass().getResourceAsStream("/quests/" + name)) {
            if (in != null) {
                Files.copy(in, questsDir.resolve(name));
                LOGGER.at(Level.INFO).log("DogeQuests: Created default quest: " + name);
            }
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Could not copy default quest file " + name + ": " + e.getMessage());
        }
    }

    private void copyDefaultOverwrite(String name) {
        try (InputStream in = getClass().getResourceAsStream("/quests/" + name)) {
            if (in != null) {
                Files.copy(in, questsDir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                LOGGER.at(Level.INFO).log("DogeQuests: Updated quest file: " + name);
            }
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Could not update quest file " + name + ": " + e.getMessage());
        }
    }

    // ── Parsing ───────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private QuestRotationGroup loadRotationGroup(Path file, Map<String, Object> root) {
        try {
            Map<String, Object> rotMap = (Map<String, Object>) root.get("rotation");
            String baseId  = (String) rotMap.get("base-id");
            String npcName = (String) rotMap.getOrDefault("npc-name", baseId);
            boolean weekly = Boolean.TRUE.equals(rotMap.get("weekly"));

            List<Map<String, Object>> rawQuests = (List<Map<String, Object>>) root.get("quests");
            if (rawQuests == null || rawQuests.isEmpty()) {
                LOGGER.at(Level.WARNING).log("DogeQuests: " + file.getFileName() + " has no quests entries, skipping.");
                return null;
            }

            List<Quest> variants = new ArrayList<>();
            for (Map<String, Object> qMap : rawQuests) {
                Quest q = parseQuestEntry(baseId, npcName, qMap);
                if (q != null) variants.add(q);
            }

            if (variants.isEmpty()) return null;
            return new QuestRotationGroup(baseId, weekly, variants);
        } catch (Exception e) {
            LOGGER.at(Level.SEVERE).log("DogeQuests: Failed to load rotation group from " + file.getFileName() + ": " + e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private Quest parseQuestEntry(String id, String npcName, Map<String, Object> qMap) {
        String name       = (String) qMap.get("name");
        String nameColor  = (String) qMap.getOrDefault("name-color", "#FFAA00");
        String description= (String) qMap.getOrDefault("description", "");
        String typeStr    = (String) qMap.getOrDefault("type", "INDIVIDUAL");
        QuestType type    = QuestType.valueOf(typeStr.toUpperCase());
        int participationMin = (int) qMap.getOrDefault("participation-min", 0);

        List<QuestObjective> objectives = parseObjectives(
            (List<Map<String, Object>>) qMap.get("objectives"));
        List<QuestReward> rewards = parseRewards((List<?>) qMap.get("rewards"));

        return new Quest(id, name, nameColor, npcName, description, type, null, objectives, participationMin, rewards);
    }

    @SuppressWarnings("unchecked")
    private Quest loadSingleQuest(Path file, Map<String, Object> root) {
        try {
            String npcId = (String) root.get("npc");

            Map<String, Object> questMap = (Map<String, Object>) root.get("quest");
            if (questMap == null) return null;

            String id            = (String) questMap.get("id");
            String displayName   = (String) questMap.get("name");
            String nameColor     = (String) questMap.get("name-color");
            String npcName       = (String) questMap.get("npc-name");
            String description   = (String) questMap.get("description");
            String typeStr       = (String) questMap.getOrDefault("type", "INDIVIDUAL");
            QuestType type       = QuestType.valueOf(typeStr.toUpperCase());
            int participationMin = (int) questMap.getOrDefault("participation-min", 0);

            List<QuestObjective> objectives = parseObjectives(
                (List<Map<String, Object>>) questMap.get("objectives"));
            List<QuestReward> rewards = parseRewards((List<?>) root.get("rewards"));

            return new Quest(id, displayName, nameColor, npcName, description, type, npcId, objectives, participationMin, rewards);
        } catch (Exception e) {
            LOGGER.at(Level.SEVERE).log("DogeQuests: Failed to load " + file.getFileName() + ": " + e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private List<QuestObjective> parseObjectives(List<Map<String, Object>> rawObjectives) {
        List<QuestObjective> objectives = new ArrayList<>();
        if (rawObjectives == null) return objectives;
        for (int i = 0; i < rawObjectives.size(); i++) {
            Map<String, Object> obj = rawObjectives.get(i);
            String action = (String) obj.get("action");
            String target = (String) obj.get("target");
            int amount    = (int) obj.getOrDefault("amount", 1);
            String icon   = obj.containsKey("icon") ? String.valueOf(obj.get("icon")) : "";

            // Anti-abuse: supports both shorthand (anti-abuse: true) and
            // map form (anti-abuse: {natural-blocks: true, age: 0})
            boolean naturalBlocksCheck = true; // default on; explicit false overrides
            int naturalBlocksAge = 0;
            Object antiAbuse = obj.get("anti-abuse");
            if (antiAbuse instanceof Boolean b) {
                naturalBlocksCheck = b;
            } else if (antiAbuse instanceof Map<?, ?> abMap) {
                Object nb = abMap.get("natural-blocks");
                if (nb instanceof Boolean b) naturalBlocksCheck = b;
                Object age = abMap.get("age");
                if (age instanceof Number n) naturalBlocksAge = n.intValue();
            }

            objectives.add(new QuestObjective(
                String.valueOf(i), QuestAction.fromString(action), target, amount,
                icon, naturalBlocksCheck, naturalBlocksAge));
        }
        return objectives;
    }

    private List<QuestReward> parseRewards(List<?> rawRewards) {
        List<QuestReward> rewards = new ArrayList<>();
        if (rawRewards == null) return rewards;
        for (Object entry : rawRewards) {
            if (entry instanceof Map<?, ?> map) {
                String command = (String) map.get("command");
                String display = (String) map.get("display");
                if (command != null) rewards.add(new QuestReward(command, display));
            } else if (entry instanceof String str) {
                rewards.add(new QuestReward(str, null));
            }
        }
        return rewards;
    }

    // ── Utilities ─────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseYaml(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return new Yaml().load(in);
        } catch (Exception e) {
            LOGGER.at(Level.SEVERE).log("DogeQuests: Failed to parse " + file.getFileName() + ": " + e.getMessage());
            return null;
        }
    }

    private void forEachYaml(java.util.function.Consumer<Path> action) {
        try (Stream<Path> files = Files.list(questsDir)) {
            files.filter(p -> p.getFileName().toString().endsWith(".yml"))
                 .forEach(action);
        } catch (IOException e) {
            LOGGER.at(Level.SEVERE).log("DogeQuests: Failed to list quest files: " + e.getMessage());
        }
    }
}
