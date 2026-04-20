package com.doge.quests.gui.native_;

import com.doge.quests.challenge.Challenge;
import com.doge.quests.challenge.ChallengeCategory;
import com.doge.quests.challenge.ChallengeProgressStore;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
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
import java.util.UUID;

public class QuestCategoryPage extends InteractiveCustomUIPage<QuestCategoryPage.Data> {

    private final QuestNativeGuiManager manager;
    private final ChallengeCategory category;
    private final ChallengeProgressStore progressStore;

    public QuestCategoryPage(@Nonnull PlayerRef playerRef, QuestNativeGuiManager manager,
                             ChallengeCategory category, ChallengeProgressStore progressStore) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.category = category;
        this.progressStore = progressStore;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestJournal_Category.ui");
        cmd.set("#CategoryName.Text", category.getName());

        UUID uuid = playerRef.getUuid();
        List<Challenge> challenges = category.getChallenges();

        if (challenges.isEmpty()) {
            cmd.append("#ChallengeCards", "Pages/DogeQuests/QuestJournal_ChallengeBlock.ui");
            cmd.set("#ChallengeCards[0] #ChallengeName.Text", "No challenges in this category.");
        } else {
            for (int i = 0; i < challenges.size(); i++) {
                Challenge ch = challenges.get(i);
                boolean claimed  = progressStore.hasClaimed(ch.getId(), uuid);
                boolean complete = !claimed && progressStore.isComplete(ch, uuid);
                String prefix = "#ChallengeCards[" + i + "] ";

                cmd.append("#ChallengeCards", "Pages/DogeQuests/QuestJournal_ChallengeBlock.ui");
                cmd.set(prefix + "#ChallengeName.Text", ch.getName());
                if (ch.getNameColor() != null && !ch.getNameColor().isBlank()) {
                    cmd.set(prefix + "#ChallengeName.Style.TextColor", ch.getNameColor());
                }
                if (ch.getDescription() != null && !ch.getDescription().isBlank()) {
                    cmd.set(prefix + "#ChallengeDesc.Text", ch.getDescription());
                }

                List<QuestObjective> objs = ch.getObjectives();
                for (int j = 0; j < objs.size(); j++) {
                    QuestObjective obj = objs.get(j);
                    int current = Math.min(progressStore.get(uuid, ch.getId(), obj.getId()), obj.getAmount());
                    boolean done = current >= obj.getAmount();
                    cmd.append(prefix + "#ChallengeObjRows", "Pages/DogeQuests/QuestJournal_ObjRow.ui");
                    cmd.set(prefix + "#ChallengeObjRows[" + j + "] #ObjLabel.Text",
                        obj.getDescription() + ":  " + current + " / " + obj.getAmount());
                    cmd.set(prefix + "#ChallengeObjRows[" + j + "] #ObjLabel.Style.TextColor",
                        done ? "#55ff55" : "#ffffff");
                    cmd.set(prefix + "#ChallengeObjRows[" + j + "] #ObjIcon.ItemId", toItemId(obj));
                }

                List<QuestReward> rewards = ch.getRewards();
                for (int j = 0; j < rewards.size(); j++) {
                    cmd.append(prefix + "#RewardRows", "Pages/DogeQuests/QuestJournal_RewardRow.ui");
                    cmd.set(prefix + "#RewardRows[" + j + "] #RewardLabel.Text",
                        "+  " + rewards.get(j).getDisplay());
                }

                if (claimed) {
                    cmd.set(prefix + "#ClaimedLabel.Text", "COMPLETED");
                } else if (complete) {
                    cmd.append(prefix + "#ChallengeObjRows", "Pages/DogeQuests/QuestJournal_ClaimButton.ui");
                    int claimIdx = objs.size();
                    evt.addEventBinding(CustomUIEventBindingType.Activating,
                        prefix + "#ChallengeObjRows[" + claimIdx + "] #ClaimButton",
                        EventData.of("Action", "claim").append("ChalId", ch.getId()), false);
                }
            }
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#BackButton",
            EventData.of("Action", "back"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Action", "close"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.action == null) return;
        switch (data.action) {
            case "back"  -> manager.openChallengesHome(playerRef, ref, store);
            case "close" -> close();
            case "claim" -> {
                if (data.chalId != null) {
                    manager.claimChallengeInternal(playerRef, ref, store, data.chalId, category);
                }
            }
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
        private String action;
        private String chalId;

        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action)
            .addField(new KeyedCodec<>("ChalId", Codec.STRING), (d, v) -> d.chalId = v, d -> d.chalId)
            .build();
    }
}
