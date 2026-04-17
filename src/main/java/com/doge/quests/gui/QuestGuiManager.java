package com.doge.quests.gui;

import com.doge.quests.challenge.Challenge;
import com.doge.quests.challenge.ChallengeCategory;
import com.doge.quests.challenge.ChallengeProgressStore;
import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
import com.doge.quests.model.QuestType;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.ProgressTracker.LeaderboardEntry;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationManager;

import com.doge.quests.sound.QuestSoundPlayer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.console.ConsoleSender;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.niko.dogegui.DogeGuiPlugin;
import com.niko.dogegui.api.ActionResult;
import com.niko.dogegui.api.DogeGuiAPI;
import com.niko.dogegui.api.GuiContext;
import com.niko.dogegui.config.GuiConfig;
import com.niko.dogegui.config.elements.*;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;

/**
 * Manages quest GUIs via DogeGui.
 * Registers GUI configs and action handlers on startup.
 * No-op if DogeGui is not installed.
 */
public class QuestGuiManager {

    private final List<Quest> quests;
    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;
    private QuestRotationManager rotationManager;
    private final List<QuestReward> monthlyTopRewards;
    private final boolean available;

    private List<ChallengeCategory> challengeCategories;
    private ChallengeProgressStore  challengeProgressStore;

    public QuestGuiManager(List<Quest> quests, ProgressTracker progressTracker,
                           QuestAcceptStore acceptStore, QuestRotationManager rotationManager,
                           List<QuestReward> monthlyTopRewards,
                           List<ChallengeCategory> challengeCategories,
                           ChallengeProgressStore challengeProgressStore) {
        this.quests = quests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.rotationManager = rotationManager;
        this.monthlyTopRewards = monthlyTopRewards;
        this.challengeCategories = challengeCategories;
        this.challengeProgressStore = challengeProgressStore;
        this.available = DogeGuiAPI.isAvailable();

        if (available) {
            registerGuis();
            registerActions();
        }
    }

    public boolean isAvailable() {
        return available;
    }

    public void setRotationManager(QuestRotationManager rotationManager) {
        this.rotationManager = rotationManager;
    }

    // ── Open: quest accept GUI (first NPC interact) ───────────────────────────

    public void openAcceptGui(PlayerRef playerRef, Store<EntityStore> store, Quest quest) {
        if (!available) return;

        List<Map<String, Object>> objectives = new ArrayList<>();
        for (QuestObjective obj : quest.getObjectives()) {
            Map<String, Object> o = new HashMap<>();
            o.put("text", "  > " + obj.getDescription() + "  x" + obj.getAmount());
            objectives.add(o);
        }

        List<Map<String, Object>> rewards = new ArrayList<>();
        for (QuestReward r : quest.getRewards()) {
            Map<String, Object> row = new HashMap<>();
            row.put("text", "  +  " + r.getDisplay());
            rewards.add(row);
        }

        List<Map<String, Object>> descLines = new ArrayList<>();
        for (String line : wrapText(quest.getDescription(), 58)) {
            Map<String, Object> l = new HashMap<>();
            l.put("text", line);
            descLines.add(l);
        }

        List<Map<String, Object>> resetRows = new ArrayList<>();
        String timeLeft = rotationManager != null ? rotationManager.getTimeRemainingText(quest.getId()) : null;
        if (timeLeft != null) {
            Map<String, Object> r = new HashMap<>();
            r.put("text", "  Resets in " + timeLeft);
            resetRows.add(r);
        }

        GuiContext context = GuiContext.builder()
            .forPlayer(playerRef.getUuid())
            .set("quest_id", quest.getId())
            .set("quest_display_name", quest.getDisplayName())
            .set("quest_name_color", quest.getNameColor())
            .set("quest_npc_name", quest.getNpcName())
            .set("description_lines", descLines)
            .set("objectives", objectives)
            .set("rewards", rewards)
            .set("reset_time_rows", resetRows)
            .build();

        DogeGuiAPI.get().openGui("quest_accept_" + quest.getId(), playerRef, store, context);
    }

    // ── Open: quest claim GUI (NPC interact when quest is complete) ───────────

