package com.doge.quests.editor.gui;

import com.doge.quests.editor.HytaleTypes;
import com.doge.quests.editor.ObjectiveDraft;
import com.doge.quests.editor.QuestEditorManager;
import com.doge.quests.editor.QuestEditorSession;
import com.doge.quests.model.QuestAction;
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

public class QuestEditorObjActionGui extends InteractiveCustomUIPage<QuestEditorObjActionGui.Data> {

    private final QuestEditorManager manager;

    public QuestEditorObjActionGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_ObjAction.ui");

        for (QuestAction a : QuestAction.values()) {
            String name = a.name().charAt(0) + a.name().substring(1).toLowerCase();
            cmd.set("#" + name + "Icon.ItemId", HytaleTypes.actionIcon(a));
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#BreakButton",   EventData.of("Button", "BREAK"),   false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#PlaceButton",   EventData.of("Button", "PLACE"),   false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#KillButton",    EventData.of("Button", "KILL"),    false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#HarvestButton", EventData.of("Button", "HARVEST"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#ExploreButton", EventData.of("Button", "EXPLORE"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#WalkButton",    EventData.of("Button", "WALK"),    false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#SwimButton",    EventData.of("Button", "SWIM"),    false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#BackButton",    EventData.of("Button", "Back"),    false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.button == null) return;

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());

        if (data.button.equals("Back")) {
            if (session.editingChallenge) {
                manager.openChallenge(playerRef, store, ref, session.world,
                    session.currentCategoryId, session.currentChallengeIdx);
            } else {
                manager.openQuest(playerRef, store, ref, session.world,
                    session.currentFileId, session.currentQuestIdx);
            }
            return;
        }

        try {
            QuestAction action = QuestAction.fromString(data.button);
            if (session.pendingObjective == null) session.pendingObjective = new ObjectiveDraft();
            session.pendingObjective.action = action;
            if (!com.doge.quests.editor.HytaleTypes.hasTargetPicker(action)) {
                session.pendingObjective.target = "blocks";
                com.hypixel.hytale.server.core.entity.entities.Player player =
                    store.getComponent(ref, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
                player.getPageManager().openCustomPage(ref, store,
                    new QuestEditorDistanceGui(playerRef, manager, action));
            } else {
                manager.openTargetPicker(playerRef, store, ref, session.world, action, 0);
            }
        } catch (Exception ignored) {}
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .build();

        private String button;
    }
}
