package com.doge.quests.progress;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.hypixel.hytale.logger.HytaleLogger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Tracks which quests each player has accepted.
 * Persisted to {@code accepted_quests.json}.
 */
public class QuestAcceptStore {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // playerUUID -> set of accepted quest IDs
    private final Map<UUID, Set<String>> acceptedQuests = new ConcurrentHashMap<>();
    private final Path dataDir;

    private Consumer<UUID> onAcceptCallback;

    public QuestAcceptStore(Path dataDir) {
        this.dataDir = dataDir;
    }

    public boolean hasAccepted(UUID player, String questId) {
        Set<String> quests = acceptedQuests.get(player);
        return quests != null && quests.contains(questId);
    }

    public void setOnAcceptCallback(Consumer<UUID> callback) {
        this.onAcceptCallback = callback;
    }

    public void accept(UUID player, String questId) {
        acceptedQuests.computeIfAbsent(player, k -> ConcurrentHashMap.newKeySet()).add(questId);
        CompletableFuture.runAsync(this::save);
        if (onAcceptCallback != null) onAcceptCallback.accept(player);
    }

    /** Returns the set of quest IDs this player has accepted. Never null. */
    public Set<String> getAcceptedQuestIds(UUID player) {
        Set<String> quests = acceptedQuests.get(player);
        return quests != null ? quests : Set.of();
    }

    /** Removes the player's acceptance record for one quest. */
    public void resetPlayer(UUID player, String questId) {
        Set<String> quests = acceptedQuests.get(player);
        if (quests != null) quests.remove(questId);
    }

    /** Removes all quest acceptance records for the player. */
    public void resetPlayerAll(UUID player) {
        acceptedQuests.remove(player);
    }

    /** Removes every player's acceptance record for one quest (used on rotation). */
    public void resetQuest(String questId) {
        acceptedQuests.values().forEach(quests -> quests.remove(questId));
    }

    @SuppressWarnings("unchecked")
    public void load() {
        Path file = dataDir.resolve("accepted_quests.json");
        if (!Files.exists(file)) return;
        try (Reader reader = Files.newBufferedReader(file)) {
            Map<?, ?> raw = GSON.fromJson(reader, new TypeToken<Map<UUID, Set<String>>>() {}.getType());
            if (raw != null) {
                ((Map<UUID, Set<String>>) raw).forEach((player, quests) -> {
                    Set<String> set = ConcurrentHashMap.newKeySet();
                    set.addAll(quests);
                    acceptedQuests.put(player, set);
                });
            }
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to load accepted_quests.json: " + e.getMessage());
        }
    }

    public void save() {
        Path file = dataDir.resolve("accepted_quests.json");
        Map<UUID, Set<String>> plain = new java.util.HashMap<>();
        acceptedQuests.forEach((player, quests) -> plain.put(player, new HashSet<>(quests)));
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(plain, writer);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to save accepted_quests.json: " + e.getMessage());
        }
    }
}
