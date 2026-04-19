package com.doge.quests.editor.gui;

import com.doge.quests.editor.FileDraft;
import com.doge.quests.editor.QuestDraft;
import com.doge.quests.editor.QuestEditorManager;
import com.doge.quests.editor.QuestEditorSession;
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

public class QuestEditorFileGui extends InteractiveCustomUIPage<QuestEditorFileGui.Data> {

    private final QuestEditorManager manager;

    public QuestEditorFileGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_File.ui");

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        FileDraft fd = session.getCurrentFile();
        if (fd == null) return;

        // Pre-fill inline fields
        cmd.set("#NpcNameField.Value", fd.npcName);
        cmd.set("#ToggleRotationButton.Text", fd.weekly ? "Weekly" : "Daily");

        for (int i = 0; i < fd.quests.size(); i++) {
            QuestDraft q = fd.quests.get(i);
            boolean isActive = (i == fd.activeQuestIdx);

            cmd.append("#QuestCards", "Pages/DogeQuests/QuestEditor_FileEntry.ui");
            cmd.set("#QuestCards[" + i + "] #QuestName.Text", q.name);
            cmd.set("#QuestCards[" + i + "] #QuestType.Text", q.type.name());
            cmd.set("#QuestCards[" + i + "] #ActiveTag.Text", isActive ? "— ACTIVE" : "");

            if (isActive) {
                // Show static "Active" in green — no binding so click is a no-op
                cmd.set("#QuestCards[" + i + "] #SetActiveButton.Text", "Active");
            } else {
                cmd.set("#QuestCards[" + i + "] #SetActiveButton.Text", "Activate");
                evt.addEventBinding(CustomUIEventBindingType.Activating,
                    "#QuestCards[" + i + "] #SetActiveButton",
                    EventData.of("Button", "SetActive").append("QuestIdx", String.valueOf(i)), false);
            }

            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#QuestCards[" + i + "] #EditQuestButton",
                EventData.of("Button", "EditQuest").append("QuestIdx", String.valueOf(i)), false);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#QuestCards[" + i + "] #DuplicateQuestButton",
                EventData.of("Button", "DuplicateQuest").append("QuestIdx", String.valueOf(i)), false);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#QuestCards[" + i + "] #DeleteQuestButton",
                EventData.of("Button", "DeleteQuest").append("QuestIdx", String.valueOf(i)), false);
        }

        // Live NPC name updates
        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#NpcNameField",
            EventData.of("@NpcName", "#NpcNameField.Value"), false);

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#ToggleRotationButton",
            EventData.of("Button", "ToggleRotation"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#AddQuestButton",
            EventData.of("Button", "AddQuest"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#SaveButton",
            EventData.of("Button", "Save"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#BackButton",
            EventData.of("Button", "Back"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        FileDraft fd = session.getCurrentFile();

        // Live field updates (ValueChanged — no button set)
        if (data.npcName != null && fd != null) fd.npcName = data.npcName;

        if (data.button == null) return;

        switch (data.button) {
            case "ToggleRotation" -> {
                if (fd != null) {
                    fd.weekly = !fd.weekly;
                    UICommandBuilder upd = new UICommandBuilder();
                    UIEventBuilder evtUpd = new UIEventBuilder();
                    upd.set("#ToggleRotationButton.Text", fd.weekly ? "Weekly" : "Daily");
                    this.sendUpdate(upd, evtUpd, false);
                }
            }
            case "SetActive" -> {
                if (data.questIdx != null) {
                    int idx = Integer.parseInt(data.questIdx);
                    manager.setActiveQuest(session, idx);
                }
            }
            case "EditQuest" -> {
                if (data.questIdx != null) {
                    int idx = Integer.parseInt(data.questIdx);
                    manager.openQuest(playerRef, store, ref, session.world,
                        session.currentFileId, idx);
                }
            }
            case "DuplicateQuest" -> {
                if (data.questIdx != null && fd != null) {
                    int idx = Integer.parseInt(data.questIdx);
                    if (idx >= 0 && idx < fd.quests.size()) {
                        fd.quests.add(idx + 1, fd.quests.get(idx).copy());
                    }
                    manager.openFile(playerRef, store, ref, session.world, session.currentFileId);
                }
            }
            case "DeleteQuest" -> {
                if (data.questIdx != null && fd != null) {
                    int idx = Integer.parseInt(data.questIdx);
                    if (idx >= 0 && idx < fd.quests.size()) {
                        fd.quests.remove(idx);
                    }
                    manager.openFile(playerRef, store, ref, session.world, session.currentFileId);
                }
            }
            case "AddQuest" ->
                manager.openQuest(playerRef, store, ref, session.world, session.currentFileId, -1);
            case "Save" ->
                manager.saveCurrentFile(session);
            case "Back" ->
                manager.openHome(playerRef, store, ref, session.world);
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .addField(new KeyedCodec<>("QuestIdx", Codec.STRING), (d, v) -> d.questIdx = v, d -> d.questIdx)
            .addField(new KeyedCodec<>("@NpcName", Codec.STRING), (d, v) -> d.npcName = v, d -> d.npcName)
            .build();

        private String button;
        private String questIdx;
        private String npcName;
    }
}
