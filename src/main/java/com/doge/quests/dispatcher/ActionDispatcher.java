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
 * <p>Objectives are indexed by action type for O(1) lookup. The index is held
 * as a {@code volatile} reference so that {@link #rebuild} can atomically swap
 * in a new index without blocking ongoing dispatches.
 */
public class ActionDispatcher {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");

    /** Volatile so that a rebuild swap is immediately visible to dispatching threads. */
    private volatile Map<QuestAction, List<IndexEntry>> actionIndex;

    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;

    public ActionDispatcher(List<Quest> quests, ProgressTracker progressTracker, QuestAcceptStore acceptStore) {
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.actionIndex = buildIndex(quests);
    }

    /** Dispatches a player action to async quest processing. Called from the main thread. */
    public void dispatch(UUID playerUUID, QuestAction action, String target) {
        Map<QuestAction, List<IndexEntry>> idx = actionIndex; // snapshot
        List<IndexEntry> entries = idx.get(action);
        if (entries == null || entries.isEmpty()) return;

        CompletableFuture.runAsync(() -> processAction(playerUUID, action, target, entries));
    }

    /**
     * Rebuilds the action index from the current quest list.
     * Called by {@link com.doge.quests.rotation.QuestRotationManager} after each rotation.
     * The swap is atomic from the perspective of dispatching threads.
     */
    public void rebuild(List<Quest> quests) {
        this.actionIndex = buildIndex(quests);
        LOGGER.at(Level.INFO).log("DogeQuests: Action index rebuilt (" + quests.size() + " quest(s)).");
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

    private static Map<QuestAction, List<IndexEntry>> buildIndex(List<Quest> quests) {
        Map<QuestAction, List<IndexEntry>> index = new EnumMap<>(QuestAction.class);
        for (QuestAction action : QuestAction.values()) {
            index.put(action, new ArrayList<>());
        }
        for (Quest quest : quests) {
            for (QuestObjective obj : quest.getObjectives()) {
                index.get(obj.getAction()).add(new IndexEntry(quest, obj));
            }
        }
        return index;
    }

    private record IndexEntry(Quest quest, QuestObjective objective) {}
}
