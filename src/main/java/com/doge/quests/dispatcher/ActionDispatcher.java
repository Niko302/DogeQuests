package com.doge.quests.dispatcher;

import com.doge.quests.antiabuse.PlacedBlockTracker;
import com.doge.quests.hud.QuestProgressHudManager;
import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestAction;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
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

    private final Set<UUID> bypassedPlayers = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;

    private QuestProgressHudManager hudManager;

    public void setHudManager(QuestProgressHudManager hudManager) {
        this.hudManager = hudManager;
    }

    public ActionDispatcher(List<Quest> quests, ProgressTracker progressTracker, QuestAcceptStore acceptStore) {
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.actionIndex = buildIndex(quests);
    }

    /** Dispatches a player action to async quest processing. Called from the main thread. */
    public void dispatch(UUID playerUUID, QuestAction action, String target) {
        dispatch(playerUUID, action, target, 0, 0, 0);
    }

    /**
     * Position-aware dispatch used by block break/place listeners.
     * The {@code x/y/z} coordinates are forwarded to the anti-abuse check.
     */
    public void dispatch(UUID playerUUID, QuestAction action, String target, int x, int y, int z) {
        Map<QuestAction, List<IndexEntry>> idx = actionIndex; // snapshot
        List<IndexEntry> entries = idx.get(action);
        if (entries == null || entries.isEmpty()) return;

        CompletableFuture.runAsync(() -> processAction(playerUUID, action, target, entries, x, y, z));
    }

    /** Toggles anti-abuse bypass for a player. Returns true if now bypassed. */
    public boolean toggleBypass(UUID playerUUID) {
        if (bypassedPlayers.remove(playerUUID)) return false;
        bypassedPlayers.add(playerUUID);
        return true;
    }

    public boolean isBypassed(UUID playerUUID) {
        return bypassedPlayers.contains(playerUUID);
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

    private void processAction(UUID playerUUID, QuestAction action, String target,
                               List<IndexEntry> entries, int x, int y, int z) {
        for (IndexEntry entry : entries) {
            if (!entry.objective().getTarget().equalsIgnoreCase(target)) continue;

            Quest quest = entry.quest();
            QuestObjective objective = entry.objective();

            // Only track progress for quests the player has accepted
            if (!acceptStore.hasAccepted(playerUUID, quest.getId())) continue;

            // Anti-abuse: skip BREAK progress if the block was player-placed
            if (action == QuestAction.BREAK && objective.hasNaturalBlocksCheck()) {
                if (PlacedBlockTracker.getInstance().wasPlayerPlaced(x, y, z, objective.getNaturalBlocksAge())) {
                    if (bypassedPlayers.contains(playerUUID)) {
                        notifyPlayer(playerUUID, "§e[Anti-Abuse] §7Block counted despite being player-placed §8(bypass on)§7.");
                    } else {
                        notifyPlayer(playerUUID, "§e[Anti-Abuse] §7This block was placed by a player and won't count toward quest progress.");
                        continue;
                    }
                }
            }

            if (quest.getType() == com.doge.quests.model.QuestType.GLOBAL) {
                progressTracker.incrementGlobal(quest.getId(), objective.getId());
                progressTracker.incrementParticipation(quest.getId(), playerUUID);
            } else {
                progressTracker.incrementIndividual(playerUUID, quest.getId(), objective.getId());
            }

            if (progressTracker.isQuestComplete(quest, playerUUID)) {
                LOGGER.at(Level.INFO).log("DogeQuests: Player " + playerUUID + " completed quest: " + quest.getId());
            }

            if (hudManager != null) hudManager.refresh(playerUUID);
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

    private static void notifyPlayer(UUID playerUUID, String message) {
        try {
            PlayerRef ref = Universe.get().getPlayer(playerUUID);
            if (ref != null) ref.sendMessage(Message.raw(message));
        } catch (Exception ignored) {}
    }

    private record IndexEntry(Quest quest, QuestObjective objective) {}
}
