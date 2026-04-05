package com.doge.quests.dispatcher;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestAction;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.hypixel.hytale.logger.HytaleLogger;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Central entry point for all quest-relevant player actions.
 *
 * <p>Each listener calls {@link #dispatch} on the main thread (sync). The
 * dispatcher immediately hands off processing to an async thread so the main
 * thread is never blocked by quest logic.
 *
 * <p>Objectives are indexed by action type on construction for O(1) lookup:
 * {@code Map<QuestAction, List<IndexEntry>>}
 */
public class ActionDispatcher {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");

    /** Pre-built index: action → all objectives that care about it. */
    private final Map<QuestAction, List<IndexEntry>> actionIndex = new EnumMap<>(QuestAction.class);
    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;

    public ActionDispatcher(List<Quest> quests, ProgressTracker progressTracker, QuestAcceptStore acceptStore) {
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        buildIndex(quests);
    }

    /** Dispatches a player action to async quest processing. Called from the main thread. */
    public void dispatch(UUID playerUUID, QuestAction action, String target) {
        List<IndexEntry> entries = actionIndex.get(action);
        if (entries == null || entries.isEmpty()) return;

        CompletableFuture.runAsync(() -> processAction(playerUUID, action, target, entries));
    }

    private void processAction(UUID playerUUID, QuestAction action, String target, List<IndexEntry> entries) {
        for (IndexEntry entry : entries) {
            if (!entry.objective().getTarget().equalsIgnoreCase(target)) continue;

            Quest quest = entry.quest();
            QuestObjective objective = entry.objective();

            // Only track progress for quests the player has accepted
            if (!acceptStore.hasAccepted(playerUUID, quest.getId())) continue;

            if (quest.getType() == com.doge.quests.model.QuestType.GLOBAL) {
                progressTracker.incrementGlobal(quest.getId(), objective.getId());
                progressTracker.incrementParticipation(quest.getId(), playerUUID);
            } else {
                progressTracker.incrementIndividual(playerUUID, quest.getId(), objective.getId());
            }

            if (progressTracker.isQuestComplete(quest, playerUUID)) {
                LOGGER.at(Level.INFO).log("DogeQuests: Player " + playerUUID + " completed quest: " + quest.getId());
            }
        }
    }

    private void buildIndex(List<Quest> quests) {
        for (QuestAction action : QuestAction.values()) {
            actionIndex.put(action, new ArrayList<>());
        }
        for (Quest quest : quests) {
            for (QuestObjective obj : quest.getObjectives()) {
                actionIndex.get(obj.getAction()).add(new IndexEntry(quest, obj));
            }
        }
    }

    private record IndexEntry(Quest quest, QuestObjective objective) {}
}
