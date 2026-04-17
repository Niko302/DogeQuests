package com.doge.quests.npc;

import com.doge.quests.gui.native_.QuestNativeGuiManager;
import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestReward;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestType;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationManager;
import com.doge.quests.sound.QuestSoundPlayer;
import com.electro.hycitizens.HyCitizensPlugin;
import com.electro.hycitizens.models.CitizenData;
import com.hypixel.hytale.common.plugin.PluginIdentifier;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.plugin.PluginManager;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.awt.Color;
import java.util.List;
import java.util.UUID;

/**
 * Registers with HyCitizens to handle citizen interact events.
 *
 * <p>On interact:
 * <ol>
 *   <li>If the player has an active binding session, link this citizen to the quest.</li>
 *   <li>If DogeGui is available: show quest accept GUI (first time) or quest list GUI (returning).</li>
 *   <li>Fallback: send progress via chat if DogeGui is not installed.</li>
 * </ol>
 *
 * <p>Does nothing if HyCitizens is not installed.
 */
public class NpcInteractionHandler {

    private final QuestRotationManager rotationManager;

    public NpcInteractionHandler(NpcBindManager bindManager,
                                 NpcLinkStore linkStore,
                                 ProgressTracker progressTracker,
                                 QuestAcceptStore acceptStore,
                                 QuestNativeGuiManager guiManager,
                                 QuestRotationManager rotationManager,
                                 List<Quest> quests) {
        this.rotationManager = rotationManager;

        PluginIdentifier hyCitizensId = new PluginIdentifier("com.electro", "HyCitizens");
        if (PluginManager.get().getPlugin(hyCitizensId) == null) {
            return;
        }

        HyCitizensPlugin.get().getCitizensManager().addCitizenInteractListener(event -> {
            CitizenData citizen = event.getCitizen();
            PlayerRef playerRef = event.getPlayer();
            UUID playerUUID = playerRef.getUuid();

            // ── Binding session: link this NPC to a quest ─────────────────────
            NpcBindManager.BindingSession session = bindManager.getActiveSession(playerUUID);
            if (session != null) {
                linkStore.link(citizen.getId(), session.quest.getId());
                bindManager.completeBinding(playerUUID);
                citizen.setForceFKeyInteractionText(true);
                refreshCitizen(citizen);
                playerRef.sendMessage(
                    Message.raw("Linked NPC \"" + citizen.getName() + "\" to quest \"" + session.quest.getId() + "\".")
                           .color(Color.GREEN));
                return;
            }

            // ── Normal interact: accept or show progress ──────────────────────
            String questId = linkStore.getQuestId(citizen.getId());
            if (questId == null) return;

            Quest quest = quests.stream()
                .filter(q -> q.getId().equals(questId))
                .findFirst()
                .orElse(null);
            if (quest == null) return;

            // Get store from the NPC's entity ref (same world as the player)
            var citizenRef = citizen.getNpcRef();
            Store<EntityStore> store = (citizenRef != null && citizenRef.isValid())
                ? citizenRef.getStore() : null;

            if (!acceptStore.hasAccepted(playerUUID, quest.getId())) {
                // First time: show accept GUI (or chat fallback)
                if (guiManager.isAvailable() && store != null) {
                    guiManager.openAcceptGui(playerRef, store, quest);
                } else {
                    QuestSoundPlayer.playAccept(playerRef);
                    acceptStore.accept(playerUUID, quest.getId());
                    sendAcceptMessage(playerRef, quest);
                }
            } else {
                boolean complete = progressTracker.isQuestComplete(quest, playerUUID);
                boolean claimed  = progressTracker.hasClaimedReward(quest.getId(), playerUUID);

                if (complete && !claimed) {
                    // Show claim GUI (or auto-claim via chat fallback)
                    if (guiManager.isAvailable() && store != null) {
                        guiManager.openClaimGui(playerRef, store, quest);
                    } else {
                        progressTracker.markRewardClaimed(quest.getId(), playerUUID);
                        QuestSoundPlayer.playComplete(playerRef);
                        QuestNativeGuiManager.executeRewards(playerRef, quest);
                        playerRef.sendMessage(Message.raw("Quest complete! Rewards granted.").color(Color.GREEN));
                    }
                } else {
                    // Show quest progress
                    if (guiManager.isAvailable() && store != null) {
                        guiManager.openQuestListGui(playerRef, store);
                    } else {
                        sendProgressMessage(playerRef, quest, progressTracker, playerUUID);
                    }
                }
            }
        });
    }

    // ── Chat fallbacks (used when DogeGui is not installed) ───────────────────

    private void sendAcceptMessage(PlayerRef playerRef, Quest quest) {
        playerRef.sendMessage(Message.raw("=== Quest Accepted: " + quest.getDisplayName() + " ===").color(new Color(0xFFAA00)));
        playerRef.sendMessage(Message.raw("Objectives:").color(Color.LIGHT_GRAY));
        for (QuestObjective obj : quest.getObjectives()) {
            playerRef.sendMessage(
                Message.raw("  - " + obj.getDescription() + ": 0 / " + obj.getAmount()).color(Color.GRAY));
        }
        playerRef.sendMessage(Message.raw("Come back when you're done to claim your reward!").color(Color.LIGHT_GRAY));
        String timeLeft = rotationManager != null ? rotationManager.getTimeRemainingText(quest.getId()) : null;
        if (timeLeft != null) {
            playerRef.sendMessage(Message.raw("  Resets in " + timeLeft).color(Color.GRAY));
        }
    }

    private void sendProgressMessage(PlayerRef playerRef, Quest quest,
                                     ProgressTracker progressTracker, UUID playerUUID) {
        playerRef.sendMessage(Message.raw("=== " + quest.getDisplayName() + " ===").color(new Color(0xFFAA00)));
        for (QuestObjective obj : quest.getObjectives()) {
            int current = quest.getType() == QuestType.GLOBAL
                ? progressTracker.getGlobalProgress(quest.getId(), obj.getId())
                : progressTracker.getIndividualProgress(playerUUID, quest.getId(), obj.getId());
            boolean done = current >= obj.getAmount();
            playerRef.sendMessage(
                Message.raw("- " + obj.getDescription() + ": " + current + " / " + obj.getAmount())
                       .color(done ? Color.GREEN : Color.GRAY));
        }
        if (quest.getType() == QuestType.GLOBAL) {
            int contribution = progressTracker.getParticipation(quest.getId(), playerUUID);
            playerRef.sendMessage(
                Message.raw("Your contribution: " + contribution + " / " + quest.getParticipationMin() + " required")
                       .color(Color.LIGHT_GRAY));
        }
        String timeLeft = rotationManager != null ? rotationManager.getTimeRemainingText(quest.getId()) : null;
        if (timeLeft != null) {
            playerRef.sendMessage(Message.raw("  Resets in " + timeLeft).color(Color.GRAY));
        }
    }

    private void refreshCitizen(CitizenData citizen) {
        var citizenRef = citizen.getNpcRef();
        World world = Universe.get().getWorld(citizen.getWorldUUID());
        if (world != null && citizenRef != null && citizenRef.isValid()) {
            world.execute(() ->
                HyCitizensPlugin.get().getCitizensManager()
                    .setInteractionComponent(citizenRef.getStore(), citizenRef, citizen));
        }
    }
}
