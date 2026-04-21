package com.doge.quests.gui.native_;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationManager;
import com.doge.quests.sound.QuestSoundPlayer;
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


public class QuestAcceptPage extends InteractiveCustomUIPage<QuestAcceptPage.Data> {

    private final Quest quest;
    private final QuestAcceptStore acceptStore;
    private final QuestRotationManager rotationManager;

    public QuestAcceptPage(@Nonnull PlayerRef playerRef, Quest quest,
                           QuestAcceptStore acceptStore, QuestRotationManager rotationManager) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.quest = quest;
        this.acceptStore = acceptStore;
        this.rotationManager = rotationManager;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestJournal_Accept.ui");

        cmd.set("#QuestName.Text", quest.getDisplayName());
        if (quest.getNameColor() != null && !quest.getNameColor().isBlank()) {
            cmd.set("#QuestName.Style.TextColor", quest.getNameColor());
        }
        cmd.set("#NpcName.Text", "Given by: " + quest.getNpcName());

        if (quest.getDescription() != null && !quest.getDescription().isBlank()) {
            cmd.set("#QuestDesc.Text", quest.getDescription());
        }

        // Objectives with icons
        List<QuestObjective> objectives = quest.getObjectives();
        for (int i = 0; i < objectives.size(); i++) {
            QuestObjective obj = objectives.get(i);
            cmd.append("#ObjRows", "Pages/DogeQuests/QuestJournal_ObjRow.ui");
            cmd.set("#ObjRows[" + i + "] #ObjLabel.Text",
                obj.getDescription() + "  x" + obj.getAmount());
            cmd.set("#ObjRows[" + i + "] #ObjIcon.ItemId", toItemId(obj));
        }

        // Rewards
        List<QuestReward> rewards = quest.getRewards();
        for (int i = 0; i < rewards.size(); i++) {
            cmd.append("#RewardRows", "Pages/DogeQuests/QuestJournal_RewardRow.ui");
            cmd.set("#RewardRows[" + i + "] #RewardLabel.Text", "+  " + rewards.get(i).getDisplay());
        }

        // Reset time
        String timeLeft = rotationManager != null ? rotationManager.getTimeRemainingText(quest.getId()) : null;
        if (timeLeft != null) {
            cmd.set("#ResetTime.Text", "Resets in " + timeLeft);
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#AcceptButton",
            EventData.of("Action", "accept"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Action", "close"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if ("accept".equals(data.action)) {
            acceptStore.accept(playerRef.getUuid(), quest.getId());
            QuestSoundPlayer.playAccept(playerRef);
            close();
        } else if ("close".equals(data.action)) {
            close();
        }
    }

    private static String toItemId(com.doge.quests.model.QuestObjective obj) {
        if (obj.getIcon() != null && !obj.getIcon().isBlank()) return obj.getIcon();
        return switch (obj.getAction()) {
            case KILL    -> "Weapon_Longsword_Flame";
            case HARVEST -> harvestItemId(obj.getTarget());
            case EXPLORE -> "Plant_Cactus_3";
            case WALK    -> "Armor_Wool_Legs";
            case SWIM    -> "Fluid_Water";
            default -> {
                String target = obj.getTarget();
                if (target == null || target.isBlank()) yield "";
                String[] parts = target.split("_");
                StringBuilder sb = new StringBuilder();
                for (String part : parts) {
                    if (!part.isEmpty()) {
                        if (sb.length() > 0) sb.append('_');
                        sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
                    }
                }
                yield sb.toString();
            }
        };
    }

    private static String harvestItemId(String target) {
        if (target == null || target.isBlank()) return "";
        String s = target.split("\\|")[0].trim();
        String crop = com.doge.quests.model.QuestObjective.toCropName(s);
        return crop.isEmpty() ? "" : "Plant_Crop_" + crop + "_Item";
    }

    public static class Data {
        private String action;

        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action)
            .build();
    }
}
