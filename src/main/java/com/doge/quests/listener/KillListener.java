package com.doge.quests.listener;

import com.doge.quests.challenge.ChallengeDispatcher;
import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.hud.QuestProgressHudManager;
import com.doge.quests.model.QuestAction;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefChangeSystem;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.entities.NPCEntity;

import javax.annotation.Nonnull;

/**
 * Fires when a DeathComponent is added to an NPC entity.
 * Resolves the killer and dispatches a KILL action if the killer is a player.
 *
 * Pattern mirrors HytaleJobs' KillListener (RefChangeSystem on DeathComponent).
 */
public class KillListener extends RefChangeSystem<EntityStore, DeathComponent> {

    private final ActionDispatcher    dispatcher;
    private final ChallengeDispatcher challengeDispatcher;
    private final QuestProgressHudManager hudManager;

    public KillListener(ActionDispatcher dispatcher, ChallengeDispatcher challengeDispatcher,
                        QuestProgressHudManager hudManager) {
        this.dispatcher          = dispatcher;
        this.challengeDispatcher = challengeDispatcher;
        this.hudManager          = hudManager;
    }

    @Nonnull
    @Override
    public ComponentType<EntityStore, DeathComponent> componentType() {
        return DeathComponent.getComponentType();
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        // Only watch NPC entities — ignores blocks, projectiles, etc.
        return NPCEntity.getComponentType();
    }

    @Override
    public void onComponentAdded(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull DeathComponent deathComponent,
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {

        NPCEntity npc = store.getComponent(ref, NPCEntity.getComponentType());
        if (npc == null) return;

        String mobId = npc.getNPCTypeId();
        if (mobId == null) return;

        Damage deathInfo = deathComponent.getDeathInfo();
        if (deathInfo == null) return;

        // Only credit player kills — ignore environmental damage
        Damage.Source source = deathInfo.getSource();
        if (!(source instanceof Damage.EntitySource entitySource)) return;

        Ref<EntityStore> killerRef = entitySource.getRef();
        if (killerRef == null || !killerRef.isValid()) return;

        // Confirm the killer is an actual player (not another NPC)
        Player killer = store.getComponent(killerRef, Player.getComponentType());
        PlayerRef killerPlayerRef = store.getComponent(killerRef, PlayerRef.getComponentType());
        if (killer == null || killerPlayerRef == null) return;

        if (hudManager != null) hudManager.ensureRegistered(killer, killerPlayerRef);

        dispatcher.dispatch(killerPlayerRef.getUuid(), QuestAction.KILL, mobId);
        challengeDispatcher.dispatch(killerPlayerRef.getUuid(), QuestAction.KILL, mobId);
    }

    @Override
    public void onComponentSet(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull DeathComponent oldComponent,
            @Nonnull DeathComponent newComponent,
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        // Not needed — kills only fire onComponentAdded
    }

    @Override
    public void onComponentRemoved(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull DeathComponent deathComponent,
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        // Not needed
    }
}
