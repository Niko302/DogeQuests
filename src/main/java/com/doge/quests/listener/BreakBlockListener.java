package com.doge.quests.listener;

import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.model.QuestAction;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/**
 * Fires on every block break. Extracts the breaking player and dispatches
 * a BREAK action to {@link ActionDispatcher}.
 */
public class BreakBlockListener extends EntityEventSystem<EntityStore, BreakBlockEvent> {

    private final ActionDispatcher dispatcher;

    public BreakBlockListener(ActionDispatcher dispatcher) {
        super(BreakBlockEvent.class);
        this.dispatcher = dispatcher;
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

        String blockId = event.getBlockType().getId();
        dispatcher.dispatch(playerRef.getUuid(), QuestAction.BREAK, blockId);
    }
}
