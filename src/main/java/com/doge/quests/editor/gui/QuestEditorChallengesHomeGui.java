package com.doge.quests.editor.gui;

import com.doge.quests.editor.CategoryDraft;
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

/**
 * Home screen for the challenge category editor.
 * Lists all category files and allows creating new ones.
 * Reuses QuestEditor_ChallengesHome.ui (which mirrors QuestEditor_Home.ui layout).
 */
public class QuestEditorChallengesHomeGui extends InteractiveCustomUIPage<QuestEditorChallengesHomeGui.Data> {

    private final QuestEditorManager manager;

    public QuestEditorChallengesHomeGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_ChallengesHome.ui");

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        List<CategoryDraft> cats = session.categoryDrafts;
        if (cats == null) cats = List.of();

        for (int i = 0; i < cats.size(); i++) {
            CategoryDraft cat = cats.get(i);
            int count = cat.challenges.size();
            cmd.append("#CategoryCards", "Pages/DogeQuests/QuestEditor_HomeEntry.ui");
            cmd.set("#CategoryCards[" + i + "] #NpcName.Text",
                cat.categoryName + "  (" + cat.categoryId + ")");
            cmd.set("#CategoryCards[" + i + "] #FileInfo.Text",
                count + " challenge" + (count == 1 ? "" : "s"));
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#CategoryCards[" + i + "] #EditButton",
                EventData.of("Button", "Edit").append("CategoryId", cat.categoryId), false);
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CreateButton",
            EventData.of("Button", "Create").append("@NewCategoryId", "#NewCategoryIdField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#QuestFilesButton",
            EventData.of("Button", "QuestFiles"), false);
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
                if (data.categoryId != null)
                    manager.openCategory(playerRef, store, ref, session.world, data.categoryId);
            }
            case "Create" -> {
                String raw = data.newCategoryId != null ? data.newCategoryId.trim() : "";
                String catId = raw.toLowerCase().replaceAll("[^a-z0-9_]", "_");
                if (catId.isBlank()) {
                    playerRef.sendMessage(Message.raw("Please enter a category ID.").color(Color.RED));
                    return;
                }
                boolean exists = session.categoryDrafts != null && session.categoryDrafts.stream()
                    .anyMatch(c -> c.categoryId.equals(catId));
                if (exists) {
                    playerRef.sendMessage(Message.raw("Category already exists: " + catId).color(Color.RED));
                    return;
                }
                CategoryDraft newCat = new CategoryDraft(catId, toTitleCase(catId));
                if (session.categoryDrafts == null) session.categoryDrafts = new ArrayList<>();
                session.categoryDrafts.add(newCat);
                session.currentCategoryId = catId;
                playerRef.sendMessage(Message.raw(
                    "Created new category: " + catId + ".yml  — edit it below.").color(Color.GREEN));
                manager.openCategory(playerRef, store, ref, session.world, catId);
            }
            case "QuestFiles" ->
                manager.openHome(playerRef, store, ref, session.world);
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
            .addField(new KeyedCodec<>("Button",          Codec.STRING), (d, v) -> d.button = v,        d -> d.button)
            .addField(new KeyedCodec<>("CategoryId",      Codec.STRING), (d, v) -> d.categoryId = v,    d -> d.categoryId)
            .addField(new KeyedCodec<>("@NewCategoryId",  Codec.STRING), (d, v) -> d.newCategoryId = v, d -> d.newCategoryId)
            .build();

        private String button;
        private String categoryId;
        private String newCategoryId;
    }
}