    public void openClaimGui(PlayerRef playerRef, Store<EntityStore> store, Quest quest) {
        if (!available) return;

        List<Map<String, Object>> rewards = new ArrayList<>();
        for (QuestReward r : quest.getRewards()) {
            Map<String, Object> row = new HashMap<>();
            row.put("text", "  +  " + r.getDisplay());
            rewards.add(row);
        }

        GuiContext context = GuiContext.builder()
            .forPlayer(playerRef.getUuid())
            .set("quest_id", quest.getId())
            .set("quest_display_name", quest.getDisplayName())
            .set("quest_name_color", quest.getNameColor())
            .set("rewards", rewards)
            .build();

        DogeGuiAPI.get().openGui("quest_claim", playerRef, store, context);
    }

    // ── Open: main quest GUI (/quest — shows Active Quests + Leaderboard tabs) ─

    public void openQuestListGui(PlayerRef playerRef, Store<EntityStore> store) {
        openQuestListGui(playerRef, store, "quests");
    }

    public void openQuestListGui(PlayerRef playerRef, Store<EntityStore> store, String activeTab) {
        if (!available) return;

        UUID playerUUID = playerRef.getUuid();
        progressTracker.recordPlayerName(playerUUID, playerRef.getUsername());

        if ("leaderboard".equals(activeTab)) {
            openLeaderboardGui(playerRef, store, playerUUID);
            return;
        }

        // ── Active Quests tab ─────────────────────────────────────────────────
        Set<String> accepted = acceptStore.getAcceptedQuestIds(playerUUID);
        List<Quest> activeQuests = quests.stream()
            .filter(q -> accepted.contains(q.getId()))
            .filter(q -> !progressTracker.hasClaimedReward(q.getId(), playerUUID))
            .toList();

        List<Map<String, Object>> questRows = new ArrayList<>();
        for (Quest quest : activeQuests) {
            boolean complete = progressTracker.isQuestComplete(quest, playerUUID);

            row(questRows, quest.getDisplayName(), quest.getNameColor(), "20");

            if (!quest.getDescription().isEmpty()) {
                for (String line : wrapText(quest.getDescription(), 62)) {
                    row(questRows, "  " + line, "#BBBBBB", "18");
                }
            }

            if (complete) {
                row(questRows, "  Return to " + quest.getNpcName() + " to claim your reward!", "#55FF55", "18");
            }

            for (QuestObjective obj : quest.getObjectives()) {
                int current = quest.getType() == QuestType.GLOBAL
                    ? progressTracker.getGlobalProgress(quest.getId(), obj.getId())
                    : progressTracker.getIndividualProgress(playerUUID, quest.getId(), obj.getId());
                boolean done = current >= obj.getAmount();
                row(questRows,
                    "  > " + obj.getDescription() + ":  " + current + " / " + obj.getAmount(),
                    done ? "#55FF55" : "#FFFFFF", "19");
            }

            if (quest.getType() == QuestType.GLOBAL) {
                int contribution = progressTracker.getParticipation(quest.getId(), playerUUID);
                boolean contribDone = contribution >= quest.getParticipationMin();
                row(questRows,
                    "  > Your contribution:  " + contribution + " / " + quest.getParticipationMin(),
                    contribDone ? "#55FF55" : "#AAAAAA", "19");
            }

            row(questRows, " ", "#000000", "6");
            row(questRows, "  Rewards:", "#BBBBBB", "18");
            for (QuestReward r : quest.getRewards()) {
                row(questRows, "  +  " + r.getDisplay(), "#00FFFF", "19");
            }

            String timeLeft = rotationManager != null ? rotationManager.getTimeRemainingText(quest.getId()) : null;
            if (timeLeft != null) {
                row(questRows, "  Resets in " + timeLeft, "#888888", "17");
            }

            row(questRows, " ", "#000000", "12");
        }

        if (questRows.isEmpty()) {
            row(questRows, "You have no active quests. Find a quest NPC to get started!", "#AAAAAA", "18");
        }

        GuiContext context = GuiContext.builder()
            .forPlayer(playerUUID)
            .set("content_rows", questRows)
            .build();

        DogeGuiAPI.get().openGui("quest_main", playerRef, store, context);
    }

