package com.doge.quests.command;

import com.doge.quests.editor.QuestEditorManager;
import com.doge.quests.gui.native_.QuestNativeGuiManager;
import com.doge.quests.hud.QuestProgressHudManager;
import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
import com.doge.quests.model.QuestType;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationManager;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.permissions.PermissionsModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * /quest — opens the quest list GUI (or sends chat output if DogeGui is not installed).
 */
public class QuestCommand extends AbstractPlayerCommand {

    private final List<Quest> quests;
    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;
    private final QuestNativeGuiManager guiManager;
    private final QuestRotationManager rotationManager;
    private final QuestEditorManager editorManager;
    private final QuestProgressHudManager hudManager;

    public QuestCommand(List<Quest> quests, ProgressTracker progressTracker,
                        QuestAcceptStore acceptStore, QuestNativeGuiManager guiManager,
                        QuestRotationManager rotationManager, QuestEditorManager editorManager,
                        QuestProgressHudManager hudManager) {
        super("quest", "View your active quests");
        this.quests = quests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.guiManager = guiManager;
        this.rotationManager = rotationManager;
        this.editorManager = editorManager;
        this.hudManager = hudManager;
        this.addAliases("quests");
        this.setAllowsExtraArguments(true);
        this.requirePermission("dogequests.open");
    }

    @Override
    protected boolean canGeneratePermission() {
        return false;
    }

    @Override
    protected void execute(@Nonnull CommandContext context,
                           @Nonnull Store<EntityStore> store,
                           @Nonnull Ref<EntityStore> ref,
                           @Nonnull PlayerRef playerRef,
                           @Nonnull World world) {

        // Parse optional tab argument: /quest [leaderboard | create]
        String input = context.getInputString().trim();
        String[] args = input.split("\\s+");
        String activeTab = "quests";
        if (args.length >= 2) {
            switch (args[1].toLowerCase()) {
                case "leaderboard", "lb" -> activeTab = "leaderboard";
                case "create", "editor"  -> {
                    // Open the quest editor for admins
                    if (editorManager != null && editorManager.isAvailable()) {
                        com.hypixel.hytale.server.core.entity.entities.Player p =
                            store.getComponent(ref, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
                        if (p != null && PermissionsModule.get() != null && PermissionsModule.get().hasPermission(playerRef.getUuid(), "dogequests.admin")) {
                            editorManager.getOrCreateSession(playerRef.getUuid())
                                .updateContext(store, ref, playerRef, world);
                            editorManager.openHome(playerRef, store, ref, world);
                            return;
                        }
                    }
                    playerRef.sendMessage(Message.raw("You need dogequests.admin to use the editor.").color(Color.RED));
                    return;
                }
                case "togglehud" -> {
                    if (hudManager != null) {
                        boolean nowVisible = hudManager.toggle(playerRef.getUuid());
                        playerRef.sendMessage(Message.raw("Quest HUD " + (nowVisible ? "enabled" : "disabled") + ".").color(Color.YELLOW));
                    }
                    return;
                }
                case "challenges" -> {
                    if (guiManager.isAvailable()) {
                        String catId = args.length >= 3 ? args[2] : null;
                        guiManager.openChallengesGui(playerRef, store, catId);
                    }
                    return;
                }
                case "claimchallenge" -> {
                    if (args.length >= 3 && guiManager.isAvailable()) {
                        guiManager.claimChallenge(playerRef, store, args[2]);
                    }
                    return;
                }
                default -> activeTab = "quests";
            }
        }

        if (guiManager.isAvailable()) {
            guiManager.openQuestListGui(playerRef, store, activeTab);
            return;
        }

        // Chat fallback when DogeGui is not installed
        UUID playerUUID = playerRef.getUuid();
        Set<String> accepted = acceptStore.getAcceptedQuestIds(playerUUID);

        List<Quest> activeQuests = quests.stream()
            .filter(q -> accepted.contains(q.getId()))
            .filter(q -> !progressTracker.hasClaimedReward(q.getId(), playerUUID))
            .toList();

        if (activeQuests.isEmpty()) {
            playerRef.sendMessage(Message.raw("You have no active quests. Find a quest NPC to get started!").color(Color.GRAY));
            return;
        }

        playerRef.sendMessage(Message.raw("=== Your Active Quests ===").color(new Color(0xFFAA00)));

        for (Quest quest : activeQuests) {
            boolean complete = progressTracker.isQuestComplete(quest, playerUUID);

            // Quest name
            playerRef.sendMessage(Message.raw(quest.getDisplayName())
                .color(new Color(Integer.parseInt(quest.getNameColor().substring(1), 16))));

            // Description
            if (!quest.getDescription().isEmpty()) {
                playerRef.sendMessage(Message.raw("  " + quest.getDescription()).color(new Color(0xBBBBBB)));
            }

            // Complete notice
            if (complete) {
                playerRef.sendMessage(Message.raw("  Return to the NPC to claim your reward!").color(Color.GREEN));
            }

            // Objectives
            for (QuestObjective obj : quest.getObjectives()) {
                int current = quest.getType() == QuestType.GLOBAL
                    ? progressTracker.getGlobalProgress(quest.getId(), obj.getId())
                    : progressTracker.getIndividualProgress(playerUUID, quest.getId(), obj.getId());
                boolean done = current >= obj.getAmount();
                playerRef.sendMessage(
                    Message.raw("  > " + obj.getDescription() + ":  " + current + " / " + obj.getAmount())
                           .color(done ? Color.GREEN : Color.GRAY));
            }

            // Contribution (GLOBAL)
            if (quest.getType() == QuestType.GLOBAL) {
                int contribution = progressTracker.getParticipation(quest.getId(), playerUUID);
                playerRef.sendMessage(
                    Message.raw("  > Your contribution:  " + contribution + " / " + quest.getParticipationMin())
                           .color(contribution >= quest.getParticipationMin() ? Color.GREEN : Color.GRAY));
            }

            // Rewards
            playerRef.sendMessage(Message.raw("  Rewards").color(Color.LIGHT_GRAY));
            for (QuestReward r : quest.getRewards()) {
                playerRef.sendMessage(Message.raw("  +  " + r.getDisplay()).color(new Color(0x00FFFF)));
            }

            // Rotation countdown
            String timeLeft = rotationManager != null ? rotationManager.getTimeRemainingText(quest.getId()) : null;
            if (timeLeft != null) {
                playerRef.sendMessage(Message.raw("  Resets in " + timeLeft).color(Color.GRAY));
            }
        }
    }
}
