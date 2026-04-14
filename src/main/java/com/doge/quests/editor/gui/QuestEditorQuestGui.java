package com.doge.quests.editor.gui;

import com.doge.quests.editor.*;
import com.doge.quests.model.QuestType;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.awt.Color;

public class QuestEditorQuestGui extends InteractiveCustomUIPage<QuestEditorQuestGui.Data> {

    private final QuestEditorManager manager;

    public QuestEditorQuestGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_Quest.ui");

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        QuestDraft q = session.getCurrentQuest();
        if (q == null) return;

        String descPreview = q.description.isBlank() ? "(none)"
            : (q.description.length() > 60 ? q.description.substring(0, 60) + "…" : q.description);

        cmd.set("#QuestTitle.Text", q.name);
        cmd.set("#NameValue.Text", q.name);
        cmd.set("#ColorValue.Text", q.nameColor);
        cmd.set("#DescValue.Text", descPreview);
        cmd.set("#ToggleTypeButton.Text", q.type.name());
        cmd.set("#PartMinValue.Text", String.valueOf(q.participationMin));

        // Objectives
        for (int i = 0; i < q.objectives.size(); i++) {
            ObjectiveDraft obj = q.objectives.get(i);
            cmd.append("#ObjCards", "Pages/DogeQuests/QuestEditor_ObjRow.ui");
            cmd.set("#ObjCards[" + i + "] #ObjDesc.Text", obj.describe());
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#ObjCards[" + i + "] #DelObjButton",
                EventData.of("Button", "DelObj").append("Idx", String.valueOf(i)), false);
        }

        // Rewards
        for (int i = 0; i < q.rewards.size(); i++) {
            RewardDraft rew = q.rewards.get(i);
            String desc = rew.describe();
            if (desc.length() > 55) desc = desc.substring(0, 55) + "…";
            cmd.append("#RewCards", "Pages/DogeQuests/QuestEditor_RewRow.ui");
            cmd.set("#RewCards[" + i + "] #RewDesc.Text", desc);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#RewCards[" + i + "] #DelRewButton",
                EventData.of("Button", "DelRew").append("Idx", String.valueOf(i)), false);
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#EditNameButton",
            EventData.of("Button", "EditName"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#EditColorButton",
            EventData.of("Button", "EditColor"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#EditDescButton",
            EventData.of("Button", "EditDesc"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#ToggleTypeButton",
            EventData.of("Button", "ToggleType"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#EditPartMinButton",
            EventData.of("Button", "EditPartMin"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#AddObjButton",
            EventData.of("Button", "AddObj"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#AddRewButton",
            EventData.of("Button", "AddRew"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#SaveFileButton",
            EventData.of("Button", "SaveFile"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#BackButton",
            EventData.of("Button", "Back"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.button == null) return;

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        QuestDraft q = session.getCurrentQuest();

        switch (data.button) {
            case "EditName" -> prompt(session, "q_name", "Type the new quest name:");
            case "EditColor" -> prompt(session, "q_color", "Type the new hex color (e.g. #FF5500):");
            case "EditDesc" -> prompt(session, "q_desc", "Type the new description:");
            case "EditPartMin" -> prompt(session, "q_part_min", "Type the participation minimum (number):");

            case "ToggleType" -> {
                if (q != null) {
                    QuestType[] types = QuestType.values();
                    q.type = types[(q.type.ordinal() + 1) % types.length];
                    UICommandBuilder upd = new UICommandBuilder();
                    upd.set("#ToggleTypeButton.Text", q.type.name());
                    upd.set("#QuestTitle.Text", q.name);
                    this.sendUpdate(upd, new UIEventBuilder(), false);
                    return;
                }
            }

            case "DelObj" -> {
                if (data.idx != null && q != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < q.objectives.size()) q.objectives.remove(i);
                    manager.openQuest(playerRef, store, ref, session.world,
                        session.currentFileId, session.currentQuestIdx);
                }
            }
            case "DelRew" -> {
                if (data.idx != null && q != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < q.rewards.size()) q.rewards.remove(i);
                    manager.openQuest(playerRef, store, ref, session.world,
                        session.currentFileId, session.currentQuestIdx);
                }
            }

            case "AddObj" -> manager.openObjActionPicker(playerRef, store, ref, session.world);

            case "AddRew" -> {
                session.pendingReward = null;
                session.awaitingChatInput = "reward_cmd";
                playerRef.sendMessage(Message.raw(
                    "Type the reward command in chat (use %player% for name, e.g. eco give 500 %player%):")
                    .color(new Color(0xFFAA00)));
            }

            case "SaveFile" -> manager.saveCurrentFile(session);
            case "Back" -> manager.openFile(playerRef, store, ref, session.world, session.currentFileId);
        }
    }

    private void prompt(QuestEditorSession session, String field, String message) {
        session.awaitingChatInput = field;
        playerRef.sendMessage(
            com.hypixel.hytale.server.core.Message.raw(message).color(new Color(0xFFAA00)));
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .addField(new KeyedCodec<>("Idx", Codec.STRING), (d, v) -> d.idx = v, d -> d.idx)
            .build();

        private String button;
        private String idx;
    }
}
