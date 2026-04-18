package com.doge.quests.progress;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestType;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Tracks quest progress in memory and persists it to JSON on shutdown.
 *
 * <p>Data structures:
 * <ul>
 *   <li>{@code individualProgress} — per-player per-quest per-objective count (INDIVIDUAL quests)</li>
 *   <li>{@code globalProgress}     — server-wide per-quest per-objective count (GLOBAL quests)</li>
 *   <li>{@code participation}      — total actions per player per GLOBAL quest</li>
 *   <li>{@code claimedRewards}     — players who have already claimed a quest's reward (gating only)</li>
 *   <li>{@code allTimeCompleted}   — cumulative quest completions per player (never reset)</li>
 *   <li>{@code monthlyCompleted}   — quest completions per player for the current month (reset monthly)</li>
 * </ul>
 */
public class ProgressTracker {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // playerUUID -> questId -> objectiveId -> count
    private final Map<UUID, Map<String, Map<String, AtomicInteger>>> individualProgress = new ConcurrentHashMap<>();
    // questId -> objectiveId -> count
    private final Map<String, Map<String, AtomicInteger>> globalProgress = new ConcurrentHashMap<>();
    // questId -> playerUUID -> contribution
    private final Map<String, Map<UUID, AtomicInteger>> participation = new ConcurrentHashMap<>();
    // questId -> set of player UUIDs who claimed (used only for double-claim prevention)
    private final Map<String, Set<UUID>> claimedRewards = new ConcurrentHashMap<>();

    // Leaderboard counters — keyed by UUID, never cleared by quest rotation
    private final Map<UUID, AtomicInteger> allTimeCompleted = new ConcurrentHashMap<>();
    private final Map<UUID, AtomicInteger> monthlyCompleted = new ConcurrentHashMap<>();

    // playerUUID -> last known username (for leaderboard display)
    private final Map<UUID, String> playerNames = new ConcurrentHashMap<>();

    private final Path dataDir;

    private Consumer<UUID> onRewardClaimedCallback;

    public ProgressTracker(Path dataDir) {
        this.dataDir = dataDir;
    }

    // ── Increment helpers ─────────────────────────────────────────────────────

    public void incrementIndividual(UUID player, String questId, String objectiveId) {
        individualProgress
            .computeIfAbsent(player, k -> new ConcurrentHashMap<>())
            .computeIfAbsent(questId, k -> new ConcurrentHashMap<>())
            .computeIfAbsent(objectiveId, k -> new AtomicInteger(0))
            .incrementAndGet();
    }

    public void incrementGlobal(String questId, String objectiveId) {
        globalProgress
            .computeIfAbsent(questId, k -> new ConcurrentHashMap<>())
            .computeIfAbsent(objectiveId, k -> new AtomicInteger(0))
            .incrementAndGet();
    }

    public void incrementParticipation(String questId, UUID player) {
        participation
            .computeIfAbsent(questId, k -> new ConcurrentHashMap<>())
            .computeIfAbsent(player, k -> new AtomicInteger(0))
            .incrementAndGet();
    }

    // ── Progress getters ──────────────────────────────────────────────────────

    public int getIndividualProgress(UUID player, String questId, String objectiveId) {
        Map<String, Map<String, AtomicInteger>> byQuest = individualProgress.get(player);
        if (byQuest == null) return 0;
        Map<String, AtomicInteger> byObj = byQuest.get(questId);
        if (byObj == null) return 0;
        AtomicInteger val = byObj.get(objectiveId);
        return val == null ? 0 : val.get();
    }

    public int getGlobalProgress(String questId, String objectiveId) {
        Map<String, AtomicInteger> byObj = globalProgress.get(questId);
        if (byObj == null) return 0;
        AtomicInteger val = byObj.get(objectiveId);
        return val == null ? 0 : val.get();
    }

    public int getParticipation(String questId, UUID player) {
        Map<UUID, AtomicInteger> byPlayer = participation.get(questId);
        if (byPlayer == null) return 0;
        AtomicInteger val = byPlayer.get(player);
        return val == null ? 0 : val.get();
    }

    // ── Completion checks ─────────────────────────────────────────────────────

    public boolean isQuestComplete(Quest quest, UUID player) {
        for (QuestObjective obj : quest.getObjectives()) {
            int progress = quest.getType() == QuestType.GLOBAL
                ? getGlobalProgress(quest.getId(), obj.getId())
                : getIndividualProgress(player, quest.getId(), obj.getId());
            if (progress < obj.getAmount()) return false;
        }
        if (quest.getType() == QuestType.GLOBAL) {
            return getParticipation(quest.getId(), player) >= quest.getParticipationMin();
        }
        return true;
    }