    private void openLeaderboardGui(PlayerRef playerRef, Store<EntityStore> store, UUID playerUUID) {
        // Full lists for rank lookup, top-10 for display
        List<LeaderboardEntry> monthlyFull   = progressTracker.getLeaderboardMonthly();
        List<LeaderboardEntry> allTimeFull   = progressTracker.getLeaderboardAllTime();
        int monthlyRank = findRank(monthlyFull, playerUUID);
        int allTimeRank = findRank(allTimeFull, playerUUID);

        // Prizes
        List<Map<String, Object>> prizes = new ArrayList<>();
        for (QuestReward reward : monthlyTopRewards) {
            String display = reward.getDisplay();
            if (display != null && !display.isBlank()) {
                Map<String, Object> p = new HashMap<>();
                p.put("text", display);
                prizes.add(p);
            }
        }
        if (prizes.isEmpty()) {
            Map<String, Object> p = new HashMap<>();
            p.put("text", "No prizes configured.");
            prizes.add(p);
        }

        // Player rank text + color for footer
        String monthlyRankVal   = monthlyRank > 0 ? "#" + monthlyRank : "Not ranked";
        String monthlyCountVal  = monthlyRank > 0
            ? "(" + monthlyFull.get(monthlyRank - 1).completedCount() + " quests)" : "";
        String monthlyRankColor = monthlyRank > 0 ? "#FFAA00" : "#AAAAAA";

        String allTimeRankVal   = allTimeRank > 0 ? "#" + allTimeRank : "Not ranked";
        String allTimeCountVal  = allTimeRank > 0
            ? "(" + allTimeFull.get(allTimeRank - 1).completedCount() + " quests)" : "";
        String allTimeRankColor = allTimeRank > 0 ? "#FFAA00" : "#AAAAAA";

        GuiContext context = GuiContext.builder()
            .forPlayer(playerUUID)
            .set("monthly_reset",         monthlyResetText())
            .set("prizes",                prizes)
            .set("monthly_entries",       leaderboardContextEntries(monthlyFull.stream().limit(10).toList()))
            .set("alltime_entries",       leaderboardContextEntries(allTimeFull.stream().limit(10).toList()))
            .set("player_monthly_rank",   monthlyRankVal)
            .set("player_monthly_count",  monthlyCountVal)
            .set("player_monthly_color",  monthlyRankColor)
            .set("player_alltime_rank",   allTimeRankVal)
            .set("player_alltime_count",  allTimeCountVal)
            .set("player_alltime_color",  allTimeRankColor)
            .build();

        DogeGuiAPI.get().openGui("quest_leaderboard", playerRef, store, context);
    }

