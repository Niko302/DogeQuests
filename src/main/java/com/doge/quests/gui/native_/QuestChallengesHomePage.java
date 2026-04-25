package com.doge.quests.gui.native_;

import com.doge.quests.challenge.ChallengeCategory;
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
import java.util.List;

public class QuestChallengesHomePage extends InteractiveCustomUIPage<QuestChallengesHomePage.Data> {

    private final QuestNativeGuiManager manager;
    private final List<ChallengeCategory> categories;

    public QuestChallengesHomePage(@Nonnull PlayerRef playerRef, QuestNativeGuiManager manager,
                                   List<ChallengeCategory> categories) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.categories = categories;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestJournal_ChallengesHome.ui");

        if (categories.isEmpty()) {
            cmd.append("#CategoryCards", "Pages/DogeQuests/QuestJournal_CatButton.ui");
            cmd.set("#CategoryCards[0] #CatSelectButton.Text", "No challenge categories configured yet.");
        } else {
            for (int i = 0; i < categories.size(); i++) {
                ChallengeCategory cat = categories.get(i);
                cmd.append("#CategoryCards", "Pages/DogeQuests/QuestJournal_CatButton.ui");
                cmd.set("#CategoryCards[" + i + "] #CatSelectButton.Text", cat.getName());
                cmd.set("#CategoryCards[" + i + "] #CatIcon.ItemId", categoryIcon(cat.getId()));
                evt.addEventBinding(CustomUIEventBindingType.Activating,
                    "#CategoryCards[" + i + "] #CatSelectButton",
                    EventData.of("Action", "cat").append("CatId", cat.getId()), false);
            }
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabQuests",
            EventData.of("Action", "quests"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabLeaderboard",
            EventData.of("Action", "leaderboard"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabSuggestions",
            EventData.of("Action", "suggestions"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Action", "close"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.action == null) return;
        switch (data.action) {
            case "quests"      -> manager.openQuestList(playerRef, ref, store);
            case "leaderboard" -> manager.openLeaderboard(playerRef, ref, store);
            case "suggestions" -> { com.doge.quests.SuggestionsProvider sp = com.doge.quests.SuggestionsProvider.Registry.get(); if (sp != null) sp.openHome(playerRef, store, ref, () -> manager.openChallengesHome(playerRef, ref, store)); }
            case "cat"         -> { if (data.catId != null) manager.openCategory(playerRef, ref, store, data.catId); }
            case "close"       -> close();
        }
    }

    private static String categoryIcon(String id) {
        if (id == null) return "";
        return switch (id.toLowerCase()) {
            case "building"  -> "Rock_Stone";
            case "exploring" -> "Plant_Cactus_3";
            case "farming"   -> "Plant_Crop_Wheat_Item";
            case "hunting"   -> "Weapon_Longsword_Flame";
            case "logging"   -> "Tool_Hatchet_Adamantite";
            case "mining"    -> "Tool_Pickaxe_Iron";
            default          -> "";
        };
    }

    public static class Data {
        private String action;
        private String catId;

        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action)
            .addField(new KeyedCodec<>("CatId",  Codec.STRING), (d, v) -> d.catId  = v, d -> d.catId)
            .build();
    }
}
