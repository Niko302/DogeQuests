package com.doge.quests.antiabuse;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory tracker for player-placed blocks.
 * Used by the natural-blocks anti-abuse check: if a player placed a block,
 * breaking it should not count towards BREAK quest objectives.
 *
 * <p>Uses "x:y:z" as the position key. This is intentionally world-agnostic
 * for simplicity; cross-world coordinate collisions are astronomically unlikely
 * in a quest context.
 */
public class PlacedBlockTracker {

    private static final PlacedBlockTracker INSTANCE = new PlacedBlockTracker();

    /** position key → epoch-millis when the block was placed */
    private final Map<String, Long> placedAt = new ConcurrentHashMap<>();

    private PlacedBlockTracker() {}

    public static PlacedBlockTracker getInstance() {
        return INSTANCE;
    }

    /** Record that a player placed a block at the given position. */
    public void recordPlace(int x, int y, int z) {
        placedAt.put(key(x, y, z), System.currentTimeMillis());
    }

    /**
     * Remove a tracked position (call when the block is broken, regardless of
     * whether the break counts for a quest, so the map stays lean).
     */
    public void removeBlock(int x, int y, int z) {
        placedAt.remove(key(x, y, z));
    }

    /**
     * Returns {@code true} if a player placed a block here and it is still
     * within the anti-abuse age window.
     *
     * @param ageSeconds how long the block stays "protected" after being placed.
     *                   {@code 0} means it never expires (permanently blocked).
     */
    public boolean wasPlayerPlaced(int x, int y, int z, int ageSeconds) {
        Long ts = placedAt.get(key(x, y, z));
        if (ts == null) return false;
        if (ageSeconds <= 0) return true; // 0 = never expires
        long elapsedSeconds = (System.currentTimeMillis() - ts) / 1000L;
        return elapsedSeconds < ageSeconds;
    }

    /**
     * Evict entries older than {@code maxAgeSeconds}.
     * Call this periodically (e.g. once per minute) to prevent unbounded growth.
     */
    public void cleanup(int maxAgeSeconds) {
        long cutoff = System.currentTimeMillis() - (maxAgeSeconds * 1000L);
        Iterator<Map.Entry<String, Long>> it = placedAt.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() < cutoff) it.remove();
        }
    }

    /** Number of currently tracked positions (for diagnostics). */
    public int size() {
        return placedAt.size();
    }

    private static String key(int x, int y, int z) {
        return x + ":" + y + ":" + z;
    }
}
