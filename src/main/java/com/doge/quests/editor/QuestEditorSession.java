package com.doge.quests.editor;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.List;

/**
 * Per-player mutable state for the in-game quest editor.
 */
public class QuestEditorSession {

    public enum Screen { HOME, FILE, QUEST, OBJ_ACTION, OBJ_TARGET, CHALLENGES_HOME, CATEGORY, CHALLENGE }

    // ── Navigation state ─────────────────────────────────────────────────────

    public Screen screen         = Screen.HOME;
    public String currentFileId;
    public int    currentQuestIdx = -1;

    // ── Challenge navigation state ────────────────────────────────────────────

    /** Whether the active editing context is a challenge (vs a rotation quest). */
    public boolean editingChallenge = false;
    public String  currentCategoryId;
    public int     currentChallengeIdx = -1;

    // ── All files / categories loaded from disk ────────────────────────────────

    public List<FileDraft>     fileDrafts;
    public List<CategoryDraft> categoryDrafts;

    // ── Pending objective being built ─────────────────────────────────────────

    public ObjectiveDraft pendingObjective;
    public int            targetPage    = 0;
    public String         targetSearch  = "";

    /** Index of the objective being replaced; -1 means "add new". */
    public int editingObjIdx = -1;

    /** When true the target picker should return to the obj-detail popup instead of the quest/challenge form. */
    public boolean  editObjDetail    = false;
    public Runnable objDetailOnClose = null;

    // ── Pending reward being built ────────────────────────────────────────────

    public RewardDraft pendingReward;
    public boolean     awaitingRewardDisplay = false;

    /** Index of the reward being replaced; -1 means "add new". */
    public int    editingRewIdx    = -1;
    public String editRewCmd       = null;
    public String editRewDisplay   = null;

    // ── Chat-input capture ────────────────────────────────────────────────────

    public String awaitingChatInput;

    // ── Icon picker state ─────────────────────────────────────────────────────

    /** Temporary icon selection from the icon picker; consumed in the editor GUI's build(). */
    public String pendingDisplayIcon = null;
    /** Which editor to return to after icon picker Confirm: "quest", "challenge", "category". */
    public String iconPickerContext  = null;

    // ── GUI context stored for reopening ──────────────────────────────────────

    public Store<EntityStore> store;
    public Ref<EntityStore>   ref;
    public PlayerRef          playerRef;
    public World              world;

    // ── Helpers ───────────────────────────────────────────────────────────────

    public FileDraft getCurrentFile() {
        if (currentFileId == null || fileDrafts == null) return null;
        for (FileDraft f : fileDrafts) {
            if (f.baseId.equals(currentFileId)) return f;
        }
        return null;
    }

    public QuestDraft getCurrentQuest() {
        FileDraft file = getCurrentFile();
        if (file == null) return null;
        if (currentQuestIdx < 0 || currentQuestIdx >= file.quests.size()) return null;
        return file.quests.get(currentQuestIdx);
    }

    public CategoryDraft getCurrentCategory() {
        if (currentCategoryId == null || categoryDrafts == null) return null;
        for (CategoryDraft c : categoryDrafts) {
            if (c.categoryId.equals(currentCategoryId)) return c;
        }
        return null;
    }

    public ChallengeDraft getCurrentChallenge() {
        CategoryDraft cat = getCurrentCategory();
        if (cat == null) return null;
        if (currentChallengeIdx < 0 || currentChallengeIdx >= cat.challenges.size()) return null;
        return cat.challenges.get(currentChallengeIdx);
    }

    public void updateContext(Store<EntityStore> store, Ref<EntityStore> ref,
                              PlayerRef playerRef, World world) {
        this.store     = store;
        this.ref       = ref;
        this.playerRef = playerRef;
        this.world     = world;
    }
}
