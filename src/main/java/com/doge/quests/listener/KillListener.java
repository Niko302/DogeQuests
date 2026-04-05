package com.doge.quests.listener;

import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.model.QuestAction;

/**
 * Listener for kill actions (KILL quest objectives).
 *
 * TODO: Wire up to the correct Hytale kill/death event once confirmed.
 *       DeathComponent is NOT an EcsEvent so it cannot be used directly with
 *       EntityEventSystem. Possible approaches:
 *
 *       Option A — If a dedicated EntityKilledEvent / PlayerKillEvent is added
 *       to the API in a future version, register it via registerGlobal or
 *       EntityEventSystem as appropriate.
 *
 *       Option B — Use a RefChangeSystem that reacts to DeathComponent being
 *       added to an entity, then resolve the attacker via Damage.getSource().
 *
 * Example once event is available:
 * <pre>{@code
 * // In DogeQuestsPlugin.start():
 * this.getEventRegistry().registerGlobal(PlayerKillEvent.class, event -> {
 *     dispatcher.dispatch(
 *         event.getKiller().getPlayerRef().getUuid(),
 *         QuestAction.KILL,
 *         event.getKilledEntityTypeId()
 *     );
 * });
 * }</pre>
 */
public class KillListener {

    private final ActionDispatcher dispatcher;

    public KillListener(ActionDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    // Registration and handler implemented once the kill event API is confirmed.
}