    public boolean hasClaimedReward(String questId, UUID player) {
        Set<UUID> claimed = claimedRewards.get(questId);
        return claimed != null && claimed.contains(player);
    }

    public void setOnRewardClaimedCallback(Consumer<UUID> callback) {
        this.onRewardClaimedCallback = callback;
    }

    public void markRewardClaimed(String questId, UUID player) {
        claimedRewards.computeIfAbsent(questId, k -> ConcurrentHashMap.newKeySet()).add(player);
        allTimeCompleted.computeIfAbsent(player, k -> new AtomicInteger(0)).incrementAndGet();
        monthlyCompleted.computeIfAbsent(player, k -> new AtomicInteger(0)).incrementAndGet();
        if (onRewardClaimedCallback != null) onRewardClaimedCallback.accept(player);
    }

    // ── Leaderboard ───────────────────────────────────────────────────────────

    /** Records the latest known username for a player (call whenever a PlayerRef is available). */
    public void recordPlayerName(UUID player, String name) {
        playerNames.put(player, name);
    }

    /** Top players by all-time quest completions, sorted descending. */
    public List<LeaderboardEntry> getLeaderboardAllTime() {
        return buildLeaderboard(allTimeCompleted);
    }

    /** Top players by completions this month, sorted descending. */
    public List<LeaderboardEntry> getLeaderboardMonthly() {
        return buildLeaderboard(monthlyCompleted);
    }

    /** Resets monthly completion counts (called by LeaderboardManager at month end). */
    public void resetMonthlyLeaderboard() {
        monthlyCompleted.clear();
    }

    private List<LeaderboardEntry> buildLeaderboard(Map<UUID, AtomicInteger> counts) {
        List<LeaderboardEntry> entries = new ArrayList<>();
        counts.forEach((uuid, count) -> {
            if (count.get() > 0) {
                String name = playerNames.getOrDefault(uuid, uuid.toString().substring(0, 8) + "…");
                entries.add(new LeaderboardEntry(uuid, name, count.get()));
            }
        });
        entries.sort(Comparator.comparingInt(LeaderboardEntry::completedCount).reversed());
        return entries;
    }

    public record LeaderboardEntry(UUID uuid, String name, int completedCount) {}

    // ── Reset helpers ─────────────────────────────────────────────────────────

    /** Resets a player's progress, participation, and claimed status for one quest. */
    public void resetPlayer(UUID player, String questId) {
        Map<String, Map<String, AtomicInteger>> byQuest = individualProgress.get(player);
        if (byQuest != null) byQuest.remove(questId);

        Map<UUID, AtomicInteger> byPlayer = participation.get(questId);
        if (byPlayer != null) byPlayer.remove(player);

        Set<UUID> claimed = claimedRewards.get(questId);
        if (claimed != null) claimed.remove(player);
    }

    /** Resets a player's progress, participation, and claimed status for all quests. */
    public void resetPlayerAll(UUID player) {
        individualProgress.remove(player);
        participation.values().forEach(byPlayer -> byPlayer.remove(player));
        claimedRewards.values().forEach(claimed -> claimed.remove(player));
    }

    /**
     * Resets all progress and claimed status for a quest (called on rotation).
     * Does NOT touch allTimeCompleted or monthlyCompleted — those are permanent until monthly reset.
     */
    public void resetQuest(String questId) {
        individualProgress.values().forEach(byQuest -> byQuest.remove(questId));
        globalProgress.remove(questId);
        participation.remove(questId);
        claimedRewards.remove(questId);
    }

    // ── Persistence ───────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    public void load() {
        Map<?, ?> raw;

        raw = readJson("progress_individual.json",
            new TypeToken<Map<UUID, Map<String, Map<String, Integer>>>>() {}.getType());
        if (raw != null) {
            ((Map<UUID, Map<String, Map<String, Integer>>>) raw).forEach((player, quests) ->
                quests.forEach((questId, objs) ->
                    objs.forEach((objId, count) ->
                        individualProgress
                            .computeIfAbsent(player, k -> new ConcurrentHashMap<>())
                            .computeIfAbsent(questId, k -> new ConcurrentHashMap<>())
                            .put(objId, new AtomicInteger(count)))));
        }

