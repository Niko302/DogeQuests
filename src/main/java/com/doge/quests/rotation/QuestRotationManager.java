package com.doge.quests.rotation;

import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.model.Quest;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Manages timed rotation of quest groups.
 *
 * <p>Each {@link QuestRotationGroup} has a configurable interval (daily or weekly).
 * When the interval expires the active quest for that group advances to the next
 * variant, progress and accept data for that group are reset, and the
 * {@link ActionDispatcher} index is rebuilt.
 *
 * <p>Rotation state (current variant index + timestamp) is persisted to
 * {@code rotation_state.json} so rotations survive server restarts.
 */
public class QuestRotationManager {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String STATE_FILE = "rotation_state.json";

    private record RotationState(int currentIndex, long lastRotatedMs) {}

    private final List<QuestRotationGroup> groups;
    private final long dailyMs;
    private final long weeklyMs;
    private final List<Quest> activeQuests; // mutable shared list owned by the plugin
    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;
    private final Path dataDir;
    private final Map<String, RotationState> state = new HashMap<>();
    private final ScheduledExecutorService scheduler =
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DogeQuests-Rotation");
            t.setDaemon(true);
            return t;
        });

    private ActionDispatcher dispatcher;

    public QuestRotationManager(List<QuestRotationGroup> groups,
                                int dailyHours, int weeklyHours,
                                List<Quest> activeQuests,
                                ProgressTracker progressTracker,
                                QuestAcceptStore acceptStore,
                                Path dataDir) {
        this.groups = groups;
        this.dailyMs = dailyHours * 3_600_000L;
        this.weeklyMs = weeklyHours * 3_600_000L;
        this.activeQuests = activeQuests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.dataDir = dataDir;
    }

    /**
     * Loads persisted rotation state, resolves the active quest for each group,
     * appends those quests to {@code activeQuests}, then starts the hourly check.
     *
     * <p>Call this after construction, before creating the {@link ActionDispatcher}.
     */
    public void init() {
        loadState();
        long now = System.currentTimeMillis();

        for (QuestRotationGroup group : groups) {
            RotationState rs = state.computeIfAbsent(
                group.getBaseId(), k -> new RotationState(0, now));

            // Clamp index in case the variant count shrank since last save
            int safeIndex = rs.currentIndex() % group.getVariants().size();
            if (safeIndex != rs.currentIndex()) {
                state.put(group.getBaseId(), new RotationState(safeIndex, rs.lastRotatedMs()));
            }

            activeQuests.add(group.getVariants().get(safeIndex));
        }

        saveState();

        // Handle any overdue rotations immediately (avoids "less than a minute" on startup
        // when the server was down past the rotation deadline).
        checkRotations();

        // Then recheck every hour
        scheduler.scheduleAtFixedRate(this::checkRotations, 1, 1, TimeUnit.HOURS);
        LOGGER.at(Level.INFO).log("DogeQuests: Rotation manager started (" + groups.size() + " group(s)).");
    }

    /** Call this after the {@link ActionDispatcher} is created. */
    public void setDispatcher(ActionDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    /**
     * Returns the index of the currently active variant for a group,
     * or {@code 0} if the group is unknown.
     */
    public int getActiveIndex(String baseId) {
        RotationState rs = state.get(baseId);
        return rs != null ? rs.currentIndex() : 0;
    }

    /**
     * Forces a specific variant index to become active for the given group,
     * updates the shared quest list and rebuilds the dispatcher.
     * The rotation timer ({@code lastRotatedMs}) is preserved so the next
     * automatic rotation fires on its normal schedule.
     */
    public void forceActivate(String baseId, int index) {
        QuestRotationGroup group = groups.stream()
            .filter(g -> g.getBaseId().equals(baseId))
            .findFirst().orElse(null);
        if (group == null || index < 0 || index >= group.getVariants().size()) return;

        // Preserve the existing timer so automatic rotation isn't disrupted
        RotationState existing = state.get(baseId);
        long lastMs = existing != null ? existing.lastRotatedMs() : System.currentTimeMillis();
        state.put(baseId, new RotationState(index, lastMs));

        Quest nextQuest = group.getVariants().get(index);

        // Swap the active quest in the shared list
        for (int i = 0; i < activeQuests.size(); i++) {
            if (activeQuests.get(i).getId().equals(baseId)) {
                activeQuests.set(i, nextQuest);
                break;
            }
        }

        if (dispatcher != null) dispatcher.rebuild(activeQuests);
        saveState();

        LOGGER.at(Level.INFO).log(
            "DogeQuests: Editor forced group \"" + baseId + "\" → variant " + index
            + " (\"" + nextQuest.getDisplayName() + "\")");
    }

    /**
     * Returns a human-readable "Xh Ym" string for how long until this quest group next rotates,
     * or {@code null} if {@code baseId} is not a known rotation group.
     */
    public String getTimeRemainingText(String baseId) {
        RotationState rs = state.get(baseId);
        if (rs == null) return null;

        QuestRotationGroup group = groups.stream()
            .filter(g -> g.getBaseId().equals(baseId))
            .findFirst().orElse(null);
        if (group == null) return null;

        long interval  = group.isWeekly() ? weeklyMs : dailyMs;
        long remaining = Math.max(0, interval - (System.currentTimeMillis() - rs.lastRotatedMs()));

        long hours   = remaining / 3_600_000L;
        long minutes = (remaining % 3_600_000L) / 60_000L;

        if (group.isWeekly()) {
            long days = hours / 24;
            long remHours = hours % 24;
            if (days > 0) return days + "d " + remHours + "h " + minutes + "m";
            if (remHours > 0) return remHours + "h " + minutes + "m";
            if (minutes > 0) return minutes + "m";
            return "less than a minute";
        }

        if (hours > 0)   return hours + "h " + minutes + "m";
        if (minutes > 0) return minutes + "m";
        return "less than a minute";
    }

    /** Returns the shortest remaining time among all daily rotation groups, or null if none. */
    public String getNextDailyResetText() {
        return groups.stream()
            .filter(g -> !g.isWeekly())
            .map(g -> getTimeRemainingText(g.getBaseId()))
            .filter(t -> t != null)
            .findFirst().orElse(null);
    }

    /** Returns the shortest remaining time among all weekly rotation groups, or null if none. */
    public String getNextWeeklyResetText() {
        return groups.stream()
            .filter(QuestRotationGroup::isWeekly)
            .map(g -> getTimeRemainingText(g.getBaseId()))
            .filter(t -> t != null)
            .findFirst().orElse(null);
    }

    /** Saves rotation state and shuts down the scheduler. */
    public void shutdown() {
        scheduler.shutdownNow();
        saveState();
    }

    // ── Rotation logic ────────────────────────────────────────────────────────

    private void checkRotations() {
        long now = System.currentTimeMillis();
        for (QuestRotationGroup group : groups) {
            RotationState rs = state.get(group.getBaseId());
            if (rs == null) continue;
            long interval = group.isWeekly() ? weeklyMs : dailyMs;
            if (now - rs.lastRotatedMs() >= interval) {
                rotate(group, rs, now);
            }
        }
    }

    private void rotate(QuestRotationGroup group, RotationState rs, long now) {
        String baseId = group.getBaseId();
        int nextIndex = (rs.currentIndex() + 1) % group.getVariants().size();
        state.put(baseId, new RotationState(nextIndex, now));

        Quest nextQuest = group.getVariants().get(nextIndex);

        // Reset all player progress for this quest group
        progressTracker.resetQuest(baseId);
        acceptStore.resetQuest(baseId);

        // Swap the active quest in the shared list
        for (int i = 0; i < activeQuests.size(); i++) {
            if (activeQuests.get(i).getId().equals(baseId)) {
                activeQuests.set(i, nextQuest);
                break;
            }
        }

        // Rebuild the dispatcher index so the new objectives are picked up
        if (dispatcher != null) {
            dispatcher.rebuild(activeQuests);
        }

        saveState();

        LOGGER.at(Level.INFO).log(
            "DogeQuests: Rotated group \"" + baseId + "\" → variant " + nextIndex
            + " (\"" + nextQuest.getDisplayName() + "\")");
    }

    // ── State persistence ─────────────────────────────────────────────────────

    private void loadState() {
        Path file = dataDir.resolve(STATE_FILE);
        if (!Files.exists(file)) return;
        try (Reader reader = Files.newBufferedReader(file)) {
            Map<String, RotationState> loaded = GSON.fromJson(reader,
                new TypeToken<Map<String, RotationState>>() {}.getType());
            if (loaded != null) state.putAll(loaded);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to load rotation state: " + e.getMessage());
        }
    }

    private void saveState() {
        Path file = dataDir.resolve(STATE_FILE);
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(state, writer);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to save rotation state: " + e.getMessage());
        }
    }
}
