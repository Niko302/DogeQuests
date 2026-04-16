package com.doge.quests.challenge;

import com.doge.quests.model.QuestAction;
import com.doge.quests.model.QuestObjective;

import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Dispatches player actions to matching challenge objectives.
 *
 * <p>Increments are skipped only if the player has already claimed the challenge reward.
 * There is no acceptance check — challenges are always active for all players.
 * Progress is not capped here; the GUI displays Math.min(current, required).
 */
public class ChallengeDispatcher {

    private volatile Map<QuestAction, List<IndexEntry>> actionIndex;
    private final ChallengeProgressStore progressStore;

    public ChallengeDispatcher(List<ChallengeCategory> categories, ChallengeProgressStore progressStore) {
        this.progressStore = progressStore;
        this.actionIndex = buildIndex(categories);
    }

    public void dispatch(UUID playerUUID, QuestAction action, String target) {
        Map<QuestAction, List<IndexEntry>> idx = actionIndex;
        List<IndexEntry> entries = idx.get(action);
        if (entries == null || entries.isEmpty()) return;

        CompletableFuture.runAsync(() -> {
            for (IndexEntry entry : entries) {
                if (!entry.objective().getTarget().equalsIgnoreCase(target)) continue;
                if (progressStore.hasClaimed(entry.challenge().getId(), playerUUID)) continue;
                progressStore.increment(playerUUID, entry.challenge().getId(), entry.objective().getId());
            }
        });
    }

    public void rebuild(List<ChallengeCategory> categories) {
        this.actionIndex = buildIndex(categories);
    }

    private static Map<QuestAction, List<IndexEntry>> buildIndex(List<ChallengeCategory> categories) {
        Map<QuestAction, List<IndexEntry>> index = new EnumMap<>(QuestAction.class);
        for (QuestAction action : QuestAction.values()) index.put(action, new ArrayList<>());
        for (ChallengeCategory cat : categories) {
            for (Challenge ch : cat.getChallenges()) {
                for (QuestObjective obj : ch.getObjectives()) {
                    index.get(obj.getAction()).add(new IndexEntry(ch, obj));
                }
            }
        }
        return index;
    }

    private record IndexEntry(Challenge challenge, QuestObjective objective) {}
}