        raw = readJson("progress_global.json",
            new TypeToken<Map<String, Map<String, Integer>>>() {}.getType());
        if (raw != null) {
            ((Map<String, Map<String, Integer>>) raw).forEach((questId, objs) ->
                objs.forEach((objId, count) ->
                    globalProgress
                        .computeIfAbsent(questId, k -> new ConcurrentHashMap<>())
                        .put(objId, new AtomicInteger(count))));
        }

        raw = readJson("progress_participation.json",
            new TypeToken<Map<String, Map<UUID, Integer>>>() {}.getType());
        if (raw != null) {
            ((Map<String, Map<UUID, Integer>>) raw).forEach((questId, players) ->
                players.forEach((player, count) ->
                    participation
                        .computeIfAbsent(questId, k -> new ConcurrentHashMap<>())
                        .put(player, new AtomicInteger(count))));
        }

        raw = readJson("claimed_rewards.json",
            new TypeToken<Map<String, Set<UUID>>>() {}.getType());
        if (raw != null) {
            ((Map<String, Set<UUID>>) raw).forEach((questId, players) ->
                claimedRewards.computeIfAbsent(questId, k -> ConcurrentHashMap.newKeySet()).addAll(players));
        }

        raw = readJson("player_names.json",
            new TypeToken<Map<String, String>>() {}.getType());
        if (raw != null) {
            ((Map<String, String>) raw).forEach((k, v) -> {
                try { playerNames.put(UUID.fromString(k), v); } catch (IllegalArgumentException ignored) {}
            });
        }

        raw = readJson("leaderboard_alltime.json",
            new TypeToken<Map<String, Integer>>() {}.getType());
        if (raw != null) {
            ((Map<String, Integer>) raw).forEach((k, v) -> {
                try { allTimeCompleted.put(UUID.fromString(k), new AtomicInteger(v)); }
                catch (IllegalArgumentException ignored) {}
            });
        }

        raw = readJson("leaderboard_monthly.json",
            new TypeToken<Map<String, Integer>>() {}.getType());
        if (raw != null) {
            ((Map<String, Integer>) raw).forEach((k, v) -> {
                try { monthlyCompleted.put(UUID.fromString(k), new AtomicInteger(v)); }
                catch (IllegalArgumentException ignored) {}
            });
        }
    }

    public void save() {
        saveFlattened("progress_individual.json", flattenIndividual());
        saveFlattened("progress_global.json", flattenGlobal());
        saveFlattened("progress_participation.json", flattenParticipation());
        saveFlattened("claimed_rewards.json", claimedRewards);

        Map<String, String> namesToSave = new HashMap<>();
        playerNames.forEach((k, v) -> namesToSave.put(k.toString(), v));
        saveFlattened("player_names.json", namesToSave);

        saveFlattened("leaderboard_alltime.json",  flattenUuidIntMap(allTimeCompleted));
        saveFlattened("leaderboard_monthly.json",  flattenUuidIntMap(monthlyCompleted));
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private Map<UUID, Map<String, Map<String, Integer>>> flattenIndividual() {
        Map<UUID, Map<String, Map<String, Integer>>> out = new HashMap<>();
        individualProgress.forEach((player, quests) -> {
            Map<String, Map<String, Integer>> q = new HashMap<>();
            quests.forEach((questId, objs) -> {
                Map<String, Integer> o = new HashMap<>();
                objs.forEach((objId, count) -> o.put(objId, count.get()));
                q.put(questId, o);
            });
            out.put(player, q);
        });
        return out;
    }

    private Map<String, Map<String, Integer>> flattenGlobal() {
        Map<String, Map<String, Integer>> out = new HashMap<>();
        globalProgress.forEach((questId, objs) -> {
            Map<String, Integer> o = new HashMap<>();
            objs.forEach((objId, count) -> o.put(objId, count.get()));
            out.put(questId, o);
        });
        return out;
    }

    private Map<String, Map<UUID, Integer>> flattenParticipation() {
        Map<String, Map<UUID, Integer>> out = new HashMap<>();
        participation.forEach((questId, players) -> {
            Map<UUID, Integer> p = new HashMap<>();
            players.forEach((player, count) -> p.put(player, count.get()));
            out.put(questId, p);
        });
        return out;
    }

    private Map<String, Integer> flattenUuidIntMap(Map<UUID, AtomicInteger> src) {
        Map<String, Integer> out = new HashMap<>();
        src.forEach((uuid, count) -> out.put(uuid.toString(), count.get()));
        return out;
    }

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

    private void saveFlattened(String fileName, Object data) {
        Path file = dataDir.resolve(fileName);
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(data, writer);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to save " + fileName + ": " + e.getMessage());
        }
    }
}
