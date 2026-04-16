package com.doge.quests.challenge;

import com.doge.quests.model.QuestAction;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
import com.hypixel.hytale.logger.HytaleLogger;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Loads challenge categories from YAML files in the {@code challenges/} data directory.
 *
 * <p>File format:
 * <pre>
 * category:
 *   id: mining
 *   name: "Mining"
 *
 * challenges:
 *   - id: first_stone
 *     name: "Rock Solid"
 *     name-color: "#55AAFF"
 *     description: "Break your first stone block."
 *     objectives:
 *       - action: break
 *         target: rock_stone
 *         amount: 1
 *     rewards:
 *       - command: "eco give 100 %player%"
 *         display: "100$"
 * </pre>
 *
 * <p>The full challenge ID is {@code <categoryId>_<localId>}, e.g. {@code mining_first_stone}.
 */
public class ChallengeConfigLoader {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");

    private final Path challengesDir;

    public ChallengeConfigLoader(Path dataDirectory) {
        this.challengesDir = dataDirectory.resolve("challenges");
    }

    public List<ChallengeCategory> loadCategories() {
        if (!Files.exists(challengesDir)) {
            try { Files.createDirectories(challengesDir); } catch (IOException ignored) {}
            return Collections.emptyList();
        }

        List<ChallengeCategory> categories = new ArrayList<>();
        try (Stream<Path> files = Files.list(challengesDir)) {
            files.filter(p -> p.getFileName().toString().endsWith(".yml"))
                 .sorted()
                 .forEach(path -> {
                     ChallengeCategory cat = loadCategory(path);
                     if (cat != null) categories.add(cat);
                 });
        } catch (IOException e) {
            LOGGER.at(Level.SEVERE).log("DogeQuests: Failed to list challenge files: " + e.getMessage());
        }

        LOGGER.at(Level.INFO).log("DogeQuests: Loaded " + categories.size() + " challenge category/categories.");
        return categories;
    }

    @SuppressWarnings("unchecked")
    private ChallengeCategory loadCategory(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            Map<String, Object> root = new Yaml().load(in);
            if (root == null || !root.containsKey("category")) return null;

            Map<String, Object> catMap = (Map<String, Object>) root.get("category");
            String catId   = (String) catMap.get("id");
            String catName = (String) catMap.getOrDefault("name", catId);
            if (catId == null || catId.isBlank()) return null;

            List<Map<String, Object>> rawChallenges = (List<Map<String, Object>>) root.get("challenges");
            if (rawChallenges == null || rawChallenges.isEmpty()) return null;

            List<Challenge> challenges = new ArrayList<>();
            for (Map<String, Object> cm : rawChallenges) {
                Challenge c = parseChallenge(catId, cm);
                if (c != null) challenges.add(c);
            }

            if (challenges.isEmpty()) return null;
            return new ChallengeCategory(catId, catName, challenges);
        } catch (Exception e) {
            LOGGER.at(Level.SEVERE).log(
                "DogeQuests: Failed to load challenge file " + file.getFileName() + ": " + e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private Challenge parseChallenge(String catId, Map<String, Object> cm) {
        String localId = (String) cm.get("id");
        if (localId == null || localId.isBlank()) return null;
        String fullId  = catId + "_" + localId;
        String name    = (String) cm.getOrDefault("name", localId);
        String color   = (String) cm.getOrDefault("name-color", "#FFAA00");
        String desc    = (String) cm.getOrDefault("description", "");

        List<QuestObjective> objectives = parseObjectives((List<Map<String, Object>>) cm.get("objectives"));
        List<QuestReward>    rewards    = parseRewards((List<?>) cm.get("rewards"));

        return new Challenge(fullId, name, color, desc, objectives, rewards);
    }

    @SuppressWarnings("unchecked")
    private List<QuestObjective> parseObjectives(List<Map<String, Object>> raw) {
        List<QuestObjective> list = new ArrayList<>();
        if (raw == null) return list;
        for (int i = 0; i < raw.size(); i++) {
            Map<String, Object> o = raw.get(i);
            String action = (String) o.get("action");
            String target = (String) o.get("target");
            int amount    = ((Number) o.getOrDefault("amount", 1)).intValue();
            if (action == null || target == null) continue;
            try {
                list.add(new QuestObjective(String.valueOf(i), QuestAction.fromString(action), target, amount));
            } catch (Exception ignored) {}
        }
        return list;
    }

    private List<QuestReward> parseRewards(List<?> raw) {
        List<QuestReward> list = new ArrayList<>();
        if (raw == null) return list;
        for (Object entry : raw) {
            if (entry instanceof Map<?, ?> map) {
                String command = (String) map.get("command");
                String display = (String) map.get("display");
                if (command != null) list.add(new QuestReward(command, display));
            }
        }
        return list;
    }
}
