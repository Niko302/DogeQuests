package com.doge.quests.editor.gui;

import com.doge.quests.editor.ChallengeDraft;
import com.doge.quests.editor.HytaleTypes;
import com.doge.quests.editor.ObjectiveDraft;
import com.doge.quests.editor.QuestDraft;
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
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.awt.Color;

public class QuestEditorDistanceGui extends InteractiveCustomUIPage<QuestEditorDistanceGui.Data> {

    private final QuestEditorManager manager;
    private final QuestAction action;

    public QuestEditorDistanceGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager, QuestAction action) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.action  = action;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_Distance.ui");

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        cmd.set("#ActionLabel.Text", HytaleTypes.actionLabel(action));

        if (session.pendingObjective != null && session.pendingObjective.amount > 1)
            cmd.set("#AmountField.Value", String.valueOf(session.pendingObjective.amount));

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#ConfirmButton",
            EventData.of("Button", "Confirm")
                .append("@Amount", "#AmountField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#BackButton",
            EventData.of("Button", "Back"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.button == null) return;

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        Player player = store.getComponent(ref, Player.getComponentType());

        switch (data.button) {
            case "Confirm" -> {
                int amount = 1;
                if (data.amount != null && !data.amount.isBlank()) {
                    try { amount = Math.max(1, Integer.parseInt(data.amount.trim())); }
                    catch (NumberFormatException ignored) {
                        playerRef.sendMessage(Message.raw("Please enter a valid number.").color(Color.RED));
                        return;
                    }
                }

                if (session.pendingObjective == null) session.pendingObjective = new ObjectiveDraft();
                session.pendingObjective.action = action;
                session.pendingObjective.target = "blocks";
                session.pendingObjective.amount = amount;
                if (session.editObjDetail) {
                    int editIdx = session.editingObjIdx;
                    ObjectiveDraft updated = session.pendingObjective;
                    ObjectiveDraft liveObj = null;
                    if (session.editingChallenge) {
                        ChallengeDraft ch = session.getCurrentChallenge();
                        if (ch != null && editIdx >= 0 && editIdx < ch.objectives.size()) {
                            ch.objectives.get(editIdx).amount = updated.amount;
                            liveObj = ch.objectives.get(editIdx);
                        }
                    } else {
                        QuestDraft q = session.getCurrentQuest();
                        if (q != null && editIdx >= 0 && editIdx < q.objectives.size()) {
                            q.objectives.get(editIdx).amount = updated.amount;
                            liveObj = q.objectives.get(editIdx);
                        }
                    }
                    Runnable closeRunnable = session.objDetailOnClose;
                    session.pendingObjective = null;
                    session.editingObjIdx    = -1;
                    session.editObjDetail    = false;
                    session.objDetailOnClose = null;
                    if (liveObj != null) {
                        ObjectiveDraft finalObj = liveObj;
                        player.getPageManager().openCustomPage(ref, store,
                            new QuestEditorObjDetailGui(playerRef, manager, finalObj, editIdx, closeRunnable));
                    } else if (closeRunnable != null) {
                        closeRunnable.run();
                    }
                } else if (session.editingChallenge) {
                    ChallengeDraft ch = session.getCurrentChallenge();
                    if (ch != null) {
                        int editIdx = session.editingObjIdx;
                        if (editIdx >= 0 && editIdx < ch.objectives.size())
                            ch.objectives.set(editIdx, session.pendingObjective);
                        else
                            ch.objectives.add(session.pendingObjective);
                    }
                    session.pendingObjective = null;
                    session.editingObjIdx    = -1;
                    manager.openChallenge(playerRef, store, ref, session.world,
                        session.currentCategoryId, session.currentChallengeIdx);
                } else {
                    QuestDraft q = session.getCurrentQuest();
                    if (q != null) {
                        int editIdx = session.editingObjIdx;
                        if (editIdx >= 0 && editIdx < q.objectives.size())
                            q.objectives.set(editIdx, session.pendingObjective);
                        else
                            q.objectives.add(session.pendingObjective);
                    }
                    session.pendingObjective = null;
                    session.editingObjIdx    = -1;
                    manager.openQuest(playerRef, store, ref, session.world,
                        session.currentFileId, session.currentQuestIdx);
                }
            }
            case "Back" -> {
                player.getPageManager().openCustomPage(ref, store,
                    new QuestEditorObjActionGui(playerRef, manager));
            }
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button",  Codec.STRING), (d, v) -> d.button = v, d -> d.button)
            .addField(new KeyedCodec<>("@Amount", Codec.STRING), (d, v) -> d.amount = v, d -> d.amount)
            .build();

        private String button;
        private String amount;
    }
}
