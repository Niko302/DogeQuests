package com.doge.quests.editor.gui;

import com.doge.quests.editor.HytaleTypes;
import com.doge.quests.editor.ObjectiveDraft;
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

public class QuestEditorObjDetailGui extends InteractiveCustomUIPage<QuestEditorObjDetailGui.Data> {

    private final ObjectiveDraft obj;
    private final Runnable onClose;

    public QuestEditorObjDetailGui(@Nonnull PlayerRef playerRef, ObjectiveDraft obj, Runnable onClose) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.obj     = obj;
        this.onClose = onClose;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_ObjDetail.ui");

        cmd.set("#ObjActionLabel.Text", HytaleTypes.actionLabel(obj.action));
        cmd.set("#ObjDescLabel.Text", obj.describe());

        String[] targets = obj.target == null || obj.target.isBlank()
            ? new String[0] : obj.target.split("\\|");

        for (int i = 0; i < targets.length; i++) {
            String t = targets[i].trim();
            HytaleTypes.TargetEntry entry = HytaleTypes.forAction(obj.action).stream()
                .filter(te -> te.id().equals(t)).findFirst().orElse(null);
            String label = entry != null ? entry.display() + "  (" + t + ")" : t;
            cmd.append("#TargetCards", "Pages/DogeQuests/QuestEditor_SelectedEntry.ui");
            cmd.set("#TargetCards[" + i + "] #SelIcon.ItemId", t);
            cmd.set("#TargetCards[" + i + "] #SelLabel.Text", label);
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Button", "Close"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if ("Close".equals(data.button) && onClose != null) {
            onClose.run();
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .build();
        private String button;
    }
}
