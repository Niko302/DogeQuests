package com.doge.quests;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/** Implemented by DogeSuggestions and registered via {@link Registry#set}. */
public interface SuggestionsProvider {

    void openHome(PlayerRef playerRef, Store<EntityStore> store, Ref<EntityStore> ref);

    default void openHome(PlayerRef playerRef, Store<EntityStore> store, Ref<EntityStore> ref,
                          Runnable onBack) {
        openHome(playerRef, store, ref);
    }

    final class Registry {
        private Registry() {}
        private static SuggestionsProvider instance;
        public static void set(SuggestionsProvider p) { instance = p; }
        public static SuggestionsProvider get()       { return instance; }
    }
}
