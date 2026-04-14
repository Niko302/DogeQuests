package com.doge.quests.editor.gui;

import com.doge.quests.editor.FileDraft;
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
import java.util.List;

public class QuestEditorHomeGui extends InteractiveCustomUIPage<QuestEditorHomeGui.Data> {

    private final QuestEditorManager manager;

    public QuestEditorHomeGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_Home.ui");

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        List<FileDraft> files = session.fileDrafts;

        for (int i = 0; i < files.size(); i++) {
            FileDraft fd = files.get(i);
            String rotation = fd.weekly ? "Weekly" : "Daily";
            int count = fd.quests.size();
            String questLabel = count + " quest" + (count == 1 ? "" : "s");

            cmd.append("#FileCards", "Pages/DogeQuests/QuestEditor_HomeEntry.ui");
            cmd.set("#FileCards[" + i + "] #NpcName.Text", fd.npcName + "  (" + fd.baseId + ")");
            cmd.set("#FileCards[" + i + "] #FileInfo.Text", rotation + " · " + questLabel);

            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#FileCards[" + i + "] #EditButton",
                EventData.of("Button", "Edit").append("FileId", fd.baseId), false);
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#NewFileButton",
            EventData.of("Button", "NewFile"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Button", "Close"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.button == null) return;

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());

        switch (data.button) {
            case "Edit" -> {
                if (data.fileId != null) {
                    manager.openFile(playerRef, store, ref, session.world, data.fileId);
                }
            }
            case "NewFile" -> {
                session.awaitingChatInput = "new_file_id";
                playerRef.sendMessage(
                    com.hypixel.hytale.server.core.Message.raw(
                        "Type the new file ID in chat (e.g. blacksmith):")
                    .color(new java.awt.Color(0xFFAA00)));
            }
            case "Close" -> { /* page dismisses automatically */ }
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .addField(new KeyedCodec<>("FileId", Codec.STRING), (d, v) -> d.fileId = v, d -> d.fileId)
            .build();

        private String button;
        private String fileId;
    }
}
