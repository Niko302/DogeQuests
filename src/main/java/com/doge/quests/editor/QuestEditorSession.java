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

    public enum Screen { HOME, FILE, QUEST, OBJ_ACTION, OBJ_TARGET }

    // ── Navigation state ─────────────────────────────────────────────────────

    public Screen screen       = Screen.HOME;
    public String currentFileId;
    public int    currentQuestIdx = -1;   // -1 = new quest

    // ── All files loaded from disk (refreshed when home is opened) ───────────

    public List<FileDraft> fileDrafts;

    // ── Pending objective being built ─────────────────────────────────────────

    public ObjectiveDraft pendingObjective;
    public int            targetPage = 0;    // pagination in target picker
    public String         targetSearch = ""; // search filter in target picker

    // ── Pending reward being built ────────────────────────────────────────────

    public RewardDraft pendingReward;
    public boolean     awaitingRewardDisplay = false;  // second step of reward flow

    // ── Chat-input capture ────────────────────────────────────────────────────

    /** Which field we're waiting for input on, or {@code null} if not waiting. */
    public String awaitingChatInput;

    // ── GUI context stored for reopening after chat input ─────────────────────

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

    /** Update the stored GUI context (called on every command entry). */
    public void updateContext(Store<EntityStore> store, Ref<EntityStore> ref,
                              PlayerRef playerRef, World world) {
        this.store     = store;
        this.ref       = ref;
        this.playerRef = playerRef;
        this.world     = world;
    }
}
