package com.doge.quests.listener;

import com.doge.quests.hud.QuestProgressHudManager;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefChangeSystem;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.concurrent.CompletableFuture;

public class PlayerJoinHudSystem extends RefChangeSystem<EntityStore, Player> {

    private final QuestProgressHudManager hudManager;

    public PlayerJoinHudSystem(QuestProgressHudManager hudManager) {
        this.hudManager = hudManager;
    }

    @Nonnull
    @Override
    public ComponentType<EntityStore, Player> componentType() {
        return Player.getComponentType();
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return Query.any();
    }

    @Override
    public void onComponentAdded(@Nonnull Ref<EntityStore> ref,
                                 @Nonnull Player player,
                                 @Nonnull Store<EntityStore> store,
                                 @Nonnull CommandBuffer<EntityStore> buffer) {
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (playerRef == null) return;
        hudManager.ensureRegistered(player, playerRef);
        CompletableFuture.runAsync(() -> hudManager.refresh(playerRef.getUuid()));
    }

    @Override
    public void onComponentSet(@Nonnull Ref<EntityStore> ref,
                               @Nonnull Player oldComponent,
                               @Nonnull Player newComponent,
                               @Nonnull Store<EntityStore> store,
                               @Nonnull CommandBuffer<EntityStore> buffer) {}

    @Override
    public void onComponentRemoved(@Nonnull Ref<EntityStore> ref,
                                   @Nonnull Player player,
                                   @Nonnull Store<EntityStore> store,
                                   @Nonnull CommandBuffer<EntityStore> buffer) {}
}
