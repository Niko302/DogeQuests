package com.doge.quests.listener;

import com.doge.quests.challenge.ChallengeDispatcher;
import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.hud.QuestProgressHudManager;
import com.doge.quests.model.QuestAction;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Receives harvest events from HytaleJobs' mixin via System.getProperties().
 * Registered under the "quests:harvest" key at plugin start.
 */
public class HarvestListener {

    private static final long DEDUP_WINDOW_MS = 300;
    private static final Map<String, Long> recentHarvests = new ConcurrentHashMap<>();

    private final ActionDispatcher dispatcher;
    private final ChallengeDispatcher challengeDispatcher;
    private final QuestProgressHudManager hudManager;

    public HarvestListener(ActionDispatcher dispatcher, ChallengeDispatcher challengeDispatcher,
                           QuestProgressHudManager hudManager) {
        this.dispatcher          = dispatcher;
        this.challengeDispatcher = challengeDispatcher;
        this.hudManager          = hudManager;
    }

    public void register() {
        System.getProperties().put("quests:harvest", this);
    }

    public void onHarvest(UUID playerUUID, String blockTypeId, String worldId,
                          int x, int y, int z, Object playerObj) {
        // De-duplicate: one crop harvest fires the hook once per item drop
        String key = playerUUID + ":" + worldId + ":" + x + ":" + y + ":" + z;
        long now = System.currentTimeMillis();
        Long last = recentHarvests.put(key, now);
        if (last != null && now - last < DEDUP_WINDOW_MS) return;

        if (recentHarvests.size() > 500) {
            Iterator<Map.Entry<String, Long>> it = recentHarvests.entrySet().iterator();
            while (it.hasNext()) {
                if (now - it.next().getValue() > DEDUP_WINDOW_MS * 10) it.remove();
            }
        }

        dispatcher.dispatch(playerUUID, QuestAction.HARVEST, blockTypeId, x, y, z);
        challengeDispatcher.dispatch(playerUUID, QuestAction.HARVEST, blockTypeId);
        if (hudManager != null) hudManager.refresh(playerUUID);
    }
}
