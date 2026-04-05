package com.doge.quests.listener;

import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.model.QuestAction;

/**
 * Listener for fishing actions (FISH quest objectives).
 *
 * TODO: Wire up to the correct Hytale fishing event once it is available in
 *       the server API. Possible candidates:
 *       - A dedicated {@code FishingEvent} if added in a future API version
 *       - {@code LivingEntityUseBlockEvent} filtered to fishing-rod + water block
 *
 * Example implementation once the event is known:
 * <pre>{@code
 * // Register in DogeQuestsPlugin.start():
 * this.getEventRegistry().registerGlobal(FishingEvent.class, event -> {
 *     dispatcher.dispatch(
 *         event.getPlayer().getPlayerRef().getUuid(),
 *         QuestAction.FISH,
 *         event.getCaughtFishType()   // fish entity type ID
 *     );
 * });
 * }</pre>
 *
 * The quest target should match the caught fish entity type ID (e.g. {@code "fish_salmon"}).
 */
public class FishListener {

    private final ActionDispatcher dispatcher;

    public FishListener(ActionDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    // Registration and handler implemented once the fishing event API is available.
}
