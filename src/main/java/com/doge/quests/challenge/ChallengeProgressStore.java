package com.doge.quests.challenge;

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
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

public class ChallengeProgressStore {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // playerUUID -> challengeId -> objectiveId -> count
    private final Map<UUID, Map<String, Map<String, AtomicInteger>>> progress = new ConcurrentHashMap<>();
    // challengeId -> set of players who claimed
    private final Map<String, Set<UUID>> claimed = new ConcurrentHashMap<>();

    // Leaderboard counters — keyed by UUID
    private final Map<UUID, AtomicInteger> allTimeCompleted  = new ConcurrentHashMap<>();
    private final Map<UUID, AtomicInteger> monthlyCompleted  = new ConcurrentHashMap<>();
    private final Map<UUID, String>        playerNames       = new ConcurrentHashMap<>();

    private final Path dataDir;

    public ChallengeProgressStore(Path dataDir) {
        this.dataDir = dataDir;
    }

    // ── Increment ─────────────────────────────────────────────────────────────

    public void increment(UUID player, String challengeId, String objectiveId) {
        progress
            .computeIfAbsent(player, k -> new ConcurrentHashMap<>())
            .computeIfAbsent(challengeId, k -> new ConcurrentHashMap<>())
            .computeIfAbsent(objectiveId, k -> new AtomicInteger(0))
            .incrementAndGet();
    }

    // ── Getters ───────────────────────────────────────────────────────────────

    public int get(UUID player, String challengeId, String objectiveId) {
        Map<String, Map<String, AtomicInteger>> byChallenge = progress.get(player);
        if (byChallenge == null) return 0;
        Map<String, AtomicInteger> byObj = byChallenge.get(challengeId);
        if (byObj == null) return 0;
        AtomicInteger val = byObj.get(objectiveId);
        return val == null ? 0 : val.get();
    }

    public boolean isComplete(Challenge challenge, UUID player) {
        List<com.doge.quests.model.QuestObjective> objs = challenge.getObjectives();
        if (objs.isEmpty()) return false;
        for (var obj : objs) {
            if (get(player, challenge.getId(), obj.getId()) < obj.getAmount()) return false;
        }
        return true;
    }

    public boolean hasClaimed(String challengeId, UUID player) {
        Set<UUID> c = claimed.get(challengeId);
        return c != null && c.contains(player);
    }

    public void markClaimed(String challengeId, UUID player) {
        claimed.computeIfAbsent(challengeId, k -> ConcurrentHashMap.newKeySet()).add(player);
        allTimeCompleted.computeIfAbsent(player, k -> new AtomicInteger(0)).incrementAndGet();
        monthlyCompleted.computeIfAbsent(player, k -> new AtomicInteger(0)).incrementAndGet();
    }

    public void recordPlayerName(UUID player, String name) {
        playerNames.put(player, name);
    }

    public void resetMonthlyLeaderboard() {
        monthlyCompleted.clear();
    }

    public List<LeaderboardEntry> getLeaderboardAllTime() {
        return buildLeaderboard(allTimeCompleted);
    }

    public List<LeaderboardEntry> getLeaderboardMonthly() {
        return buildLeaderboard(monthlyCompleted);
    }

    private List<LeaderboardEntry> buildLeaderboard(Map<UUID, AtomicInteger> counts) {
        List<LeaderboardEntry> entries = new ArrayList<>();
        counts.forEach((uuid, count) -> {
            if (count.get() > 0) {
                String name = playerNames.getOrDefault(uuid, uuid.toString().substring(0, 8) + "…");
                entries.add(new LeaderboardEntry(uuid, name, count.get()));
            }
        });
        entries.sort(java.util.Comparator.comparingInt(LeaderboardEntry::completedCount).reversed());
        return entries;
    }

    public record LeaderboardEntry(UUID uuid, String name, int completedCount) {}

    public void resetPlayer(UUID player, String challengeId) {
        Map<String, Map<String, AtomicInteger>> byChallenge = progress.get(player);
        if (byChallenge != null) byChallenge.remove(challengeId);
        Set<UUID> c = claimed.get(challengeId);
        if (c != null) c.remove(player);
    }

    public void resetPlayerAll(UUID player) {
        progress.remove(player);
        claimed.values().forEach(set -> set.remove(player));
    }

    // ── Persistence ───────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    public void load() {
        Map<?, ?> raw;

