package com.doge.quests.editor.gui;

import com.doge.quests.editor.*;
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

public class QuestEditorChallengeGui extends InteractiveCustomUIPage<QuestEditorChallengeGui.Data> {

    private final QuestEditorManager manager;

    public QuestEditorChallengeGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_Challenge.ui");

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        ChallengeDraft ch = session.getCurrentChallenge();
        if (ch == null) return;

        // Consume pending icon from icon picker
        if (session.pendingDisplayIcon != null) {
            ch.displayIcon = session.pendingDisplayIcon;
            session.pendingDisplayIcon = null;
        }

        cmd.set("#ChallengeTitle.Text", ch.name);
        cmd.set("#IdField.Value",   ch.localId);
        cmd.set("#NameField.Value", ch.name);
        cmd.set("#ColorField.Value", ch.nameColor);
        cmd.set("#DescField.Value", ch.description);

        if (ch.displayIcon != null && !ch.displayIcon.isBlank()) {
            cmd.set("#DisplayIconPreview.ItemId", ch.displayIcon);
            cmd.set("#DisplayIconLabel.Text", "Display Image: " + ch.displayIcon);
        }

        // Objectives
        for (int i = 0; i < ch.objectives.size(); i++) {
            ObjectiveDraft obj = ch.objectives.get(i);
            cmd.append("#ObjCards", "Pages/DogeQuests/QuestEditor_ObjRow.ui");
            cmd.set("#ObjCards[" + i + "] #ObjDesc.Text", obj.describe());
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#ObjCards[" + i + "] #InfoButton",
                EventData.of("Button", "ObjInfo").append("Idx", String.valueOf(i)), false);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#ObjCards[" + i + "] #EditObjButton",
                EventData.of("Button", "EditObj").append("Idx", String.valueOf(i)), false);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#ObjCards[" + i + "] #DelObjButton",
                EventData.of("Button", "DelObj").append("Idx", String.valueOf(i)), false);
        }

        // Rewards
        for (int i = 0; i < ch.rewards.size(); i++) {
            RewardDraft rew = ch.rewards.get(i);
            String desc = rew.describe();
            if (desc.length() > 55) desc = desc.substring(0, 55) + "…";
            cmd.append("#RewCards", "Pages/DogeQuests/QuestEditor_RewRow.ui");
            cmd.set("#RewCards[" + i + "] #RewDesc.Text", desc);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#RewCards[" + i + "] #EditRewButton",
                EventData.of("Button", "EditRew").append("Idx", String.valueOf(i)), false);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#RewCards[" + i + "] #DelRewButton",
                EventData.of("Button", "DelRew").append("Idx", String.valueOf(i)), false);
        }

        // Pre-fill reward fields when an edit is in progress
        if (session.editRewCmd != null) {
            cmd.set("#RewCmdField.Value", session.editRewCmd);
            if (session.editRewDisplay != null) cmd.set("#RewDisplayField.Value", session.editRewDisplay);
        }

        // Live field updates
        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#IdField",
            EventData.of("@Id", "#IdField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#NameField",
            EventData.of("@Name", "#NameField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#ColorField",
            EventData.of("@Color", "#ColorField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#DescField",
            EventData.of("@Desc", "#DescField.Value"), false);

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#AddObjButton",
            EventData.of("Button", "AddObj"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TierEasyButton",
            EventData.of("Button", "Tier").append("TierName", "Easy"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TierMediumButton",
            EventData.of("Button", "Tier").append("TierName", "Medium"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TierHardButton",
            EventData.of("Button", "Tier").append("TierName", "Hard"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TierImpossibleButton",
            EventData.of("Button", "Tier").append("TierName", "Impossible"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#AddRewButton",
            EventData.of("Button", "AddRew")
                .append("@RewCmd", "#RewCmdField.Value")
                .append("@RewDisplay", "#RewDisplayField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#SetIconButton",
            EventData.of("Button", "SetIcon"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#SaveFileButton",
            EventData.of("Button", "SaveFile"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#BackButton",
            EventData.of("Button", "Back"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        ChallengeDraft ch = session.getCurrentChallenge();

        if (data.localId != null && ch != null) ch.localId = data.localId.trim()
            .toLowerCase().replaceAll("[^a-z0-9_]", "_");
        if (data.name  != null && ch != null) ch.name  = data.name.length() > 25 ? data.name.substring(0, 25) : data.name;
        if (data.color != null && ch != null) ch.nameColor = data.color;
        if (data.desc  != null && ch != null) ch.description = data.desc;

        if (data.button == null) return;

        switch (data.button) {
            case "ObjInfo" -> {
                if (data.idx != null && ch != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < ch.objectives.size()) {
                        ObjectiveDraft obj = ch.objectives.get(i);
                        Runnable backToChallenge = () -> manager.openChallenge(playerRef, session.store, session.ref,
                            session.world, session.currentCategoryId, session.currentChallengeIdx);
                        var player2 = store.getComponent(ref, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
                        player2.getPageManager().openCustomPage(ref, store,
                            new QuestEditorObjDetailGui(playerRef, manager, obj, i, backToChallenge));
                    }
                }
            }
            case "EditObj" -> {
                if (data.idx != null && ch != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < ch.objectives.size()) {
                        session.pendingObjective = ch.objectives.get(i).copy();
                        session.editingObjIdx = i;
                        manager.openTargetPicker(playerRef, store, ref, session.world,
                            session.pendingObjective.action, 0);
                    }
                }
            }
            case "DelObj" -> {
                if (data.idx != null && ch != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < ch.objectives.size()) ch.objectives.remove(i);
                    manager.openChallenge(playerRef, store, ref, session.world,
                        session.currentCategoryId, session.currentChallengeIdx);
                }
            }
            case "EditRew" -> {
                if (data.idx != null && ch != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < ch.rewards.size()) {
                        RewardDraft rew = ch.rewards.get(i);
                        session.editRewCmd     = rew.command;
                        session.editRewDisplay = rew.display;
                        session.editingRewIdx  = i;
                        manager.openChallenge(playerRef, store, ref, session.world,
                            session.currentCategoryId, session.currentChallengeIdx);
                    }
                }
            }
            case "DelRew" -> {
                if (data.idx != null && ch != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < ch.rewards.size()) ch.rewards.remove(i);
                    session.editingRewIdx  = -1;
                    session.editRewCmd     = null;
                    session.editRewDisplay = null;
                    manager.openChallenge(playerRef, store, ref, session.world,
                        session.currentCategoryId, session.currentChallengeIdx);
                }
            }
            case "Tier" -> {
                if (ch != null && data.tierName != null) {
                    long money; long tokens;
                    switch (data.tierName) {
                        case "Easy"       -> { money =   500; tokens =  1; }
                        case "Medium"     -> { money =  1500; tokens =  3; }
                        case "Hard"       -> { money =  2500; tokens =  5; }
                        case "Impossible" -> { money = 10000; tokens = 15; }
                        default -> { return; }
                    }
                    ch.rewards.add(new RewardDraft("eco give " + money + " %player%", money + "$"));
                    ch.rewards.add(new RewardDraft("challengetokens give %player% " + tokens,
                        tokens + " Challenge Token" + (tokens == 1 ? "" : "s")));
                    session.editingRewIdx  = -1;
                    session.editRewCmd     = null;
                    session.editRewDisplay = null;
                    manager.openChallenge(playerRef, store, ref, session.world,
                        session.currentCategoryId, session.currentChallengeIdx);
                }
            }
            case "SetIcon" -> {
                session.iconPickerContext = "challenge";
                session.targetSearch = "";
                var p2 = store.getComponent(ref, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
                p2.getPageManager().openCustomPage(ref, store,
                    new QuestEditorIconPickerGui(playerRef, manager, 0));
            }
            case "AddObj" ->
                manager.openObjActionPicker(playerRef, store, ref, session.world);
            case "AddRew" -> {
                if (ch != null && data.rewCmd != null && !data.rewCmd.isBlank()) {
                    String cmd = data.rewCmd.trim();
                    String display = (data.rewDisplay != null && !data.rewDisplay.isBlank())
                        ? data.rewDisplay.trim() : cmd;
                    RewardDraft newRew = new RewardDraft(cmd, display);
                    if (session.editingRewIdx >= 0 && session.editingRewIdx < ch.rewards.size()) {
                        ch.rewards.set(session.editingRewIdx, newRew);
                    } else {
                        ch.rewards.add(newRew);
                    }
                    session.editingRewIdx  = -1;
                    session.editRewCmd     = null;
                    session.editRewDisplay = null;
                    manager.openChallenge(playerRef, store, ref, session.world,
                        session.currentCategoryId, session.currentChallengeIdx);
                }
            }
            case "SaveFile" -> manager.saveCurrentCategory(session);
            case "Back" ->
                manager.openCategory(playerRef, store, ref, session.world, session.currentCategoryId);
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button",     Codec.STRING), (d, v) -> d.button = v,     d -> d.button)
            .addField(new KeyedCodec<>("Idx",        Codec.STRING), (d, v) -> d.idx = v,        d -> d.idx)
            .addField(new KeyedCodec<>("@Id",        Codec.STRING), (d, v) -> d.localId = v,    d -> d.localId)
            .addField(new KeyedCodec<>("@Name",      Codec.STRING), (d, v) -> d.name = v,       d -> d.name)
            .addField(new KeyedCodec<>("@Color",     Codec.STRING), (d, v) -> d.color = v,      d -> d.color)
            .addField(new KeyedCodec<>("@Desc",      Codec.STRING), (d, v) -> d.desc = v,       d -> d.desc)
            .addField(new KeyedCodec<>("@RewCmd",    Codec.STRING), (d, v) -> d.rewCmd = v,       d -> d.rewCmd)
            .addField(new KeyedCodec<>("@RewDisplay",Codec.STRING), (d, v) -> d.rewDisplay = v,   d -> d.rewDisplay)
            .addField(new KeyedCodec<>("TierName",    Codec.STRING), (d, v) -> d.tierName    = v, d -> d.tierName)
            .build();

        private String button;
        private String idx;
        private String localId;
        private String name;
        private String color;
        private String desc;
        private String rewCmd;
        private String rewDisplay;
        private String tierName;
    }
}
