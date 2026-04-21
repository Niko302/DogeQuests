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
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Samples player position every tick to accumulate horizontal distance walked/swum.
 * Dispatches WALK or SWIM with target "blocks" for each whole block traveled.
 */
public class WalkSwimListener extends EntityTickingSystem<EntityStore> {

    private final ActionDispatcher    dispatcher;
    private final ChallengeDispatcher challengeDispatcher;
    private final QuestProgressHudManager hudManager;

    // Stores [x, z] of last position per player
    private final Map<UUID, double[]> lastPos   = new ConcurrentHashMap<>();
    private final Map<UUID, Double>   walkAccum = new ConcurrentHashMap<>();
    private final Map<UUID, Double>   swimAccum = new ConcurrentHashMap<>();

    public WalkSwimListener(ActionDispatcher dispatcher, ChallengeDispatcher challengeDispatcher,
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

        TransformComponent transform = chunk.getComponent(entityIndex, TransformComponent.getComponentType());
        if (transform == null) return;

        MovementStatesComponent movComp = chunk.getComponent(entityIndex, MovementStatesComponent.getComponentType());
        if (movComp == null) return;

        var states = movComp.getMovementStates();
        if (states == null) return;

        boolean isSwimming = states.swimming || states.inFluid;
        boolean isWalking  = !isSwimming && (states.walking || states.running || states.sprinting) && states.onGround;

        UUID uuid = playerRef.getUuid();

        if (!isSwimming && !isWalking) {
            lastPos.remove(uuid);
            return;
        }

        var pos = transform.getPosition();
        double cx = pos.getX();
        double cz = pos.getZ();

        double[] prev = lastPos.get(uuid);
        if (prev == null) {
            lastPos.put(uuid, new double[]{cx, cz});
            return;
        }

        double dx   = cx - prev[0];
        double dz   = cz - prev[1];
        double dist = Math.sqrt(dx * dx + dz * dz);

        // Guard against teleport jumps (> 10 blocks per tick is unrealistic)
        if (dist > 10.0) {
            lastPos.put(uuid, new double[]{cx, cz});
            return;
        }

        lastPos.put(uuid, new double[]{cx, cz});

        if (isSwimming) {
            double accum = swimAccum.getOrDefault(uuid, 0.0) + dist;
            int whole = (int) accum;
            swimAccum.put(uuid, accum - whole);
            for (int i = 0; i < whole; i++) {
                dispatcher.dispatch(uuid, QuestAction.SWIM, "blocks");
                challengeDispatcher.dispatch(uuid, QuestAction.SWIM, "blocks");
            }
            if (whole > 0 && hudManager != null) hudManager.refresh(uuid);
        } else {
            double accum = walkAccum.getOrDefault(uuid, 0.0) + dist;
            int whole = (int) accum;
            walkAccum.put(uuid, accum - whole);
            for (int i = 0; i < whole; i++) {
                dispatcher.dispatch(uuid, QuestAction.WALK, "blocks");
                challengeDispatcher.dispatch(uuid, QuestAction.WALK, "blocks");
            }
            if (whole > 0 && hudManager != null) hudManager.refresh(uuid);
        }
    }

    /** Call when a player disconnects to free memory. */
    public void removePlayer(UUID uuid) {
        lastPos.remove(uuid);
        walkAccum.remove(uuid);
        swimAccum.remove(uuid);
    }
}
