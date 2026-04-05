package com.doge.quests.npc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.hypixel.hytale.logger.HytaleLogger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;

/**
 * Persists the citizen ID → quest ID mapping to {@code npc_links.json}.
 *
 * <p>One citizen can be linked to one quest. A quest can have multiple citizens linked to it.
 */
public class NpcLinkStore {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {}.getType();
    private static final String FILE_NAME = "npc_links.json";

    /** citizenId → questId */
    private final Map<String, String> links = new HashMap<>();
    private final Path file;

    public NpcLinkStore(Path dataDir) {
        this.file = dataDir.resolve(FILE_NAME);
    }

    public void load() {
        if (!Files.exists(file)) return;
        try (Reader reader = Files.newBufferedReader(file)) {
            Map<String, String> loaded = GSON.fromJson(reader, MAP_TYPE);
            if (loaded != null) {
                links.clear();
                links.putAll(loaded);
            }
            LOGGER.at(Level.INFO).log("DogeQuests: Loaded " + links.size() + " NPC link(s).");
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to load npc_links.json: " + e.getMessage());
        }
    }

    public void save() {
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(links, writer);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to save npc_links.json: " + e.getMessage());
        }
    }

    /** Links a citizen to a quest and persists immediately. */
    public void link(String citizenId, String questId) {
        links.put(citizenId, questId);
        save();
    }

    /** Removes a specific citizen link and persists immediately. */
    public void unlink(String citizenId) {
        links.remove(citizenId);
        save();
    }

    /** Removes all citizens linked to the given quest and persists immediately. */
    public void unlinkAllForQuest(String questId) {
        links.entrySet().removeIf(e -> e.getValue().equals(questId));
        save();
    }

    /** Returns the quest ID linked to this citizen, or {@code null} if none. */
    public String getQuestId(String citizenId) {
        return links.get(citizenId);
    }

    public boolean isLinked(String citizenId) {
        return links.containsKey(citizenId);
    }

    public Map<String, String> getAll() {
        return Map.copyOf(links);
    }
}
