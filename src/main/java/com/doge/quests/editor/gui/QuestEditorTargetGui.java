package com.doge.quests.editor.gui;

import com.doge.quests.editor.ObjectiveDraft;
import com.doge.quests.editor.QuestDraft;
import com.doge.quests.editor.QuestEditorManager;
import com.doge.quests.editor.QuestEditorSession;
import com.doge.quests.editor.HytaleTypes;
import com.doge.quests.model.QuestAction;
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
import java.util.List;

public class QuestEditorTargetGui extends InteractiveCustomUIPage<QuestEditorTargetGui.Data> {

    private static final int PER_PAGE = 12;

    private final QuestEditorManager manager;
    private final QuestAction action;
    private final int page;

    public QuestEditorTargetGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager,
                                QuestAction action, int page) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.action = action;
        this.page = page;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_Target.ui");

        List<HytaleTypes.TargetEntry> all = HytaleTypes.forAction(action);
        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / PER_PAGE));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));

        int from = clampedPage * PER_PAGE;
        int to   = Math.min(from + PER_PAGE, all.size());
        List<HytaleTypes.TargetEntry> items = all.subList(from, to);

        cmd.set("#ActionLabel.Text", HytaleTypes.actionLabel(action));
        cmd.set("#PageLabel.Text", "Page " + (clampedPage + 1) + " / " + totalPages);

        for (int i = 0; i < items.size(); i++) {
            HytaleTypes.TargetEntry t = items.get(i);
            cmd.append("#TargetCards", "Pages/DogeQuests/QuestEditor_TargetEntry.ui");
            cmd.set("#TargetCards[" + i + "] #CategoryLabel.Text", "[" + t.category() + "]");
            cmd.set("#TargetCards[" + i + "] #SelectButton.Text", t.display() + "  (" + t.id() + ")");
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#TargetCards[" + i + "] #SelectButton",
                EventData.of("Button", "Select").append("TargetId", t.id()), false);
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#PrevButton",
            EventData.of("Button", "Prev"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#NextButton",
            EventData.of("Button", "Next"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CustomButton",
            EventData.of("Button", "Custom"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.button == null) return;

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        List<HytaleTypes.TargetEntry> all = HytaleTypes.forAction(action);
        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / PER_PAGE));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));

        switch (data.button) {
            case "Select" -> {
                if (data.targetId != null) {
                    if (session.pendingObjective == null) session.pendingObjective = new ObjectiveDraft();
                    session.pendingObjective.target = data.targetId;
                    session.awaitingChatInput = "obj_amount";
                    playerRef.sendMessage(Message.raw(
                        "Selected: " + data.targetId + "  —  type the amount in chat (e.g. 30):")
                        .color(new Color(0xFFAA00)));
                }
            }
            case "Prev" ->
                manager.openTargetPicker(playerRef, store, ref, session.world, action,
                    Math.max(0, clampedPage - 1));
            case "Next" ->
                manager.openTargetPicker(playerRef, store, ref, session.world, action,
                    Math.min(totalPages - 1, clampedPage + 1));
            case "Custom" -> {
                session.awaitingChatInput = "custom_target";
                playerRef.sendMessage(Message.raw(
                    "Type the custom target ID (e.g. stone, wolf, oak_log):")
                    .color(new Color(0xFFAA00)));
            }
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .addField(new KeyedCodec<>("TargetId", Codec.STRING), (d, v) -> d.targetId = v, d -> d.targetId)
            .build();

        private String button;
        private String targetId;
    }
}
