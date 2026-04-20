package com.doge.quests.challenge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.hypixel.hytale.logger.HytaleLogger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class ChallengeTokenStore {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Map<UUID, Long> balances = new ConcurrentHashMap<>();
    private final Path dataDir;

    public ChallengeTokenStore(Path dataDir) {
        this.dataDir = dataDir;
    }

    public long get(UUID player) {
        return balances.getOrDefault(player, 0L);
    }

    public void give(UUID player, long amount) {
        balances.merge(player, amount, Long::sum);
    }

    public void set(UUID player, long amount) {
        balances.put(player, Math.max(0, amount));
    }

    public void load() {
        Path file = dataDir.resolve("challenge_tokens.json");
        if (!Files.exists(file)) return;
        try (Reader reader = Files.newBufferedReader(file)) {
            Map<String, Long> raw = GSON.fromJson(reader, new TypeToken<Map<String, Long>>() {}.getType());
            if (raw != null) {
                raw.forEach((k, v) -> {
                    try { balances.put(UUID.fromString(k), v); }
                    catch (IllegalArgumentException ignored) {}
                });
            }
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to load challenge_tokens.json: " + e.getMessage());
        }
    }

    public void save() {
        Map<String, Long> flat = new HashMap<>();
        balances.forEach((uuid, amount) -> flat.put(uuid.toString(), amount));
        Path file = dataDir.resolve("challenge_tokens.json");
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(flat, writer);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to save challenge_tokens.json: " + e.getMessage());
        }
    }
}
