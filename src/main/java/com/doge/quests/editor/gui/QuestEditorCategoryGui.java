package com.doge.quests.editor.gui;

import com.doge.quests.editor.CategoryDraft;
import com.doge.quests.editor.ChallengeDraft;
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

public class QuestEditorCategoryGui extends InteractiveCustomUIPage<QuestEditorCategoryGui.Data> {

    private final QuestEditorManager manager;

    public QuestEditorCategoryGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_Category.ui");

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        CategoryDraft cat = session.getCurrentCategory();
        if (cat == null) return;

        // Consume pending icon from icon picker
        if (session.pendingDisplayIcon != null) {
            cat.icon = session.pendingDisplayIcon;
            session.pendingDisplayIcon = null;
        }

        cmd.set("#CategoryNameField.Value", cat.categoryName);

        if (cat.icon != null && !cat.icon.isBlank()) {
            cmd.set("#CategoryIconPreview.ItemId", cat.icon);
            cmd.set("#CategoryIconLabel.Text", cat.icon);
        }

        for (int i = 0; i < cat.challenges.size(); i++) {
            ChallengeDraft ch = cat.challenges.get(i);
            cmd.append("#ChallengeCards", "Pages/DogeQuests/QuestEditor_CategoryEntry.ui");
            cmd.set("#ChallengeCards[" + i + "] #ChallengeName.Text", ch.name);
            String descPreview = ch.description != null && !ch.description.isBlank()
                ? ch.description.length() > 60 ? ch.description.substring(0, 60) + "…" : ch.description
                : ch.localId;
            cmd.set("#ChallengeCards[" + i + "] #ChallengeDesc.Text", descPreview);

            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#ChallengeCards[" + i + "] #EditChallengeButton",
                EventData.of("Button", "EditChallenge").append("ChallengeIdx", String.valueOf(i)), false);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#ChallengeCards[" + i + "] #DuplicateChallengeButton",
                EventData.of("Button", "DuplicateChallenge").append("ChallengeIdx", String.valueOf(i)), false);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#ChallengeCards[" + i + "] #DeleteChallengeButton",
                EventData.of("Button", "DeleteChallenge").append("ChallengeIdx", String.valueOf(i)), false);
        }

        evt.addEventBinding(CustomUIEventBindingType.ValueChanged, "#CategoryNameField",
            EventData.of("@CategoryName", "#CategoryNameField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#SetIconButton",
            EventData.of("Button", "SetIcon"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#AddChallengeButton",
            EventData.of("Button", "AddChallenge"), false);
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
        CategoryDraft cat = session.getCurrentCategory();

        if (data.categoryName != null && cat != null) cat.categoryName = data.categoryName;

        if (data.button == null) return;

        switch (data.button) {
            case "SetIcon" -> {
                session.iconPickerContext = "category";
                session.targetSearch = "";
                var player = store.getComponent(ref, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
                player.getPageManager().openCustomPage(ref, store,
                    new QuestEditorIconPickerGui(playerRef, manager, 0));
            }
            case "EditChallenge" -> {
                if (data.challengeIdx != null) {
                    int idx = Integer.parseInt(data.challengeIdx);
                    manager.openChallenge(playerRef, store, ref, session.world,
                        session.currentCategoryId, idx);
                }
            }
            case "DuplicateChallenge" -> {
                if (data.challengeIdx != null && cat != null) {
                    int idx = Integer.parseInt(data.challengeIdx);
                    if (idx >= 0 && idx < cat.challenges.size())
                        cat.challenges.add(idx + 1, cat.challenges.get(idx).copy());
                    manager.openCategory(playerRef, store, ref, session.world, session.currentCategoryId);
                }
            }
            case "DeleteChallenge" -> {
                if (data.challengeIdx != null && cat != null) {
                    int idx = Integer.parseInt(data.challengeIdx);
                    if (idx >= 0 && idx < cat.challenges.size()) cat.challenges.remove(idx);
                    manager.openCategory(playerRef, store, ref, session.world, session.currentCategoryId);
                }
            }
            case "AddChallenge" ->
                manager.openChallenge(playerRef, store, ref, session.world, session.currentCategoryId, -1);
            case "Save" ->
                manager.saveCurrentCategory(session);
            case "Back" ->
                manager.openChallengesHome(playerRef, store, ref, session.world);
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .addField(new KeyedCodec<>("ChallengeIdx", Codec.STRING), (d, v) -> d.challengeIdx = v, d -> d.challengeIdx)
            .addField(new KeyedCodec<>("@CategoryName", Codec.STRING), (d, v) -> d.categoryName = v, d -> d.categoryName)
            .build();

        private String button;
        private String challengeIdx;
        private String categoryName;
    }
}
