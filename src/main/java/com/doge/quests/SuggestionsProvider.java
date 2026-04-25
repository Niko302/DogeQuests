package com.doge.quests;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Implemented by DogeSuggestions and registered via {@link Registry#set}. */
public interface SuggestionsProvider {

    void openHome(PlayerRef playerRef, Store<EntityStore> store, Ref<EntityStore> ref);

    /** Sets the pending back-callback for the player then opens the home page. */
    default void openHome(PlayerRef playerRef, Store<EntityStore> store, Ref<EntityStore> ref,
                          Runnable onBack) {
        PendingCallback.set(playerRef.getUuid(), onBack);
        openHome(playerRef, store, ref);
    }

    /** Side-channel for passing the back-callback to SuggestHomeGui without an anonymous class. */
    final class PendingCallback {
        private static final ConcurrentHashMap<UUID, Runnable> MAP = new ConcurrentHashMap<>();
        public static void set(UUID uuid, Runnable cb) {
            if (cb != null) MAP.put(uuid, cb); else MAP.remove(uuid);
        }
        public static Runnable take(UUID uuid) { return MAP.remove(uuid); }
    }

    final class Registry {
        private Registry() {}
        private static SuggestionsProvider instance;
        public static void set(SuggestionsProvider p) { instance = p; }
        public static SuggestionsProvider get()       { return instance; }
    }
}
