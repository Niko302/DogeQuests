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
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;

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

        // Consume pending icon from icon picker
        if (session.pendingDisplayIcon != null) {
            q.displayIcon = session.pendingDisplayIcon;
            session.pendingDisplayIcon = null;
        }

        // Pre-fill inline text fields
        cmd.set("#QuestTitle.Text", q.name);
        cmd.set("#NameField.Value", q.name);
        cmd.set("#ColorField.Value", q.nameColor);
        cmd.set("#DescField.Value", q.description);
        cmd.set("#ToggleTypeButton.Text", typeLabel(q.type));
        cmd.set("#PartMinField.Value", String.valueOf(q.participationMin));

        if (q.displayIcon != null && !q.displayIcon.isBlank()) {
            cmd.set("#DisplayIconPreview.ItemId", q.displayIcon);
            cmd.set("#DisplayIconLabel.Text", "Display Image: " + q.displayIcon);
        }

        // Objectives
        for (int i = 0; i < q.objectives.size(); i++) {
            ObjectiveDraft obj = q.objectives.get(i);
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
        for (int i = 0; i < q.rewards.size(); i++) {
            RewardDraft rew = q.rewards.get(i);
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
        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#NameField",
            EventData.of("@Name", "#NameField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#ColorField",
            EventData.of("@Color", "#ColorField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#DescField",
            EventData.of("@Desc", "#DescField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#PartMinField",
            EventData.of("@PartMin", "#PartMinField.Value"), false);

        // Buttons
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#ToggleTypeButton",
            EventData.of("Button", "ToggleType"), false);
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

        // Capture both reward fields when Add is clicked — @ prefix reads live field value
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
        QuestDraft q = session.getCurrentQuest();

        // Live field updates (ValueChanged events — no button set)
        if (data.name != null && q != null) q.name = data.name.length() > 25 ? data.name.substring(0, 25) : data.name;
        if (data.color != null && q != null) q.nameColor = data.color;
        if (data.desc != null && q != null) q.description = data.desc;
        if (data.partMin != null && q != null) {
            try { q.participationMin = Integer.parseInt(data.partMin.trim()); }
            catch (NumberFormatException ignored) {}
        }

        if (data.button == null) return;

        switch (data.button) {
            case "ToggleType" -> {
                if (q != null) {
                    QuestType[] types = QuestType.values();
                    q.type = types[(q.type.ordinal() + 1) % types.length];
                    UICommandBuilder upd = new UICommandBuilder();
                    upd.set("#ToggleTypeButton.Text", typeLabel(q.type));
                    upd.set("#QuestTitle.Text", q.name);
                    this.sendUpdate(upd, new UIEventBuilder(), false);
                }
            }
            case "ObjInfo" -> {
                if (data.idx != null && q != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < q.objectives.size()) {
                        ObjectiveDraft obj = q.objectives.get(i);
                        Runnable backToQuest = () -> manager.openQuest(playerRef, session.store, session.ref,
                            session.world, session.currentFileId, session.currentQuestIdx);
                        var player2 = store.getComponent(ref, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
                        player2.getPageManager().openCustomPage(ref, store,
                            new QuestEditorObjDetailGui(playerRef, manager, obj, i, backToQuest));
                    }
                }
            }
            case "EditObj" -> {
                if (data.idx != null && q != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < q.objectives.size()) {
                        session.pendingObjective = q.objectives.get(i).copy();
                        session.editingObjIdx = i;
                        manager.openTargetPicker(playerRef, store, ref, session.world,
                            session.pendingObjective.action, 0);
                    }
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
            case "EditRew" -> {
                if (data.idx != null && q != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < q.rewards.size()) {
                        RewardDraft rew = q.rewards.get(i);
                        session.editRewCmd     = rew.command;
                        session.editRewDisplay = rew.display;
                        session.editingRewIdx  = i;
                        manager.openQuest(playerRef, store, ref, session.world,
                            session.currentFileId, session.currentQuestIdx);
                    }
                }
            }
            case "DelRew" -> {
                if (data.idx != null && q != null) {
                    int i = Integer.parseInt(data.idx);
                    if (i >= 0 && i < q.rewards.size()) q.rewards.remove(i);
                    session.editingRewIdx = -1;
                    session.editRewCmd    = null;
                    session.editRewDisplay = null;
                    manager.openQuest(playerRef, store, ref, session.world,
                        session.currentFileId, session.currentQuestIdx);
                }
            }
            case "Tier" -> {
                if (q != null && data.tierName != null) {
                    long money = switch (data.tierName) {
                        case "Easy"       ->   500L;
                        case "Medium"     ->  1500L;
                        case "Hard"       ->  2500L;
                        case "Impossible" -> 10000L;
                        default -> -1L;
                    };
                    if (money > 0) {
                        q.rewards.add(new RewardDraft("eco give " + money + " %player%", money + "$"));
                        manager.openQuest(playerRef, store, ref, session.world,
                            session.currentFileId, session.currentQuestIdx);
                    }
                }
            }
            case "SetIcon" -> {
                session.iconPickerContext = "quest";
                session.targetSearch = "";
                var p2 = store.getComponent(ref, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
                p2.getPageManager().openCustomPage(ref, store,
                    new QuestEditorIconPickerGui(playerRef, manager, 0));
            }
            case "AddObj" -> manager.openObjActionPicker(playerRef, store, ref, session.world);
            case "AddRew" -> {
                if (q != null && data.rewCmd != null && !data.rewCmd.isBlank()) {
                    String cmd = data.rewCmd.trim();
                    String display = (data.rewDisplay != null && !data.rewDisplay.isBlank())
                        ? data.rewDisplay.trim() : cmd;
                    RewardDraft newRew = new RewardDraft(cmd, display);
                    if (session.editingRewIdx >= 0 && session.editingRewIdx < q.rewards.size()) {
                        q.rewards.set(session.editingRewIdx, newRew);
                    } else {
                        q.rewards.add(newRew);
                    }
                    session.editingRewIdx  = -1;
                    session.editRewCmd     = null;
                    session.editRewDisplay = null;
                    manager.openQuest(playerRef, store, ref, session.world,
                        session.currentFileId, session.currentQuestIdx);
                }
            }
            case "SaveFile" -> manager.saveCurrentFile(session);
            case "Back" -> manager.openFile(playerRef, store, ref, session.world, session.currentFileId);
        }
    }

    private static String typeLabel(QuestType type) {
        return type == QuestType.GLOBAL ? "GLOBAL (Weekly group effort)" : "INDIVIDUAL";
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .addField(new KeyedCodec<>("Idx", Codec.STRING), (d, v) -> d.idx = v, d -> d.idx)
            .addField(new KeyedCodec<>("@Name", Codec.STRING), (d, v) -> d.name = v, d -> d.name)
            .addField(new KeyedCodec<>("@Color", Codec.STRING), (d, v) -> d.color = v, d -> d.color)
            .addField(new KeyedCodec<>("@Desc", Codec.STRING), (d, v) -> d.desc = v, d -> d.desc)
            .addField(new KeyedCodec<>("@PartMin", Codec.STRING), (d, v) -> d.partMin = v, d -> d.partMin)
            .addField(new KeyedCodec<>("@RewCmd", Codec.STRING), (d, v) -> d.rewCmd = v, d -> d.rewCmd)
            .addField(new KeyedCodec<>("@RewDisplay", Codec.STRING), (d, v) -> d.rewDisplay = v, d -> d.rewDisplay)
            .addField(new KeyedCodec<>("TierName", Codec.STRING), (d, v) -> d.tierName = v, d -> d.tierName)
            .build();

        private String button;
        private String idx;
        private String name;
        private String color;
        private String desc;
        private String partMin;
        private String rewCmd;
        private String rewDisplay;
        private String tierName;
    }
}
