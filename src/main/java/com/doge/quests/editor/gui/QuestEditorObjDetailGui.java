package com.doge.quests.editor.gui;

import com.doge.quests.editor.HytaleTypes;
import com.doge.quests.editor.ObjectiveDraft;
import com.doge.quests.editor.QuestEditorManager;
import com.doge.quests.editor.QuestEditorSession;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

public class QuestEditorObjDetailGui extends InteractiveCustomUIPage<QuestEditorObjDetailGui.Data> {

    private final QuestEditorManager manager;
    private final ObjectiveDraft obj;
    private final int objIdx;
    private final Runnable onClose;

    public QuestEditorObjDetailGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager,
                                   ObjectiveDraft obj, int objIdx, Runnable onClose) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.obj     = obj;
        this.objIdx  = objIdx;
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
            cmd.append("#TargetCards", "Pages/DogeQuests/QuestEditor_EditableTargetEntry.ui");
            cmd.set("#TargetCards[" + i + "] #SelIcon.ItemId", t);
            cmd.set("#TargetCards[" + i + "] #SelLabel.Text", label);
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#TargetCards[" + i + "] #RemoveBtn",
                EventData.of("Button", "Remove").append("Idx", String.valueOf(i)), false);
        }

        cmd.set("#AddTargetButton.Text", targets.length > 1 ? "[OR]" : "[+]");
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#AddTargetButton",
            EventData.of("Button", "AddTarget"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Button", "Close"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.button == null) return;

        Player player = store.getComponent(ref, Player.getComponentType());
        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());

        switch (data.button) {
            case "Remove" -> {
                if (data.idx != null) {
                    int removeIdx = Integer.parseInt(data.idx);
                    String[] parts = obj.target == null ? new String[0] : obj.target.split("\\|");
                    List<String> list = new ArrayList<>();
                    for (String p : parts) { String s = p.trim(); if (!s.isEmpty()) list.add(s); }
                    if (removeIdx >= 0 && removeIdx < list.size()) {
                        list.remove(removeIdx);
                        obj.target = String.join("|", list);
                    }
                    player.getPageManager().openCustomPage(ref, store,
                        new QuestEditorObjDetailGui(playerRef, manager, obj, objIdx, onClose));
                }
            }
            case "AddTarget" -> {
                session.pendingObjective = new ObjectiveDraft();
                session.pendingObjective.action = obj.action;
                session.pendingObjective.target = obj.target != null ? obj.target : "";
                session.pendingObjective.amount = obj.amount;
                session.pendingObjective.icon   = obj.icon;
                session.editingObjIdx    = objIdx;
                session.editObjDetail    = true;
                session.objDetailOnClose = onClose;
                if (obj.action == com.doge.quests.model.QuestAction.WALK
                        || obj.action == com.doge.quests.model.QuestAction.SWIM) {
                    player.getPageManager().openCustomPage(ref, store,
                        new QuestEditorDistanceGui(playerRef, manager, obj.action));
                } else {
                    manager.openTargetPicker(playerRef, store, ref, session.world, obj.action, 0);
                }
            }
            case "Close" -> {
                session.editObjDetail    = false;
                session.objDetailOnClose = null;
                if (onClose != null) onClose.run();
            }
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button", Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .addField(new KeyedCodec<>("Idx",    Codec.STRING), (d, v) -> d.idx    = v, d -> d.idx)
            .build();
        private String button;
        private String idx;
    }
}
