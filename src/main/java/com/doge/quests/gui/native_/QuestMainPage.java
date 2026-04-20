package com.doge.quests.gui.native_;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
import com.doge.quests.model.QuestType;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationManager;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class QuestMainPage extends InteractiveCustomUIPage<QuestMainPage.Data> {

    private final QuestNativeGuiManager manager;
    private final List<Quest> quests;
    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;
    private final QuestRotationManager rotationManager;

    public QuestMainPage(@Nonnull PlayerRef playerRef, QuestNativeGuiManager manager,
                         List<Quest> quests, ProgressTracker progressTracker,
                         QuestAcceptStore acceptStore, QuestRotationManager rotationManager) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.quests = quests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.rotationManager = rotationManager;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestJournal_Main.ui");

        UUID uuid = playerRef.getUuid();
        Set<String> accepted = acceptStore.getAcceptedQuestIds(uuid);

        List<Quest> activeQuests = quests.stream()
            .filter(q -> accepted.contains(q.getId()))
            .filter(q -> !progressTracker.hasClaimedReward(q.getId(), uuid))
            .toList();

        if (activeQuests.isEmpty()) {
            cmd.append("#QuestCards", "Pages/DogeQuests/QuestJournal_QuestBlock.ui");
            cmd.set("#QuestCards[0] #QuestName.Text", "No active quests");
            cmd.set("#QuestCards[0] #QuestDesc.Text", "Find a quest NPC to get started!");
        } else {
            for (int i = 0; i < activeQuests.size(); i++) {
                Quest quest = activeQuests.get(i);
                boolean complete = progressTracker.isQuestComplete(quest, uuid);
                String prefix = "#QuestCards[" + i + "] ";

                cmd.append("#QuestCards", "Pages/DogeQuests/QuestJournal_QuestBlock.ui");
                cmd.set(prefix + "#QuestName.Text", quest.getDisplayName());
                if (quest.getNameColor() != null && !quest.getNameColor().isBlank()) {
                    cmd.set(prefix + "#QuestName.Style.TextColor", quest.getNameColor());
                }

                if (!quest.getDescription().isEmpty()) {
                    cmd.set(prefix + "#QuestDesc.Text", quest.getDescription());
                }

                if (complete) {
                    cmd.append(prefix + "#ObjRows", "Pages/DogeQuests/QuestJournal_ObjRow.ui");
                    cmd.set(prefix + "#ObjRows[0] #ObjLabel.Text", "Return to " + quest.getNpcName() + " to claim your reward!");
                    cmd.set(prefix + "#ObjRows[0] #ObjLabel.Style.TextColor", "#55ff55");
                } else {
                    List<QuestObjective> objectives = quest.getObjectives();
                    for (int j = 0; j < objectives.size(); j++) {
                        QuestObjective obj = objectives.get(j);
                        int current = quest.getType() == QuestType.GLOBAL
                            ? progressTracker.getGlobalProgress(quest.getId(), obj.getId())
                            : progressTracker.getIndividualProgress(uuid, quest.getId(), obj.getId());
                        boolean done = current >= obj.getAmount();

                        cmd.append(prefix + "#ObjRows", "Pages/DogeQuests/QuestJournal_ObjRow.ui");
                        cmd.set(prefix + "#ObjRows[" + j + "] #ObjLabel.Text",
                            obj.getDescription() + ":  " + current + " / " + obj.getAmount());
                        cmd.set(prefix + "#ObjRows[" + j + "] #ObjLabel.Style.TextColor",
                            done ? "#55ff55" : "#ffffff");
                        cmd.set(prefix + "#ObjRows[" + j + "] #ObjIcon.ItemId", toItemId(obj));
                    }

                    if (quest.getType() == QuestType.GLOBAL) {
                        int contrib = progressTracker.getParticipation(quest.getId(), uuid);
                        boolean contribDone = contrib >= quest.getParticipationMin();
                        int j = objectives.size();
                        cmd.append(prefix + "#ObjRows", "Pages/DogeQuests/QuestJournal_ObjRow.ui");
                        cmd.set(prefix + "#ObjRows[" + j + "] #ObjLabel.Text",
                            "Your contribution:  " + contrib + " / " + quest.getParticipationMin());
                        cmd.set(prefix + "#ObjRows[" + j + "] #ObjLabel.Style.TextColor",
                            contribDone ? "#55ff55" : "#aaaaaa");
                    }
                }

                List<QuestReward> rewards = quest.getRewards();
                for (int j = 0; j < rewards.size(); j++) {
                    cmd.append(prefix + "#RewardRows", "Pages/DogeQuests/QuestJournal_RewardRow.ui");
                    cmd.set(prefix + "#RewardRows[" + j + "] #RewardLabel.Text",
                        "+  " + rewards.get(j).getDisplay());
                }

                String timeLeft = rotationManager != null ? rotationManager.getTimeRemainingText(quest.getId()) : null;
                if (timeLeft != null) {
                    cmd.set(prefix + "#ResetTime.Text", "Resets in " + timeLeft);
                }
            }
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabLeaderboard",
            EventData.of("Tab", "leaderboard"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabChallenges",
            EventData.of("Tab", "challenges"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Action", "close"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if ("leaderboard".equals(data.tab)) {
            manager.openLeaderboard(playerRef, ref, store);
        } else if ("challenges".equals(data.tab)) {
            manager.openChallengesHome(playerRef, ref, store);
        } else if ("close".equals(data.action)) {
            close();
        }
    }

    private static String toItemId(QuestObjective obj) {
        if (obj.getAction() == com.doge.quests.model.QuestAction.KILL) {
            return "Deco_Bone_Skulls_Feran_Large";
        }
        if (obj.getAction() == com.doge.quests.model.QuestAction.HARVEST) {
            return harvestItemId(obj.getTarget());
        }
        String target = obj.getTarget();
        if (target == null || target.isBlank()) return "";
        String[] parts = target.split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) {
                if (sb.length() > 0) sb.append('_');
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return sb.toString();
    }

    private static String harvestItemId(String target) {
        if (target == null || target.isBlank()) return "";
        String s = target;
        s = s.replaceAll("(?i)_?Block_State_Definitions.*$", "");
        s = s.replaceAll("(?i)_?StageFinal.*$", "");
        s = s.replaceAll("(?i)^(Plant_Crop_|plant_seeds_)", "");
        s = s.trim();
        if (s.isEmpty()) return "";
        String crop = Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase();
        return "Plant_Crop_" + crop + "_Item";
    }

    public static class Data {
        private String tab;
        private String action;

        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Tab",    Codec.STRING), (d, v) -> d.tab    = v, d -> d.tab)
            .addField(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action)
            .build();
    }
}
