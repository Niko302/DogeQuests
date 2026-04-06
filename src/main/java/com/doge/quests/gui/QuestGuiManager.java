package com.doge.quests.gui;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
import com.doge.quests.model.QuestType;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationManager;
import com.doge.quests.sound.QuestSoundPlayer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.niko.dogegui.DogeGuiPlugin;
import com.niko.dogegui.api.ActionResult;
import com.niko.dogegui.api.DogeGuiAPI;
import com.niko.dogegui.api.GuiContext;
import com.niko.dogegui.config.GuiConfig;
import com.niko.dogegui.config.elements.*;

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
    private final QuestRotationManager rotationManager;
    private final boolean available;

    public QuestGuiManager(List<Quest> quests, ProgressTracker progressTracker,
                           QuestAcceptStore acceptStore, QuestRotationManager rotationManager) {
        this.quests = quests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.rotationManager = rotationManager;
        this.available = DogeGuiAPI.isAvailable();

        if (available) {
            registerGuis();
            registerActions();
        }
    }

    public boolean isAvailable() {
        return available;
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
        for (String line : wrapText(quest.getDescription(), 65)) {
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
            row.put("text", "  * " + r.getDisplay());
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

    // ── Open: quest list GUI (/quest command and NPC progress) ────────────────

    public void openQuestListGui(PlayerRef playerRef, Store<EntityStore> store) {
        if (!available) return;

        UUID playerUUID = playerRef.getUuid();
        Set<String> accepted = acceptStore.getAcceptedQuestIds(playerUUID);

        List<Quest> activeQuests = quests.stream()
            .filter(q -> accepted.contains(q.getId()))
            .filter(q -> !progressTracker.hasClaimedReward(q.getId(), playerUUID))
            .toList();

        List<Map<String, Object>> rows = new ArrayList<>();

        for (Quest quest : activeQuests) {
            boolean complete = progressTracker.isQuestComplete(quest, playerUUID);

            // Quest name
            row(rows, quest.getDisplayName(), quest.getNameColor(), "20");

            // Description — wrapped
            if (!quest.getDescription().isEmpty()) {
                for (String line : wrapText(quest.getDescription(), 65)) {
                    row(rows, "  " + line, "#BBBBBB", "16");
                }
            }

            // Complete notice
            if (complete) {
                row(rows, "  Return to " + quest.getNpcName() + " to claim your reward!", "#55FF55", "16");
            }

            // Objectives
            for (QuestObjective obj : quest.getObjectives()) {
                int current = quest.getType() == QuestType.GLOBAL
                    ? progressTracker.getGlobalProgress(quest.getId(), obj.getId())
                    : progressTracker.getIndividualProgress(playerUUID, quest.getId(), obj.getId());
                boolean done = current >= obj.getAmount();
                row(rows,
                    "  > " + obj.getDescription() + ":  " + current + " / " + obj.getAmount(),
                    done ? "#55FF55" : "#FFFFFF", "17");
            }

            // Contribution row for GLOBAL quests
            if (quest.getType() == QuestType.GLOBAL) {
                int contribution = progressTracker.getParticipation(quest.getId(), playerUUID);
                boolean contribDone = contribution >= quest.getParticipationMin();
                row(rows,
                    "  > Your contribution:  " + contribution + " / " + quest.getParticipationMin(),
                    contribDone ? "#55FF55" : "#AAAAAA", "17");
            }

            // Rewards section
            row(rows, " ", "#000000", "6");
            row(rows, "  Rewards:", "#BBBBBB", "16");
            for (QuestReward r : quest.getRewards()) {
                row(rows, "  +  " + r.getDisplay(), "#00FFFF", "17");
            }

            // Rotation countdown
            String timeLeft = rotationManager != null ? rotationManager.getTimeRemainingText(quest.getId()) : null;
            if (timeLeft != null) {
                row(rows, "  Resets in " + timeLeft, "#888888", "15");
            }

            // Spacer between quests
            row(rows, " ", "#000000", "12");
        }

        if (rows.isEmpty()) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("text", "You have no active quests. Find a quest NPC to get started!");
            empty.put("size", "13");
            empty.put("color", "#AAAAAA");
            rows.add(empty);
        }

        GuiContext context = GuiContext.builder()
            .forPlayer(playerUUID)
            .set("rows", rows)
            .build();

        DogeGuiAPI.get().openGui("quest_list", playerRef, store, context);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** Splits text into lines of at most maxChars characters, breaking at word boundaries. */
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
            CommandManager.get().handleCommand(playerRef, cmd);
        }
    }

    // ── Register GUI configs with DogeGui ─────────────────────────────────────

    private void registerGuis() {
        DogeGuiPlugin plugin = DogeGuiPlugin.getInstance();
        // One accept GUI per quest so the NPC name can appear in the title bar
        for (Quest quest : quests) {
            plugin.getGuiRegistry().register("quest_accept_" + quest.getId(), buildAcceptGui(quest));
        }
        plugin.getGuiRegistry().register("quest_claim", buildClaimGui());
        plugin.getGuiRegistry().register("quest_list", buildListGui());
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
            520, 520,
            new ContainerConfig(null, null,
                Map.of("padding", "20", "layout-mode", "top"),
                List.of(
                    // Quest name
                    new TextConfig(null, "{quest_display_name}",
                        Map.of("font-size", "22", "color", "{quest_name_color}")),
                    new SpacerConfig(null, 10, null),

                    // Description — wrapped lines
                    new ForeachConfig(null, "description_lines", "dl", null,
                        new TextConfig(null, "{dl.text}",
                            Map.of("font-size", "16", "color", "#BBBBBB"))
                    ),
                    new SpacerConfig(null, 16, null),

                    new TextConfig(null, "Objectives:",
                        Map.of("font-size", "18", "color", "#FFFFFF")),
                    new ForeachConfig(null, "objectives", "obj", null,
                        new TextConfig(null, "{obj.text}",
                            Map.of("font-size", "17", "color", "#FFFFFF"))
                    ),
                    new SpacerConfig(null, 14, null),

                    new TextConfig(null, "Rewards:",
                        Map.of("font-size", "18", "color", "#FFFFFF")),
                    new ForeachConfig(null, "rewards", "reward", null,
                        new TextConfig(null, "{reward.text}",
                            Map.of("font-size", "17", "color", "#00FFFF"))
                    ),
                    new SpacerConfig(null, 10, null),

                    new ForeachConfig(null, "reset_time_rows", "rt", null,
                        new TextConfig(null, "{rt.text}",
                            Map.of("font-size", "15", "color", "#888888"))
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
                        Map.of("font-size", "16", "color", "#55FF55")),
                    new SpacerConfig(null, 14, null),

                    new TextConfig(null, "Rewards:",
                        Map.of("font-size", "16", "color", "#FFFFFF")),
                    new ForeachConfig(null, "rewards", "reward", null,
                        new TextConfig(null, "{reward.text}",
                            Map.of("font-size", "15", "color", "#00FFFF"))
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

    private GuiConfig buildListGui() {
        return new GuiConfig(
            "quest_list",
            "Your Quests",
            "default",
            560, 560,
            new ContainerConfig(null, null,
                Map.of("padding", "20", "layout-mode", "top"),
                List.of(
                    new TextConfig(null, "Active Quests",
                        Map.of("font-size", "24", "color", "#FFAA00", "text-align", "center")),
                    new SpacerConfig(null, 12, null),

                    new ContainerConfig("quests-list", null,
                        Map.of("flex-weight", "1", "layout-mode", "top-scrolling"),
                        List.of(
                            new ForeachConfig(null, "rows", "row", null,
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
}
