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
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.ArrayList;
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

        // Capture field value at the moment the button is clicked — @ prefix reads live field value
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CreateButton",
            EventData.of("Button", "Create").append("@NewFileId", "#NewFileIdField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#ChallengesButton",
            EventData.of("Button", "Challenges"), false);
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
            case "Create" -> {
                String raw = data.newFileId != null ? data.newFileId.trim() : "";
                String baseId = raw.toLowerCase().replaceAll("[^a-z0-9_]", "_");
                if (baseId.isBlank()) {
                    playerRef.sendMessage(Message.raw("Please enter a file ID.").color(Color.RED));
                    return;
                }
                boolean exists = session.fileDrafts != null && session.fileDrafts.stream()
                    .anyMatch(f -> f.baseId.equals(baseId));
                if (exists) {
                    playerRef.sendMessage(Message.raw("File already exists: " + baseId).color(Color.RED));
                    return;
                }
                FileDraft newFile = new FileDraft(baseId, toTitleCase(baseId) + " NPC", false);
                if (session.fileDrafts == null) session.fileDrafts = new ArrayList<>();
                session.fileDrafts.add(newFile);
                session.currentFileId = baseId;
                playerRef.sendMessage(Message.raw(
                    "Created new file: " + baseId + ".yml  — edit it below.").color(Color.GREEN));
                manager.openFile(playerRef, store, ref, session.world, baseId);
            }
            case "Challenges" ->
                manager.openChallengesHome(playerRef, store, ref, session.world);
            case "Close" -> { /* page dismisses automatically */ }
        }
    }

    private static String toTitleCase(String snake) {
        String[] parts = snake.split("[_\\-]");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!p.isEmpty())
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
        }
        return sb.toString().trim();
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .addField(new KeyedCodec<>("FileId", Codec.STRING), (d, v) -> d.fileId = v, d -> d.fileId)
            .addField(new KeyedCodec<>("@NewFileId", Codec.STRING), (d, v) -> d.newFileId = v, d -> d.newFileId)
            .build();

        private String button;
        private String fileId;
        private String newFileId;
    }
}
