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
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/**
 * Fires on every block break. Extracts the breaking player and dispatches
 * a BREAK action to {@link ActionDispatcher}.
 */
public class BreakBlockListener extends EntityEventSystem<EntityStore, BreakBlockEvent> {

    private final ActionDispatcher     dispatcher;
    private final ChallengeDispatcher  challengeDispatcher;
    private final QuestProgressHudManager hudManager;

    public BreakBlockListener(ActionDispatcher dispatcher, ChallengeDispatcher challengeDispatcher,
                              QuestProgressHudManager hudManager) {
        super(BreakBlockEvent.class);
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
                       BreakBlockEvent event) {
        PlayerRef playerRef = chunk.getComponent(entityIndex, PlayerRef.getComponentType());
        if (playerRef == null) return;

        if (hudManager != null) {
            Player player = store.getComponent(playerRef.getReference(), Player.getComponentType());
            if (player != null) hudManager.ensureRegistered(player, playerRef);
        }

        String blockId = event.getBlockType().getId();

        // Remove position from placed-block tracker (block no longer exists),
        // and pass coords so the dispatcher can run the natural-blocks anti-abuse check.
        var target = event.getTargetBlock();
        if (target != null) {
            int x = target.getX(), y = target.getY(), z = target.getZ();
            PlacedBlockTracker.getInstance().removeBlock(x, y, z);
            dispatcher.dispatch(playerRef.getUuid(), QuestAction.BREAK, blockId, x, y, z);
            challengeDispatcher.dispatch(playerRef.getUuid(), QuestAction.BREAK, blockId);
        } else {
            dispatcher.dispatch(playerRef.getUuid(), QuestAction.BREAK, blockId);
            challengeDispatcher.dispatch(playerRef.getUuid(), QuestAction.BREAK, blockId);
        }
    }
}
