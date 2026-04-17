package com.doge.quests.gui.native_;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestReward;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.sound.QuestSoundPlayer;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.console.ConsoleSender;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.List;

public class QuestClaimPage extends InteractiveCustomUIPage<QuestClaimPage.Data> {

    private final Quest quest;
    private final ProgressTracker progressTracker;

    public QuestClaimPage(@Nonnull PlayerRef playerRef, Quest quest, ProgressTracker progressTracker) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.quest = quest;
        this.progressTracker = progressTracker;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestJournal_Claim.ui");

        cmd.set("#QuestName.Text", quest.getDisplayName());
        if (quest.getNameColor() != null && !quest.getNameColor().isBlank()) {
            cmd.set("#QuestName.Style.TextColor", quest.getNameColor());
        }

        List<QuestReward> rewards = quest.getRewards();
        for (int i = 0; i < rewards.size(); i++) {
            cmd.append("#RewardRows", "Pages/DogeQuests/QuestJournal_RewardRow.ui");
            cmd.set("#RewardRows[" + i + "] #RewardLabel.Text", "+  " + rewards.get(i).getDisplay());
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#ClaimButton",
            EventData.of("Action", "claim"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Action", "close"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if ("claim".equals(data.action)) {
            if (!progressTracker.isQuestComplete(quest, playerRef.getUuid())) return;
            if (progressTracker.hasClaimedReward(quest.getId(), playerRef.getUuid())) return;
            progressTracker.markRewardClaimed(quest.getId(), playerRef.getUuid());
            QuestSoundPlayer.playComplete(playerRef);
            String username = playerRef.getUsername();
            for (QuestReward reward : quest.getRewards()) {
                CommandManager.get().handleCommand(ConsoleSender.INSTANCE,
                    reward.getCommand().replace("%player%", username));
            }
            close();
        } else if ("close".equals(data.action)) {
            close();
        }
    }

    public static class Data {
        private String action;

        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action)
            .build();
    }
}
