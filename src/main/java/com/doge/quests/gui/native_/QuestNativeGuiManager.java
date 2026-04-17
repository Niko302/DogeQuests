package com.doge.quests.gui.native_;

import com.doge.quests.challenge.Challenge;
import com.doge.quests.challenge.ChallengeCategory;
import com.doge.quests.challenge.ChallengeProgressStore;
import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestReward;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationManager;
import com.doge.quests.sound.QuestSoundPlayer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.console.ConsoleSender;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.List;

/**
 * Manages the player-facing quest GUIs using the native Hytale UI system.
 * Drop-in replacement for the old DogeGui-based QuestGuiManager.
 */
public class QuestNativeGuiManager {

    private final List<Quest> quests;
    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;
    private QuestRotationManager rotationManager;
    private final List<QuestReward> monthlyTopRewards;
    private List<ChallengeCategory> challengeCategories;
    private final ChallengeProgressStore challengeProgressStore;

    public QuestNativeGuiManager(List<Quest> quests, ProgressTracker progressTracker,
                                 QuestAcceptStore acceptStore, QuestRotationManager rotationManager,
                                 List<QuestReward> monthlyTopRewards,
                                 List<ChallengeCategory> challengeCategories,
                                 ChallengeProgressStore challengeProgressStore) {
        this.quests = quests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.rotationManager = rotationManager;
        this.monthlyTopRewards = monthlyTopRewards;
        this.challengeCategories = challengeCategories;
        this.challengeProgressStore = challengeProgressStore;
    }

    public boolean isAvailable() { return true; }

    public void setRotationManager(QuestRotationManager rotationManager) {
        this.rotationManager = rotationManager;
    }

    public void setChallengeCategories(List<ChallengeCategory> categories) {
        this.challengeCategories = categories;
    }

    // ── Public open methods (same API as old QuestGuiManager) ─────────────────

    public void openAcceptGui(PlayerRef playerRef, Store<EntityStore> store, Quest quest) {
        Ref<EntityStore> ref = playerRef.getReference();
        openPage(ref, store, new QuestAcceptPage(playerRef, quest, acceptStore, rotationManager));
    }

    public void openClaimGui(PlayerRef playerRef, Store<EntityStore> store, Quest quest) {
        Ref<EntityStore> ref = playerRef.getReference();
        openPage(ref, store, new QuestClaimPage(playerRef, quest, progressTracker));
    }

    public void openQuestListGui(PlayerRef playerRef, Store<EntityStore> store) {
        openQuestListGui(playerRef, store, "quests");
    }

    public void openQuestListGui(PlayerRef playerRef, Store<EntityStore> store, String activeTab) {
        Ref<EntityStore> ref = playerRef.getReference();
        progressTracker.recordPlayerName(playerRef.getUuid(), playerRef.getUsername());
        switch (activeTab) {
            case "leaderboard" -> openLeaderboard(playerRef, ref, store);
            case "challenges"  -> openChallengesHome(playerRef, ref, store);
            default            -> openQuestList(playerRef, ref, store);
        }
    }

    public void openChallengesGui(PlayerRef playerRef, Store<EntityStore> store, String categoryId) {
        Ref<EntityStore> ref = playerRef.getReference();
        if (categoryId == null || categoryId.isEmpty()) {
            openChallengesHome(playerRef, ref, store);
        } else {
            openCategory(playerRef, ref, store, categoryId);
        }
    }

    public void claimChallenge(PlayerRef playerRef, Store<EntityStore> store, String challengeId) {
        Ref<EntityStore> ref = playerRef.getReference();
        ChallengeCategory foundCat = null;
        Challenge found = null;
        outer:
        for (ChallengeCategory cat : challengeCategories) {
            for (Challenge ch : cat.getChallenges()) {
                if (ch.getId().equals(challengeId)) {
                    found = ch;
                    foundCat = cat;
                    break outer;
                }
            }
        }
        if (found == null || foundCat == null) return;
        claimChallengeInternal(playerRef, ref, store, challengeId, foundCat);
    }

    // ── Internal navigation (called by pages) ─────────────────────────────────

    void openQuestList(PlayerRef playerRef, Ref<EntityStore> ref, Store<EntityStore> store) {
        openPage(ref, store, new QuestMainPage(playerRef, this, quests,
            progressTracker, acceptStore, rotationManager));
    }

    void openLeaderboard(PlayerRef playerRef, Ref<EntityStore> ref, Store<EntityStore> store) {
        openPage(ref, store, new QuestLeaderboardPage(playerRef, this,
            progressTracker, monthlyTopRewards));
    }

    void openChallengesHome(PlayerRef playerRef, Ref<EntityStore> ref, Store<EntityStore> store) {
        openPage(ref, store, new QuestChallengesHomePage(playerRef, this, challengeCategories));
    }

    void openCategory(PlayerRef playerRef, Ref<EntityStore> ref, Store<EntityStore> store,
                      String categoryId) {
        ChallengeCategory cat = challengeCategories.stream()
            .filter(c -> c.getId().equals(categoryId))
            .findFirst().orElse(null);
        if (cat == null) return;
        openPage(ref, store, new QuestCategoryPage(playerRef, this, cat, challengeProgressStore));
    }

    void claimChallengeInternal(PlayerRef playerRef, Ref<EntityStore> ref, Store<EntityStore> store,
                                String challengeId, ChallengeCategory cat) {
        Challenge ch = cat.getChallenges().stream()
            .filter(c -> c.getId().equals(challengeId))
            .findFirst().orElse(null);
        if (ch == null) return;

        if (!challengeProgressStore.hasClaimed(challengeId, playerRef.getUuid())
                && challengeProgressStore.isComplete(ch, playerRef.getUuid())) {
            challengeProgressStore.markClaimed(challengeId, playerRef.getUuid());
            QuestSoundPlayer.playComplete(playerRef);
            String username = playerRef.getUsername();
            for (QuestReward reward : ch.getRewards()) {
                CommandManager.get().handleCommand(ConsoleSender.INSTANCE,
                    reward.getCommand().replace("%player%", username));
            }
        }

        // Re-open the category to reflect new state
        openPage(ref, store, new QuestCategoryPage(playerRef, this, cat, challengeProgressStore));
    }

    // ── Reward execution (static utility) ─────────────────────────────────────

    public static void executeRewards(PlayerRef playerRef, Quest quest) {
        String username = playerRef.getUsername();
        for (QuestReward reward : quest.getRewards()) {
            CommandManager.get().handleCommand(ConsoleSender.INSTANCE,
                reward.getCommand().replace("%player%", username));
        }
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    private static void openPage(Ref<EntityStore> ref, Store<EntityStore> store,
                                 com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage page) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) {
            player.getPageManager().openCustomPage(ref, store, page);
        }
    }
}
