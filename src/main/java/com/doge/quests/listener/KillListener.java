package com.doge.quests.listener;

import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.model.QuestAction;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/**
 * Fires when an entity receives a {@link DeathComponent} (i.e. dies).
 *
 * <p>Uses {@link Damage#getSource()} to determine the attacker. If the
 * attacker entity has a {@link PlayerRef} component, the kill is credited
 * to that player.
 *
 * <p>The quest target should match the entity type ID of the killed entity.
 *
 * TODO: Confirm the exact entity-type ID accessor on the dying entity's
 *       archetype/components once the Hytale entity-type API is stable.
 *       Replace {@code "unknown"} below with {@code dyingEntity.getTypeId()} or
 *       equivalent when available.
 */
public class KillListener extends EntityEventSystem<EntityStore, DeathComponent> {

    private final ActionDispatcher dispatcher;

    public KillListener(ActionDispatcher dispatcher) {
        // DeathComponent is both an EcsEvent and a Component — listen for it as an event
        // by treating component addition as the trigger via EntityEventSystem.
        // TODO: Verify DeathComponent can be used directly as the EventType here,
        //       or use a dedicated EntityKilledEvent if one is added in a future API version.
        super(DeathComponent.class);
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
                       DeathComponent event) {
        Damage deathInfo = event.getDeathInfo();
        if (deathInfo == null || deathInfo.getSource() == null) return;

        // Resolve the attacker entity ref from the damage source
        // TODO: deathInfo.getSource() returns Damage.Source — call .getAttackerRef() or
        //       equivalent to get the attacker's Ref<EntityStore>, then look up their PlayerRef.
        //
        // Example (adjust method name once confirmed):
        //   Ref<EntityStore> attackerRef = deathInfo.getSource().getAttackerRef();
        //   PlayerRef killerRef = store.getComponent(attackerRef, PlayerRef.getComponentType());
        //   if (killerRef == null) return;
        //
        //   String entityTypeId = ...; // killed entity's type ID
        //   dispatcher.dispatch(killerRef.getUuid(), QuestAction.KILL, entityTypeId);
    }
}
