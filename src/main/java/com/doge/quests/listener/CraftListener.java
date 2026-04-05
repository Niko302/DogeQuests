package com.doge.quests.listener;

import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.model.QuestAction;
import com.hypixel.hytale.server.core.event.events.player.PlayerCraftEvent;

import java.util.function.Consumer;

/**
 * Fires when a player completes a crafting recipe.
 *
 * <p>Registration (via registerGlobal in the plugin):
 * <pre>
 *   getEventRegistry().registerGlobal(PlayerCraftEvent.class, new CraftListener(dispatcher));
 * </pre>
 *
 * <p>The quest target must match the recipe ID (e.g. {@code "pickaxe_iron"}).
 */
public class CraftListener implements Consumer<PlayerCraftEvent> {

    private final ActionDispatcher dispatcher;

    public CraftListener(ActionDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    @Override
    public void accept(PlayerCraftEvent event) {
        if (event.getCraftedRecipe() == null) return;

        String recipeId = event.getCraftedRecipe().getId();
        dispatcher.dispatch(
            event.getPlayer().getPlayerRef().getUuid(),
            QuestAction.CRAFT,
            recipeId
        );
    }
}
