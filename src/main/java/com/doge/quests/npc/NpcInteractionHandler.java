package com.doge.quests.npc;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestType;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.sound.QuestSoundPlayer;
import com.electro.hycitizens.HyCitizensPlugin;
import com.electro.hycitizens.models.CitizenData;
import com.hypixel.hytale.common.plugin.PluginIdentifier;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.plugin.PluginManager;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;

import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Registers with HyCitizens to handle citizen interact events.
 *
 * <p>On interact:
 * <ol>
 *   <li>If the player has an active binding session, link this citizen to the quest.</li>
 *   <li>Otherwise, if this citizen is linked to a quest, show the player their progress.</li>
 * </ol>
 *
 * <p>Does nothing if HyCitizens is not installed.
 */
public class NpcInteractionHandler {

    public NpcInteractionHandler(NpcBindManager bindManager,
                                 NpcLinkStore linkStore,
                                 ProgressTracker progressTracker,
                                 QuestAcceptStore acceptStore,
                                 List<Quest> quests) {

        PluginIdentifier hyCitizensId = new PluginIdentifier("com.electro", "HyCitizens");
        if (PluginManager.get().getPlugin(hyCitizensId) == null) {
            // HyCitizens not installed — NPC linking unavailable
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

            // ── Normal interact: accept quest or show progress ────────────────
            String questId = linkStore.getQuestId(citizen.getId());
            if (questId == null) return;

            Quest quest = quests.stream()
                .filter(q -> q.getId().equals(questId))
                .findFirst()
                .orElse(null);
            if (quest == null) return;

            if (!acceptStore.hasAccepted(playerUUID, quest.getId())) {
                acceptStore.accept(playerUUID, quest.getId());
                QuestSoundPlayer.playAccept(playerRef);
                sendAcceptMessage(playerRef, quest);
            } else {
                sendProgressMessage(playerRef, quest, progressTracker, acceptStore, playerUUID);
            }
        });
    }

    private void sendAcceptMessage(PlayerRef playerRef, Quest quest) {
        playerRef.sendMessage(Message.raw("=== Quest Accepted: " + quest.getId() + " ===").color(new Color(0xFFAA00)));
        playerRef.sendMessage(Message.raw("Objectives:").color(Color.LIGHT_GRAY));
        for (QuestObjective obj : quest.getObjectives()) {
            playerRef.sendMessage(
                Message.raw("  - " + obj.getDescription() + ": 0 / " + obj.getAmount())
                       .color(Color.GRAY));
        }
        playerRef.sendMessage(Message.raw("Come back when you're done to claim your reward!").color(Color.LIGHT_GRAY));
    }

    private void sendProgressMessage(PlayerRef playerRef, Quest quest,
                                     ProgressTracker progressTracker,
                                     QuestAcceptStore acceptStore,
                                     UUID playerUUID) {
        playerRef.sendMessage(Message.raw("=== " + quest.getId() + " ===").color(new Color(0xFFAA00)));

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

        boolean complete = progressTracker.isQuestComplete(quest, playerUUID);
        boolean claimed = progressTracker.hasClaimedReward(quest.getId(), playerUUID);

        if (claimed) {
            playerRef.sendMessage(Message.raw("[Reward already claimed]").color(Color.GREEN));
        } else if (complete) {
            progressTracker.markRewardClaimed(quest.getId(), playerUUID);
            QuestSoundPlayer.playComplete(playerRef);
            playerRef.sendMessage(Message.raw("Quest complete! Reward granted.").color(Color.GREEN));
            // TODO: execute quest.getRewardCommands() via server command dispatcher
            // e.g. for each cmd: Server.get().dispatchCommand(cmd.replace("%player%", playerRef.getUsername()))
        } else {
            playerRef.sendMessage(Message.raw("Keep going!").color(Color.GRAY));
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
