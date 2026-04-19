package com.doge.quests.listener;

import com.doge.quests.challenge.ChallengeDispatcher;
import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.hud.QuestProgressHudManager;
import com.doge.quests.model.QuestAction;

import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chains onto the "jobs:harvest" hook already registered by HytaleJobs.
 * On register(), reads the existing Jobs hook, replaces it with this instance,
 * and forwards every call back to the original — so Jobs rewards still work.
 */
public class HarvestListener {

    private static final String HOOK_KEY = "jobs:harvest";
    private static final long DEDUP_WINDOW_MS = 300;
    private static final Map<String, Long> recentHarvests = new ConcurrentHashMap<>();

    private final ActionDispatcher dispatcher;
    private final ChallengeDispatcher challengeDispatcher;
    private final QuestProgressHudManager hudManager;
    private Object jobsHook;

    public HarvestListener(ActionDispatcher dispatcher, ChallengeDispatcher challengeDispatcher,
                           QuestProgressHudManager hudManager) {
        this.dispatcher          = dispatcher;
        this.challengeDispatcher = challengeDispatcher;
        this.hudManager          = hudManager;
    }

    public void register() {
        jobsHook = System.getProperties().get(HOOK_KEY);
        System.getProperties().put(HOOK_KEY, this);
    }

    public void onHarvest(UUID playerUUID, String blockTypeId, String worldId,
                          int x, int y, int z, Object playerObj) {
        // Forward to the original Jobs hook first so jobs rewards still fire
        if (jobsHook != null) {
            try {
                Method m = jobsHook.getClass().getMethod("onHarvest",
                        UUID.class, String.class, String.class,
                        int.class, int.class, int.class, Object.class);
                m.invoke(jobsHook, playerUUID, blockTypeId, worldId, x, y, z, playerObj);
            } catch (Exception ignored) {}
        }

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

        String cleanId = blockTypeId.startsWith("*") ? blockTypeId.substring(1) : blockTypeId;
        dispatcher.dispatch(playerUUID, QuestAction.HARVEST, cleanId, x, y, z);
        challengeDispatcher.dispatch(playerUUID, QuestAction.HARVEST, cleanId);
        if (hudManager != null) hudManager.refresh(playerUUID);
    }
}