        raw = readJson("progress_challenges.json",
            new TypeToken<Map<String, Map<String, Map<String, Integer>>>>() {}.getType());
        if (raw != null) {
            ((Map<String, Map<String, Map<String, Integer>>>) raw).forEach((playerStr, challenges) -> {
                try {
                    UUID player = UUID.fromString(playerStr);
                    challenges.forEach((challengeId, objs) ->
                        objs.forEach((objId, count) ->
                            progress
                                .computeIfAbsent(player, k -> new ConcurrentHashMap<>())
                                .computeIfAbsent(challengeId, k -> new ConcurrentHashMap<>())
                                .put(objId, new AtomicInteger(count))));
                } catch (IllegalArgumentException ignored) {}
            });
        }

        raw = readJson("claimed_challenges.json",
            new TypeToken<Map<String, Set<String>>>() {}.getType());
        if (raw != null) {
            ((Map<String, Set<String>>) raw).forEach((challengeId, playerStrs) -> {
                Set<UUID> uuids = ConcurrentHashMap.newKeySet();
                for (String s : playerStrs) {
                    try { uuids.add(UUID.fromString(s)); } catch (IllegalArgumentException ignored) {}
                }
                claimed.put(challengeId, uuids);
            });
        }

        raw = readJson("challenges_leaderboard_alltime.json",
            new TypeToken<Map<String, Integer>>() {}.getType());
        if (raw != null) {
            ((Map<String, Integer>) raw).forEach((k, v) -> {
                try { allTimeCompleted.put(UUID.fromString(k), new AtomicInteger(v)); }
                catch (IllegalArgumentException ignored) {}
            });
        }

        raw = readJson("challenges_leaderboard_monthly.json",
            new TypeToken<Map<String, Integer>>() {}.getType());
        if (raw != null) {
            ((Map<String, Integer>) raw).forEach((k, v) -> {
                try { monthlyCompleted.put(UUID.fromString(k), new AtomicInteger(v)); }
                catch (IllegalArgumentException ignored) {}
            });
        }

        raw = readJson("challenges_player_names.json",
            new TypeToken<Map<String, String>>() {}.getType());
        if (raw != null) {
            ((Map<String, String>) raw).forEach((k, v) -> {
                try { playerNames.put(UUID.fromString(k), v); } catch (IllegalArgumentException ignored) {}
            });
        }
    }

    public void save() {
        // Flatten player UUIDs to strings for JSON keys
        Map<String, Map<String, Map<String, Integer>>> flatProgress = new HashMap<>();
        progress.forEach((player, challenges) -> {
            Map<String, Map<String, Integer>> c = new HashMap<>();
            challenges.forEach((challengeId, objs) -> {
                Map<String, Integer> o = new HashMap<>();
                objs.forEach((objId, count) -> o.put(objId, count.get()));
                c.put(challengeId, o);
            });
            flatProgress.put(player.toString(), c);
        });
        saveJson("progress_challenges.json", flatProgress);

        Map<String, Set<String>> flatClaimed = new HashMap<>();
        claimed.forEach((challengeId, players) -> {
            Set<String> strs = new HashSet<>();
            players.forEach(uuid -> strs.add(uuid.toString()));
            flatClaimed.put(challengeId, strs);
        });
        saveJson("claimed_challenges.json", flatClaimed);

        Map<String, Integer> flatAllTime = new HashMap<>();
        allTimeCompleted.forEach((uuid, count) -> flatAllTime.put(uuid.toString(), count.get()));
        saveJson("challenges_leaderboard_alltime.json", flatAllTime);

        Map<String, Integer> flatMonthly = new HashMap<>();
        monthlyCompleted.forEach((uuid, count) -> flatMonthly.put(uuid.toString(), count.get()));
        saveJson("challenges_leaderboard_monthly.json", flatMonthly);

        Map<String, String> flatNames = new HashMap<>();
        playerNames.forEach((uuid, name) -> flatNames.put(uuid.toString(), name));
        saveJson("challenges_player_names.json", flatNames);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private Map<?, ?> readJson(String fileName, Type type) {
        Path file = dataDir.resolve(fileName);
        if (!Files.exists(file)) return null;
        try (Reader reader = Files.newBufferedReader(file)) {
            return GSON.fromJson(reader, type);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to load " + fileName + ": " + e.getMessage());
            return null;
        }
    }

    private void saveJson(String fileName, Object data) {
        Path file = dataDir.resolve(fileName);
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(data, writer);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to save " + fileName + ": " + e.getMessage());
        }
    }
}
