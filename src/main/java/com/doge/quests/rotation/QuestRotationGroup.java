package com.doge.quests.rotation;

import com.doge.quests.model.Quest;

import java.util.List;

/**
 * Represents one NPC's full set of rotating quests.
 *
 * <p>All variants share the same {@code baseId} so that NPC links remain stable
 * across rotations. Only one variant (the active one) lives in the shared quests list
 * at any time.
 */
public class QuestRotationGroup {

    private final String baseId;
    private final boolean weekly;
    private final List<Quest> variants;

    public QuestRotationGroup(String baseId, boolean weekly, List<Quest> variants) {
        this.baseId = baseId;
        this.weekly = weekly;
        this.variants = List.copyOf(variants);
    }

    /** Stable NPC quest ID used in NPC links and progress storage. */
    public String getBaseId() {
        return baseId;
    }

    /** {@code true} for weekly rotation (Rewardo), {@code false} for daily. */
    public boolean isWeekly() {
        return weekly;
    }

    /** All quest variants for this group (always 7, or however many are configured). */
    public List<Quest> getVariants() {
        return variants;
    }
}
