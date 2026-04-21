package com.doge.quests.listener;

import com.doge.quests.challenge.ChallengeDispatcher;
import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.hud.QuestProgressHudManager;
import com.doge.quests.model.QuestAction;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.DiscoverZoneEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

public class ExploreListener extends EntityEventSystem<EntityStore, DiscoverZoneEvent> {

    private final ActionDispatcher    dispatcher;
    private final ChallengeDispatcher challengeDispatcher;
    private final QuestProgressHudManager hudManager;

    public ExploreListener(ActionDispatcher dispatcher, ChallengeDispatcher challengeDispatcher,
                           QuestProgressHudManager hudManager) {
        super(DiscoverZoneEvent.class);
        this.dispatcher          = dispatcher;
        this.challengeDispatcher = challengeDispatcher;
        this.hudManager          = hudManager;
    }

    @Override
    public Query<EntityStore> getQuery() {
        return Query.any();
    }

    @Override
    public void handle(int entityIndex,
                       ArchetypeChunk<EntityStore> chunk,
                       Store<EntityStore> store,
                       CommandBuffer<EntityStore> buffer,
                       DiscoverZoneEvent event) {
        PlayerRef playerRef = chunk.getComponent(entityIndex, PlayerRef.getComponentType());
        if (playerRef == null) return;

        String zoneName = event.getDiscoveryInfo().zoneName();
        if (zoneName == null || zoneName.isBlank()) return;

        if (hudManager != null) {
            Player player = store.getComponent(playerRef.getReference(), Player.getComponentType());
            if (player != null) hudManager.ensureRegistered(player, playerRef);
        }

        dispatcher.dispatch(playerRef.getUuid(), QuestAction.EXPLORE, zoneName);
        challengeDispatcher.dispatch(playerRef.getUuid(), QuestAction.EXPLORE, zoneName);
        if (hudManager != null) hudManager.refresh(playerRef.getUuid());
    }
}