    private static List<Map<String, Object>> leaderboardContextEntries(List<LeaderboardEntry> entries) {
        if (entries.isEmpty()) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("rank",       "—");
            empty.put("rank_color", "#AAAAAA");
            empty.put("name",       "No quests completed yet. Be the first!");
            empty.put("count",      "");
            return List.of(empty);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            LeaderboardEntry entry = entries.get(i);
            int rank = i + 1;
            Map<String, Object> m = new HashMap<>();
            m.put("rank",       String.valueOf(rank));
            m.put("rank_color", switch (rank) {
                case 1  -> "#FFAA00";
                case 2  -> "#CCCCCC";
                case 3  -> "#CC7744";
                default -> "#FFFFFF";
            });
            m.put("name",  entry.name());
            m.put("count", entry.completedCount() + (entry.completedCount() == 1 ? " quest" : " quests"));
            result.add(m);
        }
        return result;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static List<String> wrapText(String text, int maxChars) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) return lines;
        String[] words = text.split(" ");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            if (current.length() > 0 && current.length() + 1 + word.length() > maxChars) {
                lines.add(current.toString());
                current = new StringBuilder(word);
            } else {
                if (current.length() > 0) current.append(' ');
                current.append(word);
            }
        }
        if (current.length() > 0) lines.add(current.toString());
        return lines;
    }

    private static int findRank(List<LeaderboardEntry> entries, UUID uuid) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).uuid().equals(uuid)) return i + 1;
        }
        return -1;
    }

    private static String monthlyResetText() {
        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        ZonedDateTime nextMonth = now.plusMonths(1)
            .withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        long ms = nextMonth.toInstant().toEpochMilli() - System.currentTimeMillis();
        if (ms <= 0) return "soon";
        long days    = ms / 86_400_000L;
        long hours   = (ms % 86_400_000L) / 3_600_000L;
        long minutes = (ms % 3_600_000L)  / 60_000L;
        if (days > 0) return days + "d " + hours + "h " + minutes + "m";
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m";
    }

    private static void row(List<Map<String, Object>> rows, String text, String color, String size) {
        Map<String, Object> r = new HashMap<>();
        r.put("text", text);
        r.put("color", color);
        r.put("size", size);
        rows.add(r);
    }

    // ── Reward execution ──────────────────────────────────────────────────────

    public static void executeRewards(PlayerRef playerRef, Quest quest) {
        String username = playerRef.getUsername();
        for (QuestReward reward : quest.getRewards()) {
            String cmd = reward.getCommand().replace("%player%", username);
            CommandManager.get().handleCommand(ConsoleSender.INSTANCE, cmd);
        }
    }

    // ── Register GUI configs with DogeGui ─────────────────────────────────────

    private void registerGuis() {
        DogeGuiPlugin plugin = DogeGuiPlugin.getInstance();
        for (Quest quest : quests) {
            plugin.getGuiRegistry().register("quest_accept_" + quest.getId(), buildAcceptGui(quest));
        }
        plugin.getGuiRegistry().register("quest_claim", buildClaimGui());
        plugin.getGuiRegistry().register("quest_main", buildMainGui());
        plugin.getGuiRegistry().register("quest_leaderboard", buildLeaderboardGui());
    }

    private void registerActions() {
        // Accept quest action
        DogeGuiAPI.get().registerAction("dogequests:accept", (playerRef, context) -> {
            String questId = context.getString("quest_id", null);
            if (questId == null) return ActionResult.failure("Unknown quest.");

            UUID playerUUID = context.getPlayerUuid();
            if (playerUUID == null) return ActionResult.failure("Unknown player.");

            Quest quest = quests.stream()
                .filter(q -> q.getId().equals(questId))
                .findFirst()
                .orElse(null);
            if (quest == null) return ActionResult.failure("Quest not found: " + questId);

            acceptStore.accept(playerUUID, questId);
            QuestSoundPlayer.playAccept(playerRef);

            return ActionResult.successAndClose("Quest accepted!");
        });

        // Claim reward action
        DogeGuiAPI.get().registerAction("dogequests:claim", (playerRef, context) -> {
            String questId = context.getString("quest_id", null);
            if (questId == null) return ActionResult.failure("Unknown quest.");

            UUID playerUUID = context.getPlayerUuid();
            if (playerUUID == null) return ActionResult.failure("Unknown player.");

            Quest quest = quests.stream()
                .filter(q -> q.getId().equals(questId))
                .findFirst()
                .orElse(null);
            if (quest == null) return ActionResult.failure("Quest not found: " + questId);

            if (!progressTracker.isQuestComplete(quest, playerUUID)) {
                return ActionResult.failure("Quest is not yet complete.");
            }
            if (progressTracker.hasClaimedReward(quest.getId(), playerUUID)) {
                return ActionResult.failure("Reward already claimed.");
            }

            progressTracker.markRewardClaimed(quest.getId(), playerUUID);
            QuestSoundPlayer.playComplete(playerRef);
            executeRewards(playerRef, quest);

            return ActionResult.successAndClose("Reward claimed!");
        });
    }

    // ── GUI config builders ───────────────────────────────────────────────────

    private GuiConfig buildAcceptGui(Quest quest) {
        return new GuiConfig(
            "quest_accept_" + quest.getId(),
            quest.getNpcName() + " (Quest)",
            "default",
            520, 560,
            new ContainerConfig(null, null,
                Map.of("padding", "20", "layout-mode", "top"),
                List.of(
                    new TextConfig(null, "{quest_display_name}",
                        Map.of("font-size", "22", "color", "{quest_name_color}")),
                    new SpacerConfig(null, 10, null),

                    new ForeachConfig(null, "description_lines", "dl", null,
                        new TextConfig(null, "{dl.text}",
                            Map.of("font-size", "18", "color", "#BBBBBB"))
                    ),
                    new SpacerConfig(null, 16, null),

                    new TextConfig(null, "Objectives:",
                        Map.of("font-size", "20", "color", "#FFFFFF")),
                    new ForeachConfig(null, "objectives", "obj", null,
                        new TextConfig(null, "{obj.text}",
                            Map.of("font-size", "19", "color", "#FFFFFF"))
                    ),
                    new SpacerConfig(null, 14, null),

                    new TextConfig(null, "Rewards:",
                        Map.of("font-size", "20", "color", "#FFFFFF")),
                    new ForeachConfig(null, "rewards", "reward", null,
                        new TextConfig(null, "{reward.text}",
                            Map.of("font-size", "19", "color", "#00FFFF"))
                    ),
                    new SpacerConfig(null, 10, null),

                    new ForeachConfig(null, "reset_time_rows", "rt", null,
                        new TextConfig(null, "{rt.text}",
                            Map.of("font-size", "17", "color", "#888888"))
                    ),
                    new SpacerConfig(null, 10, null),

                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "48", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("accept-btn", "Accept Quest", null, null, true,
                                Map.of("flex-weight", "1", "margin-right", "8"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:accept"))
                            ),
                            new ButtonConfig("close-btn", "Close", null, null, true,
                                Map.of("flex-weight", "1"),
                                List.of()
                            )
                        )
                    )
                )
            )
        );
    }

    private GuiConfig buildClaimGui() {
        return new GuiConfig(
            "quest_claim",
            "Quest Complete!",
            "default",
            500, 360,
            new ContainerConfig(null, null,
                Map.of("padding", "18", "layout-mode", "top"),
                List.of(
                    new TextConfig(null, "{quest_display_name}",
                        Map.of("font-size", "22", "color", "{quest_name_color}")),
                    new TextConfig(null, "Quest complete! Claim your reward below.",
                        Map.of("font-size", "18", "color", "#55FF55")),
                    new SpacerConfig(null, 14, null),

                    new TextConfig(null, "Rewards:",
                        Map.of("font-size", "18", "color", "#FFFFFF")),
                    new ForeachConfig(null, "rewards", "reward", null,
                        new TextConfig(null, "{reward.text}",
                            Map.of("font-size", "17", "color", "#00FFFF"))
                    ),
                    new SpacerConfig(null, 20, null),

                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "45", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("claim-btn", "Claim Reward", null, null, true,
                                Map.of("flex-weight", "1", "margin-right", "8"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:claim"))
                            ),
                            new ButtonConfig("close-btn", "Close", null, null, true,
                                Map.of("flex-weight", "1"),
                                List.of()
                            )
                        )
                    )
                )
            )
        );
    }

    private GuiConfig buildMainGui() {
        return new GuiConfig(
            "quest_main",
            "Quests",
            "default",
            600, 600,
            new ContainerConfig(null, null,
                Map.of("padding", "20", "layout-mode", "top"),
                List.of(
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "38", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("tab-quests", "» Active Quests", null, null, false,
                                Map.of("flex-weight", "2", "margin-right", "5"),
                                List.of(new ButtonConfig.CommandAction("/quest"))
                            ),
                            new ButtonConfig("tab-leaderboard", "Leaderboard", null, null, false,
                                Map.of("flex-weight", "2", "margin-right", "5"),
                                List.of(new ButtonConfig.CommandAction("/quest leaderboard"))
                            ),
                            new ButtonConfig("tab-challenges", "Challenges", null, null, false,
                                Map.of("flex-weight", "2"),
                                List.of(new ButtonConfig.CommandAction("/quest challenges"))
                            )
                        )
                    ),
                    new SpacerConfig(null, 8, null),

                    new ContainerConfig(null, null,
                        Map.of("flex-weight", "1", "layout-mode", "top-scrolling"),
                        List.of(
                            new ForeachConfig(null, "content_rows", "row", null,
                                new TextConfig(null, "{row.text}",
                                    Map.of("font-size", "{row.size}", "color", "{row.color}"))
                            )
                        )
                    ),

                    new SpacerConfig(null, 8, null),
                    new ButtonConfig("close-btn", "Close", null, null, true,
                        Map.of("anchor-height", "40"),
                        List.of()
                    )
                )
            )
        );
    }

    // ── Challenges GUI ────────────────────────────────────────────────────────

    public void setChallengeCategories(List<ChallengeCategory> categories) {
        this.challengeCategories = categories;
    }

    public void openChallengesGui(PlayerRef playerRef, Store<EntityStore> store, String categoryId) {
        if (!available) return;
        UUID uuid = playerRef.getUuid();

        if (categoryId == null || categoryId.isEmpty()) {
            GuiConfig homeConfig = buildChallengesHomeGui();
            DogeGuiPlugin.getInstance().getGuiRegistry().register("quest_challenges_home", homeConfig);
            DogeGuiAPI.get().openGui("quest_challenges_home", playerRef, store,
                GuiContext.builder().forPlayer(uuid).build());
            return;
        }

        ChallengeCategory cat = challengeCategories.stream()
            .filter(c -> c.getId().equals(categoryId))
            .findFirst()
            .orElse(null);
        if (cat == null) return;

        // Per-player GUI so two players don't overwrite each other's progress view
        String guiId = "quest_chal_" + categoryId + "_" + uuid.toString().substring(0, 8);
        DogeGuiPlugin.getInstance().getGuiRegistry().register(guiId, buildPlayerCategoryGui(cat, uuid, guiId));
        DogeGuiAPI.get().openGui(guiId, playerRef, store,
            GuiContext.builder().forPlayer(uuid).build());
    }

    public void claimChallenge(PlayerRef playerRef, Store<EntityStore> store, String challengeId) {
        if (!available) return;
        UUID uuid = playerRef.getUuid();

        Challenge challenge = null;
        ChallengeCategory foundCat = null;
        outer:
        for (ChallengeCategory cat : challengeCategories) {
            for (Challenge ch : cat.getChallenges()) {
                if (ch.getId().equals(challengeId)) {
                    challenge = ch;
                    foundCat  = cat;
                    break outer;
                }
            }
        }
        if (challenge == null || foundCat == null) return;

        if (!challengeProgressStore.hasClaimed(challengeId, uuid)
                && challengeProgressStore.isComplete(challenge, uuid)) {
            challengeProgressStore.markClaimed(challengeId, uuid);
            QuestSoundPlayer.playComplete(playerRef);
            String username = playerRef.getUsername();
            for (QuestReward reward : challenge.getRewards()) {
                String cmd = reward.getCommand().replace("%player%", username);
                CommandManager.get().handleCommand(ConsoleSender.INSTANCE, cmd);
            }
        }

        // Re-open the category GUI to reflect the new COMPLETED state
        openChallengesGui(playerRef, store, foundCat.getId());
    }

    private GuiConfig buildChallengesHomeGui() {
        List<ElementConfig> catRows = new ArrayList<>();
        if (challengeCategories.isEmpty()) {
            catRows.add(new TextConfig(null, "No challenge categories configured yet.",
                Map.of("font-size", "18", "color", "#AAAAAA")));
        } else {
            for (ChallengeCategory cat : challengeCategories) {
                catRows.add(new ButtonConfig("cat-" + cat.getId(), cat.getName(), null, null, false,
                    Map.of("anchor-height", "44", "margin-bottom", "6"),
                    List.of(new ButtonConfig.CommandAction("/quest challenges " + cat.getId()))
                ));
            }
        }

        return new GuiConfig(
            "quest_challenges_home",
            "Challenges",
            "default",
            600, 560,
            new ContainerConfig(null, null,
                Map.of("padding", "20", "layout-mode", "top"),
                List.of(
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "38", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("tab-quests", "Active Quests", null, null, false,
                                Map.of("flex-weight", "2", "margin-right", "5"),
                                List.of(new ButtonConfig.CommandAction("/quest"))
                            ),
                            new ButtonConfig("tab-leaderboard", "Leaderboard", null, null, false,
                                Map.of("flex-weight", "2", "margin-right", "5"),
                                List.of(new ButtonConfig.CommandAction("/quest leaderboard"))
                            ),
                            new ButtonConfig("tab-challenges", "» Challenges", null, null, false,
                                Map.of("flex-weight", "2"),
                                List.of(new ButtonConfig.CommandAction("/quest challenges"))
                            )
                        )
                    ),
                    new SpacerConfig(null, 12, null),
                    new TextConfig(null, "Challenges", Map.of("font-size", "22", "color", "#FFAA00")),
                    new SpacerConfig(null, 8, null),
                    new ContainerConfig(null, null,
                        Map.of("flex-weight", "1", "layout-mode", "top-scrolling"),
                        catRows
                    ),
                    new SpacerConfig(null, 8, null),
                    new ButtonConfig("close-btn", "Close", null, null, true,
                        Map.of("anchor-height", "40"),
                        List.of()
                    )
                )
            )
        );
    }

    private GuiConfig buildPlayerCategoryGui(ChallengeCategory cat, UUID uuid, String guiId) {
        List<ElementConfig> content = new ArrayList<>();

        for (Challenge ch : cat.getChallenges()) {
            boolean claimed  = challengeProgressStore.hasClaimed(ch.getId(), uuid);
            boolean complete = !claimed && challengeProgressStore.isComplete(ch, uuid);

            content.add(new TextConfig(null, ch.getName(),
                Map.of("font-size", "21", "color",
                    ch.getNameColor() != null && !ch.getNameColor().isBlank() ? ch.getNameColor() : "#FFFFFF")));

            if (ch.getDescription() != null && !ch.getDescription().isBlank()) {
                for (String line : wrapText(ch.getDescription(), 60)) {
                    content.add(new TextConfig(null, "  " + line,
                        Map.of("font-size", "18", "color", "#BBBBBB")));
                }
            }

            for (QuestObjective obj : ch.getObjectives()) {
                int current = Math.min(challengeProgressStore.get(uuid, ch.getId(), obj.getId()), obj.getAmount());
                boolean done = current >= obj.getAmount();
                content.add(new TextConfig(null,
                    "  > " + obj.getDescription() + ":  " + current + " / " + obj.getAmount(),
                    Map.of("font-size", "19", "color", done ? "#55FF55" : "#FFFFFF")));
            }

            if (claimed) {
                content.add(new TextConfig(null, "  \u2714 COMPLETED",
                    Map.of("font-size", "19", "color", "#55FF55")));
            } else if (complete) {
                content.add(new ButtonConfig("claim-" + ch.getId(), "Claim Reward", null, null, false,
                    Map.of("anchor-height", "36", "margin-top", "4"),
                    List.of(new ButtonConfig.CommandAction("/quest claimchallenge " + ch.getId()))
                ));
            }

            content.add(new SpacerConfig(null, 14, null));
        }

        if (content.isEmpty()) {
            content.add(new TextConfig(null, "No challenges in this category.",
                Map.of("font-size", "18", "color", "#AAAAAA")));
        }

        return new GuiConfig(
            guiId,
            "Challenges \u2014 " + cat.getName(),
            "default",
            640, 620,
            new ContainerConfig(null, null,
                Map.of("padding", "18", "layout-mode", "top"),
                List.of(
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "38", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("tab-quests", "Active Quests", null, null, false,
                                Map.of("flex-weight", "2", "margin-right", "5"),
                                List.of(new ButtonConfig.CommandAction("/quest"))
                            ),
                            new ButtonConfig("tab-leaderboard", "Leaderboard", null, null, false,
                                Map.of("flex-weight", "2", "margin-right", "5"),
                                List.of(new ButtonConfig.CommandAction("/quest leaderboard"))
                            ),
                            new ButtonConfig("tab-challenges", "» Challenges", null, null, false,
                                Map.of("flex-weight", "2"),
                                List.of(new ButtonConfig.CommandAction("/quest challenges"))
                            )
                        )
                    ),
                    new SpacerConfig(null, 8, null),
                    new TextConfig(null, cat.getName(), Map.of("font-size", "22", "color", "#FFAA00")),
                    new SpacerConfig(null, 6, null),
                    new ContainerConfig(null, null,
                        Map.of("flex-weight", "1", "layout-mode", "top-scrolling"),
                        content
                    ),
                    new SpacerConfig(null, 8, null),
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "40", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("back-btn", "\u2190 Back", null, null, false,
                                Map.of("flex-weight", "1", "margin-right", "8"),
                                List.of(new ButtonConfig.CommandAction("/quest challenges"))
                            ),
                            new ButtonConfig("close-btn", "Close", null, null, true,
                                Map.of("flex-weight", "1"),
                                List.of()
                            )
                        )
                    )
                )
            )
        );
    }

    private GuiConfig buildLeaderboardGui() {
        // Reusable entry row element: rank column | name column | count column
        ContainerConfig entryRow = new ContainerConfig(null, null,
            Map.of("anchor-height", "40", "layout-mode", "left", "padding-top", "4", "padding-bottom", "4", "margin-bottom", "2"),
            List.of(
                new ContainerConfig(null, null, Map.of("anchor-width", "50"), List.of(
                    new TextConfig(null, "#{entry.rank}",
                        Map.of("font-size", "21", "color", "{entry.rank_color}"))
                )),
                new ContainerConfig(null, null, Map.of("flex-weight", "1"), List.of(
                    new TextConfig(null, "{entry.name}", Map.of("font-size", "21"))
                )),
                new ContainerConfig(null, null, Map.of("anchor-width", "120"), List.of(
                    new TextConfig(null, "{entry.count}",
                        Map.of("font-size", "18", "color", "#55FF55"))
                ))
            )
        );

        return new GuiConfig(
            "quest_leaderboard",
            "Leaderboard",
            "default",
            700, 620,
            new ContainerConfig(null, null,
                Map.of("padding-top", "15", "padding-left", "15", "padding-right", "15", "padding-bottom", "15", "layout-mode", "top"),
                List.of(
                    // Tab buttons
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "38", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("tab-quests", "Active Quests", null, null, false,
                                Map.of("flex-weight", "2", "margin-right", "5"),
                                List.of(new ButtonConfig.CommandAction("/quest"))
                            ),
                            new ButtonConfig("tab-leaderboard", "» Leaderboard", null, null, false,
                                Map.of("flex-weight", "2", "margin-right", "5"),
                                List.of(new ButtonConfig.CommandAction("/quest leaderboard"))
                            ),
                            new ButtonConfig("tab-challenges", "Challenges", null, null, false,
                                Map.of("flex-weight", "2"),
                                List.of(new ButtonConfig.CommandAction("/quest challenges"))
                            )
                        )
                    ),
                    new SpacerConfig(null, 8, null),

                    // Scrollable content
                    new ContainerConfig(null, null,
                        Map.of("flex-weight", "1", "layout-mode", "top-scrolling", "padding-left", "5", "padding-right", "5"),
                        List.of(
                            // Monthly Prizes header — centered
                            new TextConfig(null, "Monthly Prizes",
                                Map.of("font-size", "22", "color", "#FFAA00", "text-align", "center")),
                            new ForeachConfig(null, "prizes", "prize", null,
                                new TextConfig(null, "{prize.text}",
                                    Map.of("font-size", "19", "color", "#00FFFF", "text-align", "center"))
                            ),
                            new SpacerConfig(null, 12, null),

                            // Monthly Rankings header with reset time inline
                            new TextConfig(null, "Monthly Rankings  (resets in {monthly_reset})",
                                Map.of("font-size", "22", "color", "#FFAA00")),
                            new SpacerConfig(null, 4, null),
                            new ForeachConfig(null, "monthly_entries", "entry", null, entryRow),
                            new SpacerConfig(null, 14, null),

                            // All Time Rankings header
                            new TextConfig(null, "All Time Rankings",
                                Map.of("font-size", "22", "color", "#FFAA00")),
                            new SpacerConfig(null, 4, null),
                            new ForeachConfig(null, "alltime_entries", "entry", null, entryRow)
                        )
                    ),

                    new SpacerConfig(null, 6, null),

                    // Your Rankings footer (fixed, always visible)
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "32", "layout-mode", "left", "padding-left", "5"),
                        List.of(
                            new TextConfig(null, "Monthly: ", Map.of("font-size", "20", "color", "#AAAAAA")),
                            new TextConfig(null, "{player_monthly_rank}", Map.of("font-size", "20", "color", "{player_monthly_color}")),
                            new ContainerConfig(null, null, Map.of("anchor-width", "8"), List.of()),
                            new TextConfig(null, "{player_monthly_count}", Map.of("font-size", "19", "color", "#55FFFF")),
                            new ContainerConfig(null, null, Map.of("anchor-width", "30"), List.of()),
                            new TextConfig(null, "All Time: ", Map.of("font-size", "20", "color", "#AAAAAA")),
                            new TextConfig(null, "{player_alltime_rank}", Map.of("font-size", "20", "color", "{player_alltime_color}")),
                            new ContainerConfig(null, null, Map.of("anchor-width", "8"), List.of()),
                            new TextConfig(null, "{player_alltime_count}", Map.of("font-size", "19", "color", "#55FFFF"))
                        )
                    ),

                    new SpacerConfig(null, 6, null),
                    new ButtonConfig("close-btn", "Close", null, null, true,
                        Map.of("anchor-height", "40"),
                        List.of()
                    )
                )
            )
        );
    }
}
