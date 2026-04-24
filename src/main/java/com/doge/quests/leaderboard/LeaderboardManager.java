package com.doge.quests.leaderboard;

import com.doge.quests.challenge.ChallengeProgressStore;
import com.doge.quests.model.QuestReward;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.ProgressTracker.LeaderboardEntry;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.console.ConsoleSender;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Handles the monthly leaderboard reset and top-5 reward execution.
 *
 * <p>Each time the calendar month advances (checked on startup and daily),
 * the top-5 players from the monthly leaderboard receive their configured
 * rewards — executed as the console so no player presence is required.
 * Monthly counts are then cleared and the new month begins.
 *
 * <p>Reward commands support {@code %player%} (replaced with the winner's username)
 * and positional placeholders {@code %player_1%}–{@code %player_5%} (all replaced
 * with the respective rank's username in a single command execution).
 */
public class LeaderboardManager {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String STATE_FILE = "leaderboard_state.json";

    private record State(long lastMonthResetMs) {}

    private final ProgressTracker progressTracker;
    private final ChallengeProgressStore challengeProgressStore;
    private final List<QuestReward> topRewards;
    private final Path dataDir;
    private volatile long lastMonthResetMs;

    private final ScheduledExecutorService scheduler =
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DogeQuests-Leaderboard");
            t.setDaemon(true);
            return t;
        });

    public LeaderboardManager(ProgressTracker progressTracker,
                              ChallengeProgressStore challengeProgressStore,
                              List<QuestReward> topRewards,
                              Path dataDir) {
        this.progressTracker       = progressTracker;
        this.challengeProgressStore = challengeProgressStore;
        this.topRewards            = topRewards;
        this.dataDir               = dataDir;
    }

    /**
     * Loads state, performs any overdue monthly reset, then schedules daily checks.
     * Call this from {@code DogeQuestsPlugin.start()}.
     */
    public void init() {
        loadState();
        checkMonthlyReset();
        // Re-check every 24 hours
        scheduler.scheduleAtFixedRate(this::checkMonthlyReset, 24, 24, TimeUnit.HOURS);
        LOGGER.at(Level.INFO).log("DogeQuests: Leaderboard manager started.");
    }

    /** Call when a player connects so their name is recorded for leaderboard display. */
    public void onPlayerConnect(PlayerRef playerRef) {
        progressTracker.recordPlayerName(playerRef.getUuid(), playerRef.getUsername());
        challengeProgressStore.recordPlayerName(playerRef.getUuid(), playerRef.getUsername());
    }

    /** Saves state and shuts down the scheduler. */
    public void shutdown() {
        scheduler.shutdownNow();
        saveState();
    }

    // ── Monthly reset logic ───────────────────────────────────────────────────

    private void checkMonthlyReset() {
        YearMonth lastReset = YearMonth.from(
            Instant.ofEpochMilli(lastMonthResetMs)
                   .atZone(ZoneId.systemDefault()));
        YearMonth now = YearMonth.now();

        if (now.isAfter(lastReset)) {
            executeMonthlyReset(now);
        }
    }

    private void executeMonthlyReset(YearMonth completedMonth) {
        List<LeaderboardEntry> top5 = progressTracker.getLeaderboardMonthly()
            .stream().limit(5).toList();

        LOGGER.at(Level.INFO).log(
            "DogeQuests: Monthly leaderboard reset for " + completedMonth
            + " — " + top5.size() + " player(s) eligible for rewards.");

        if (!top5.isEmpty() && !topRewards.isEmpty()) {
            // Build positional username array for %player_1% ... %player_5% support
            String[] names = new String[5];
            for (int i = 0; i < 5; i++) {
                names[i] = i < top5.size() ? top5.get(i).name() : "";
            }

            for (int i = 0; i < topRewards.size() && i < top5.size(); i++) {
                String cmd = topRewards.get(i).getCommand()
                    .replace("%player%", names[i]);

                // Replace positional placeholders (%player_1% through %player_5%)
                for (int j = 0; j < 5; j++) {
                    cmd = cmd.replace("%player_" + (j + 1) + "%", names[j]);
                }

                LOGGER.at(Level.INFO).log(
                    "DogeQuests: Monthly reward #" + (i + 1)
                    + " for " + names[i] + ": " + cmd);
                CommandManager.get().handleCommand(ConsoleSender.INSTANCE, cmd);
            }
        }

        progressTracker.resetMonthlyLeaderboard();
        challengeProgressStore.resetMonthlyLeaderboard();
        lastMonthResetMs = System.currentTimeMillis();
        saveState();

        LOGGER.at(Level.INFO).log("DogeQuests: Monthly leaderboard reset complete.");
    }

    // ── State persistence ─────────────────────────────────────────────────────

    private void loadState() {
        Path file = dataDir.resolve(STATE_FILE);
        if (!Files.exists(file)) {
            // First run — treat the current moment as the last reset so we start fresh
            lastMonthResetMs = System.currentTimeMillis();
            saveState();
            return;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            State s = GSON.fromJson(reader, State.class);
            if (s != null) lastMonthResetMs = s.lastMonthResetMs();
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log(
                "DogeQuests: Failed to load leaderboard state: " + e.getMessage());
            lastMonthResetMs = System.currentTimeMillis();
        }
    }

    private void saveState() {
        Path file = dataDir.resolve(STATE_FILE);
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(new State(lastMonthResetMs), writer);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log(
                "DogeQuests: Failed to save leaderboard state: " + e.getMessage());
        }
    }
}
