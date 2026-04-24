package com.doge.quests.listener;

import com.doge.quests.challenge.ChallengeDispatcher;
import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.hud.QuestProgressHudManager;
import com.doge.quests.model.QuestAction;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.WorldMapTracker;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Detects zone transitions by polling player.getWorldMapTracker().getCurrentZone() each tick.
 * Dispatches EXPLORE once per zone transition so players can progress EXPLORE objectives
 * every time they enter a zone, not just on first discovery.
 */
public class ExploreListener extends EntityTickingSystem<EntityStore> {

    private static final Logger LOG = Logger.getLogger("DogeQuests");

    private static final String INSTANCE_PREFIX = "instance-";
    private static final String UUID_PATTERN =
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    /** Strips any "instance-" prefix and trailing UUID suffix from raw zone names. */
    private static String extractZoneName(String raw) {
        String s = raw;
        if (s.startsWith(INSTANCE_PREFIX)) s = s.substring(INSTANCE_PREFIX.length());
        if (s.length() > 37) {
            String suffix = s.substring(s.length() - 36);
            if (suffix.matches(UUID_PATTERN)) s = s.substring(0, s.length() - 37);
        }
        return s;
    }

    private final ActionDispatcher     dispatcher;
    private final ChallengeDispatcher  challengeDispatcher;
    private final QuestProgressHudManager hudManager;

    /** Last known zone name per player — used to detect transitions. */
    private final Map<UUID, String> lastZone = new ConcurrentHashMap<>();

    public ExploreListener(ActionDispatcher dispatcher, ChallengeDispatcher challengeDispatcher,
                           QuestProgressHudManager hudManager) {
        this.dispatcher          = dispatcher;
        this.challengeDispatcher = challengeDispatcher;
        this.hudManager          = hudManager;
    }

    @Override
    public Query<EntityStore> getQuery() {
        return PlayerRef.getComponentType();
    }

    @Override
    public void tick(float deltaTime, int entityIndex,
                     ArchetypeChunk<EntityStore> chunk,
                     Store<EntityStore> store,
                     CommandBuffer<EntityStore> buffer) {

        PlayerRef playerRef = chunk.getComponent(entityIndex, PlayerRef.getComponentType());
        if (playerRef == null) return;

        Player player = chunk.getComponent(entityIndex, Player.getComponentType());
        if (player == null) return;

        WorldMapTracker tracker = player.getWorldMapTracker();
        if (tracker == null) return;

        WorldMapTracker.ZoneDiscoveryInfo zoneInfo = tracker.getCurrentZone();
        if (zoneInfo == null) return;

        String rawZone = zoneInfo.zoneName();
        if (rawZone == null || rawZone.isBlank()) return;

        String zoneName = extractZoneName(rawZone);
        if (zoneName.isBlank()) return;

        UUID uuid = playerRef.getUuid();
        String prev = lastZone.put(uuid, zoneName);

        if (!zoneName.equals(prev)) {
            LOG.log(Level.INFO, "[DogeQuests] Player " + uuid + " entered zone=\"" + zoneName
                + "\" (raw=\"" + rawZone + "\")");
            dispatcher.dispatch(uuid, QuestAction.EXPLORE, zoneName);
            challengeDispatcher.dispatch(uuid, QuestAction.EXPLORE, zoneName);
            if (hudManager != null) hudManager.refresh(uuid);
        }
    }

    /** Call on player disconnect to free memory. */
    public void removePlayer(UUID uuid) {
        lastZone.remove(uuid);
    }
}
