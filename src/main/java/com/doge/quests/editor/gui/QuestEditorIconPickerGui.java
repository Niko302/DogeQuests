package com.doge.quests.editor.gui;

import com.doge.quests.editor.HytaleTypes;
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
import java.util.List;
import java.util.stream.Collectors;

public class QuestEditorIconPickerGui extends InteractiveCustomUIPage<QuestEditorIconPickerGui.Data> {

    private static final int PER_PAGE = 12;

    private final QuestEditorManager manager;
    private final int page;

    public QuestEditorIconPickerGui(@Nonnull PlayerRef playerRef, QuestEditorManager manager, int page) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.page    = page;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestEditor_IconPicker.ui");

        QuestEditorSession session = manager.getOrCreateSession(playerRef.getUuid());
        String search = session.targetSearch != null ? session.targetSearch.toLowerCase() : "";

        List<HytaleTypes.TargetEntry> all = HytaleTypes.getIconEntries().stream()
            .filter(e -> search.isBlank()
                || e.display().toLowerCase().contains(search)
                || e.id().toLowerCase().contains(search)
                || e.category().toLowerCase().contains(search))
            .collect(Collectors.toList());

        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / PER_PAGE));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));
        int from = clampedPage * PER_PAGE;
        int to   = Math.min(from + PER_PAGE, all.size());
        List<HytaleTypes.TargetEntry> items = all.subList(from, to);

        cmd.set("#PageLabel.Text", "Page " + (clampedPage + 1) + " / " + totalPages);
        if (!search.isBlank()) cmd.set("#SearchField.Value", session.targetSearch);

        String current = session.pendingDisplayIcon;
        if (current != null && !current.isBlank()) {
            cmd.set("#PreviewIcon.ItemId", current);
            cmd.set("#PreviewLabel.Text", current);
        }

        for (int i = 0; i < items.size(); i++) {
            HytaleTypes.TargetEntry e = items.get(i);
            boolean sel = e.id().equals(current);
            cmd.append("#ItemCards", "Pages/DogeQuests/QuestEditor_TargetEntry.ui");
            cmd.set("#ItemCards[" + i + "] #CategoryLabel.Text", "[" + e.category() + "]");
            cmd.set("#ItemCards[" + i + "] #SelectButton.Text",
                (sel ? "* " : "") + e.display() + "  (" + e.id() + ")");
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#ItemCards[" + i + "] #SelectButton",
                EventData.of("Button", "Pick").append("IconId", e.id()), false);
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#SearchButton",
            EventData.of("Button", "Search").append("@SearchQuery", "#SearchField.Value"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#ClearButton",
            EventData.of("Button", "Clear"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#ConfirmButton",
            EventData.of("Button", "Confirm"), false);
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
        Player player = store.getComponent(ref, Player.getComponentType());

        String search = session.targetSearch != null ? session.targetSearch.toLowerCase() : "";
        List<HytaleTypes.TargetEntry> all = HytaleTypes.getIconEntries().stream()
            .filter(e -> search.isBlank()
                || e.display().toLowerCase().contains(search)
                || e.id().toLowerCase().contains(search)
                || e.category().toLowerCase().contains(search))
            .collect(Collectors.toList());
        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / PER_PAGE));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));

        switch (data.button) {
            case "Pick" -> {
                if (data.iconId != null) {
                    session.pendingDisplayIcon = data.iconId;
                    player.getPageManager().openCustomPage(ref, store,
                        new QuestEditorIconPickerGui(playerRef, manager, clampedPage));
                }
            }
            case "Clear" -> {
                session.pendingDisplayIcon = null;
                player.getPageManager().openCustomPage(ref, store,
                    new QuestEditorIconPickerGui(playerRef, manager, clampedPage));
            }
            case "Search" -> {
                session.targetSearch = data.searchQuery != null ? data.searchQuery.trim() : "";
                player.getPageManager().openCustomPage(ref, store,
                    new QuestEditorIconPickerGui(playerRef, manager, 0));
            }
            case "Confirm" -> {
                session.targetSearch = "";
                returnToEditor(player, ref, store, session);
            }
            case "Prev" -> player.getPageManager().openCustomPage(ref, store,
                new QuestEditorIconPickerGui(playerRef, manager, Math.max(0, clampedPage - 1)));
            case "Next" -> player.getPageManager().openCustomPage(ref, store,
                new QuestEditorIconPickerGui(playerRef, manager,
                    Math.min(totalPages - 1, clampedPage + 1)));
        }
    }

    private void returnToEditor(Player player, Ref<EntityStore> ref, Store<EntityStore> store,
                                QuestEditorSession session) {
        String ctx = session.iconPickerContext;
        if ("category".equals(ctx)) {
            player.getPageManager().openCustomPage(ref, store,
                new QuestEditorCategoryGui(playerRef, manager));
        } else if ("challenge".equals(ctx)) {
            player.getPageManager().openCustomPage(ref, store,
                new QuestEditorChallengeGui(playerRef, manager));
        } else {
            player.getPageManager().openCustomPage(ref, store,
                new QuestEditorQuestGui(playerRef, manager));
        }
    }

    public static class Data {
        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Button",       Codec.STRING), (d, v) -> d.button      = v, d -> d.button)
            .addField(new KeyedCodec<>("IconId",       Codec.STRING), (d, v) -> d.iconId       = v, d -> d.iconId)
            .addField(new KeyedCodec<>("@SearchQuery", Codec.STRING), (d, v) -> d.searchQuery  = v, d -> d.searchQuery)
            .build();
        private String button, iconId, searchQuery;
    }
}
