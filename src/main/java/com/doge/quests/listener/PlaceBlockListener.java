package com.doge.quests.listener;

import com.doge.quests.antiabuse.PlacedBlockTracker;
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
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/**
 * Fires on every block placement. The target used for quest matching is the
 * item ID from the player's hand (the item that became the placed block).
 */
public class PlaceBlockListener extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

    private final ActionDispatcher    dispatcher;
    private final ChallengeDispatcher challengeDispatcher;
    private final QuestProgressHudManager hudManager;

    public PlaceBlockListener(ActionDispatcher dispatcher, ChallengeDispatcher challengeDispatcher,
                              QuestProgressHudManager hudManager) {
        super(PlaceBlockEvent.class);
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
                       PlaceBlockEvent event) {
        PlayerRef playerRef = chunk.getComponent(entityIndex, PlayerRef.getComponentType());
        if (playerRef == null) return;

        if (hudManager != null) {
            Player player = store.getComponent(playerRef.getReference(), Player.getComponentType());
            if (player != null) hudManager.ensureRegistered(player, playerRef);
        }

        if (event.getItemInHand() == null || event.getItemInHand().isEmpty()) return;

        String itemId = event.getItemInHand().getItemId();

        // Record position for natural-blocks anti-abuse (BREAK objectives check this)
        var target = event.getTargetBlock();
        if (target != null) {
            PlacedBlockTracker.getInstance().recordPlace(target.getX(), target.getY(), target.getZ());
        }

        dispatcher.dispatch(playerRef.getUuid(), QuestAction.PLACE, itemId);
        challengeDispatcher.dispatch(playerRef.getUuid(), QuestAction.PLACE, itemId);
    }
}
