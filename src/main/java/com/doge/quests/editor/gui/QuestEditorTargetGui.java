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
import java.util.stream.Collectors;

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
        boolean hasIcon = action != QuestAction.WALK && action != QuestAction.SWIM;
        cmd.append(hasIcon
            ? "Pages/DogeQuests/QuestEditor_Target.ui"
            : "Pages/DogeQuests/QuestEditor_Target_NoIcon.ui");

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());

        // Filter by search
        String search = session.targetSearch != null ? session.targetSearch.toLowerCase() : "";
        List<HytaleTypes.TargetEntry> all = HytaleTypes.forAction(action).stream()
            .filter(t -> search.isBlank()
                || t.display().toLowerCase().contains(search)
                || t.id().toLowerCase().contains(search)
                || t.category().toLowerCase().contains(search))
            .collect(Collectors.toList());

        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / PER_PAGE));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));

        int from = clampedPage * PER_PAGE;
        int to   = Math.min(from + PER_PAGE, all.size());
        List<HytaleTypes.TargetEntry> items = all.subList(from, to);

        cmd.set("#ActionLabel.Text", HytaleTypes.actionLabel(action));
        cmd.set("#PageLabel.Text", "Page " + (clampedPage + 1) + " / " + totalPages);

        // Pre-fill search field
        if (!search.isBlank()) cmd.set("#SearchField.Value", session.targetSearch);

        // Pre-fill amount field
        if (session.pendingObjective != null && session.pendingObjective.amount > 1) {
            cmd.set("#AmountField.Value", String.valueOf(session.pendingObjective.amount));
        }

        // Collect currently selected targets
        List<String> selectedIds = new java.util.ArrayList<>();
        if (session.pendingObjective != null
                && session.pendingObjective.target != null
                && !session.pendingObjective.target.isBlank()) {
            for (String t : session.pendingObjective.target.split("\\|")) {
                String s = t.trim();
                if (!s.isEmpty()) selectedIds.add(s);
            }
        }

        // Selected targets list
        if (selectedIds.isEmpty()) {
            cmd.set("#SelectedHeader.Text", "Selected: none");
        } else {
            cmd.set("#SelectedHeader.Text", "Selected (" + selectedIds.size() + "):");
            for (int i = 0; i < selectedIds.size(); i++) {
                String selId = selectedIds.get(i);
                HytaleTypes.TargetEntry entry = HytaleTypes.forAction(action).stream()
                    .filter(te -> te.id().equals(selId)).findFirst().orElse(null);
                String label = entry != null ? entry.display() + "  (" + selId + ")" : selId;
                cmd.append("#SelectedCards", "Pages/DogeQuests/QuestEditor_SelectedEntry.ui");
                cmd.set("#SelectedCards[" + i + "] #SelIcon.ItemId", selId);
                cmd.set("#SelectedCards[" + i + "] #SelLabel.Text", label);
            }
        }

        // Target list entries — mark already-selected with [-] prefix
        for (int i = 0; i < items.size(); i++) {
            HytaleTypes.TargetEntry t = items.get(i);
            boolean sel = selectedIds.contains(t.id());
            cmd.append("#TargetCards", "Pages/DogeQuests/QuestEditor_TargetEntry.ui");
            cmd.set("#TargetCards[" + i + "] #CategoryLabel.Text", "[" + t.category() + "]");
            cmd.set("#TargetCards[" + i + "] #SelectButton.Text",
                (sel ? "[-] " : "") + t.display() + "  (" + t.id() + ")");
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#TargetCards[" + i + "] #SelectButton",
                EventData.of("Button", "Select").append("TargetId", t.id()), false);
        }

        // Search button — capture field value with @ prefix
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#SearchButton",
            EventData.of("Button", "Search").append("@SearchQuery", "#SearchField.Value"), false);

        // Pre-fill icon field (not shown for WALK/SWIM)
        if (hasIcon && session.pendingObjective != null && session.pendingObjective.icon != null
                && !session.pendingObjective.icon.isBlank())
            cmd.set("#IconField.Value", session.pendingObjective.icon);

        // Add button — capture all fields with @ prefix
        EventData addObjData = EventData.of("Button", "AddObj")
            .append("@CustomTarget", "#CustomTargetField.Value")
            .append("@Amount", "#AmountField.Value");
        if (hasIcon) addObjData = addObjData.append("@Icon", "#IconField.Value");
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#AddObjButton", addObjData, false);

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#PrevButton",
            EventData.of("Button", "Prev"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#NextButton",
            EventData.of("Button", "Next"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.button == null) return;

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());

        String search = session.targetSearch != null ? session.targetSearch.toLowerCase() : "";
        List<HytaleTypes.TargetEntry> all = HytaleTypes.forAction(action).stream()
            .filter(t -> search.isBlank()
                || t.display().toLowerCase().contains(search)
                || t.id().toLowerCase().contains(search)
                || t.category().toLowerCase().contains(search))
            .collect(Collectors.toList());
        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / PER_PAGE));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));

        switch (data.button) {
            case "Select" -> {
                // Toggle the clicked target in the selection list, then reload
                if (data.targetId != null) {
                    if (session.pendingObjective == null) session.pendingObjective = new ObjectiveDraft();
                    String existing = session.pendingObjective.target != null ? session.pendingObjective.target : "";
                    java.util.List<String> targets = new java.util.ArrayList<>();
                    for (String t : existing.split("\\|")) { String s = t.trim(); if (!s.isEmpty()) targets.add(s); }
                    boolean wasEmpty = targets.isEmpty();
                    if (targets.contains(data.targetId)) targets.remove(data.targetId);
                    else targets.add(data.targetId);
                    session.pendingObjective.action = action;
                    session.pendingObjective.target = String.join("|", targets);
                    // Auto-fill icon from first selected target if none set yet
                    // Skip for EXPLORE/WALK/SWIM — their targets are not valid item IDs
                    boolean iconFromTarget = action != com.doge.quests.model.QuestAction.EXPLORE
                        && action != com.doge.quests.model.QuestAction.WALK
                        && action != com.doge.quests.model.QuestAction.SWIM
                        && action != com.doge.quests.model.QuestAction.HARVEST;
                    if (iconFromTarget && wasEmpty && !targets.isEmpty()
                            && (session.pendingObjective.icon == null || session.pendingObjective.icon.isBlank()))
                        session.pendingObjective.icon = data.targetId;
                    manager.openTargetPicker(playerRef, store, ref, session.world, action, page);
                }
            }
            case "Search" -> {
                session.targetSearch = data.searchQuery != null ? data.searchQuery.trim() : "";
                manager.openTargetPicker(playerRef, store, ref, session.world, action, 0);
            }
            case "AddObj" -> {
                // Use selected list; fall back to custom field if nothing selected
                String selectedTarget = session.pendingObjective != null
                    && session.pendingObjective.target != null
                    && !session.pendingObjective.target.isBlank()
                    ? session.pendingObjective.target : "";
                String customField = data.customTarget != null ? data.customTarget.trim() : "";
                String targetId = selectedTarget.isBlank() ? customField : selectedTarget;
                if (!customField.isBlank() && !selectedTarget.isBlank()) {
                    // merge custom field entry with selected list
                    java.util.List<String> merged = new java.util.ArrayList<>();
                    for (String t : selectedTarget.split("\\|")) { String s = t.trim(); if (!s.isEmpty()) merged.add(s); }
                    if (!merged.contains(customField)) merged.add(customField);
                    targetId = String.join("|", merged);
                }
                if (targetId.isBlank()) {
                    playerRef.sendMessage(Message.raw(
                        "Select a target from the list or type a custom ID.")
                        .color(Color.RED));
                    return;
                }

                int amount = 1;
                if (data.amount != null && !data.amount.isBlank()) {
                    try { amount = Math.max(1, Integer.parseInt(data.amount.trim())); }
                    catch (NumberFormatException ignored) {}
                }

                if (session.pendingObjective == null) session.pendingObjective = new ObjectiveDraft();
                session.pendingObjective.target = targetId;
                session.pendingObjective.amount = amount;
                if (data.icon != null && !data.icon.isBlank())
                    session.pendingObjective.icon = data.icon.trim();

                playerRef.sendMessage(Message.raw(
                    "Objective added: " + session.pendingObjective.action.name()
                    + " " + targetId + " x" + amount).color(Color.GREEN));

                if (session.editObjDetail) {
                    // Return to the obj-detail popup after updating the objective's targets
                    int editIdx = session.editingObjIdx;
                    ObjectiveDraft updated = session.pendingObjective;
                    updated.amount = amount;
                    ObjectiveDraft liveObj = null;
                    if (session.editingChallenge) {
                        com.doge.quests.editor.ChallengeDraft ch = session.getCurrentChallenge();
                        if (ch != null && editIdx >= 0 && editIdx < ch.objectives.size()) {
                            ch.objectives.get(editIdx).target = updated.target;
                            liveObj = ch.objectives.get(editIdx);
                        }
                    } else {
                        QuestDraft q = session.getCurrentQuest();
                        if (q != null && editIdx >= 0 && editIdx < q.objectives.size()) {
                            q.objectives.get(editIdx).target = updated.target;
                            liveObj = q.objectives.get(editIdx);
                        }
                    }
                    Runnable closeRunnable = session.objDetailOnClose;
                    session.pendingObjective = null;
                    session.editingObjIdx    = -1;
                    session.editObjDetail    = false;
                    session.objDetailOnClose = null;
                    com.hypixel.hytale.server.core.entity.entities.Player pl =
                        store.getComponent(ref, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
                    if (liveObj != null) {
                        ObjectiveDraft finalObj = liveObj;
                        pl.getPageManager().openCustomPage(ref, store,
                            new QuestEditorObjDetailGui(playerRef, manager, finalObj, editIdx, closeRunnable));
                    } else if (closeRunnable != null) {
                        closeRunnable.run();
                    }
                } else if (session.editingChallenge) {
                    com.doge.quests.editor.ChallengeDraft ch = session.getCurrentChallenge();
                    if (ch != null) {
                        int editIdx = session.editingObjIdx;
                        if (editIdx >= 0 && editIdx < ch.objectives.size()) {
                            ch.objectives.set(editIdx, session.pendingObjective);
                        } else {
                            ch.objectives.add(session.pendingObjective);
                        }
                    }
                    session.pendingObjective = null;
                    session.editingObjIdx = -1;
                    manager.openChallenge(playerRef, store, ref, session.world,
                        session.currentCategoryId, session.currentChallengeIdx);
                } else {
                    QuestDraft q = session.getCurrentQuest();
                    if (q != null) {
                        int editIdx = session.editingObjIdx;
                        if (editIdx >= 0 && editIdx < q.objectives.size()) {
                            q.objectives.set(editIdx, session.pendingObjective);
                        } else {
                            q.objectives.add(session.pendingObjective);
                        }
                    }
                    session.pendingObjective = null;
                    session.editingObjIdx = -1;
                    manager.openQuest(playerRef, store, ref, session.world,
                        session.currentFileId, session.currentQuestIdx);
                }
            }
            case "Prev" ->
                manager.openTargetPicker(playerRef, store, ref, session.world, action,
                    Math.max(0, clampedPage - 1));
            case "Next" ->
                manager.openTargetPicker(playerRef, store, ref, session.world, action,
                    Math.min(totalPages - 1, clampedPage + 1));
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button",        Codec.STRING), (d, v) -> d.button = v,       d -> d.button)
            .addField(new KeyedCodec<>("TargetId",      Codec.STRING), (d, v) -> d.targetId = v,     d -> d.targetId)
            .addField(new KeyedCodec<>("@SearchQuery",  Codec.STRING), (d, v) -> d.searchQuery = v,  d -> d.searchQuery)
            .addField(new KeyedCodec<>("@CustomTarget", Codec.STRING), (d, v) -> d.customTarget = v, d -> d.customTarget)
            .addField(new KeyedCodec<>("@Icon",         Codec.STRING), (d, v) -> d.icon = v,         d -> d.icon)
            .addField(new KeyedCodec<>("@Amount",       Codec.STRING), (d, v) -> d.amount = v,       d -> d.amount)
            .build();

        private String button;
        private String targetId;
        private String searchQuery;
        private String customTarget;
        private String icon;
        private String amount;
    }
}
