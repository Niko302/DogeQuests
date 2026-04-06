package com.doge.quests.config;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestAction;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
import com.doge.quests.model.QuestType;
import com.hypixel.hytale.logger.HytaleLogger;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Loads quest definitions from YAML files in the quests/ data directory.
 *
 * <pre>
 * quest:
 *   id: miner
 *   name: "The Miner's Task"
 *   name-color: "#FFAA00"
 *   type: INDIVIDUAL
 *   participation-min: 100
 *   objectives:
 *     - action: break
 *       target: rock_stone
 *       amount: 10
 * rewards:
 *   - command: "give %player% ore_copper_basalt --quantity=5"
 *     display: "5x Copper Ore"
 * </pre>
 */
public class QuestConfigLoader {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");
    private static final Yaml YAML = new Yaml();

    private final Path questsDir;

    public QuestConfigLoader(Path dataDirectory) {
        this.questsDir = dataDirectory.resolve("quests");
    }

    /** Loads all .yml files from the quests/ directory. */
    public List<Quest> loadAll() {
        if (!Files.exists(questsDir)) {
            try {
                Files.createDirectories(questsDir);
                copyDefaultConfigs();
            } catch (IOException e) {
                LOGGER.at(Level.SEVERE).log("DogeQuests: Failed to create quests directory: " + e.getMessage());
                return Collections.emptyList();
            }
        }

        List<Quest> quests = new ArrayList<>();
        try (Stream<Path> files = Files.list(questsDir)) {
            files.filter(p -> p.getFileName().toString().endsWith(".yml"))
                 .forEach(p -> {
                     Quest q = loadFile(p);
                     if (q != null) quests.add(q);
                 });
        } catch (IOException e) {
            LOGGER.at(Level.SEVERE).log("DogeQuests: Failed to list quest files: " + e.getMessage());
        }
        LOGGER.at(Level.INFO).log("DogeQuests: Loaded " + quests.size() + " quest(s).");
        return quests;
    }

    @SuppressWarnings("unchecked")
    private Quest loadFile(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            Map<String, Object> root = YAML.load(in);
            if (root == null) return null;

            String npcId = (String) root.get("npc");

            Map<String, Object> questMap = (Map<String, Object>) root.get("quest");
            if (questMap == null) {
                LOGGER.at(Level.WARNING).log("DogeQuests: " + file.getFileName() + " has no 'quest' section, skipping.");
                return null;
            }

            String id = (String) questMap.get("id");
            String displayName = (String) questMap.get("name");
            String nameColor = (String) questMap.get("name-color");
            String npcName = (String) questMap.get("npc-name");
            String description = (String) questMap.get("description");
            String typeStr = (String) questMap.getOrDefault("type", "INDIVIDUAL");
            QuestType type = QuestType.valueOf(typeStr.toUpperCase());
            int participationMin = (int) questMap.getOrDefault("participation-min", 0);

            List<QuestObjective> objectives = new ArrayList<>();
            List<Map<String, Object>> rawObjectives = (List<Map<String, Object>>) questMap.get("objectives");
            if (rawObjectives != null) {
                for (int i = 0; i < rawObjectives.size(); i++) {
                    Map<String, Object> obj = rawObjectives.get(i);
                    String action = (String) obj.get("action");
                    String target = (String) obj.get("target");
                    int amount = (int) obj.getOrDefault("amount", 1);
                    objectives.add(new QuestObjective(
                        String.valueOf(i),
                        QuestAction.fromString(action),
                        target,
                        amount
                    ));
                }
            }

            List<QuestReward> rewards = new ArrayList<>();
            List<?> rawRewards = (List<?>) root.get("rewards");
            if (rawRewards != null) {
                for (Object entry : rawRewards) {
                    if (entry instanceof Map<?, ?> map) {
                        // New format: { command: "...", display: "..." }
                        String command = (String) map.get("command");
                        String display = (String) map.get("display");
                        if (command != null) {
                            rewards.add(new QuestReward(command, display));
                        }
                    } else if (entry instanceof String str) {
                        // Legacy format: plain string command
                        rewards.add(new QuestReward(str, null));
                    }
                }
            }

            return new Quest(id, displayName, nameColor, npcName, description, type, npcId, objectives, participationMin, rewards);
        } catch (Exception e) {
            LOGGER.at(Level.SEVERE).log("DogeQuests: Failed to load " + file.getFileName() + ": " + e.getMessage());
            return null;
        }
    }

    /** Copies the bundled default quest files on first boot. */
    private void copyDefaultConfigs() {
        String[] defaults = {"miner.yml", "farmer.yml", "woodcutter.yml", "builder.yml", "hunter.yml", "shared_cause.yml"};
        for (String name : defaults) {
            try (InputStream in = getClass().getResourceAsStream("/quests/" + name)) {
                if (in != null) {
                    Files.copy(in, questsDir.resolve(name));
                    LOGGER.at(Level.INFO).log("DogeQuests: Created default quest: " + name);
                }
            } catch (IOException e) {
                LOGGER.at(Level.WARNING).log("DogeQuests: Could not copy default quest file " + name + ": " + e.getMessage());
            }
        }
    }
}
