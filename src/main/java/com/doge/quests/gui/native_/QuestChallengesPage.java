package com.doge.quests.gui.native_;

import com.doge.quests.challenge.Challenge;
import com.doge.quests.challenge.ChallengeCategory;
import com.doge.quests.challenge.ChallengeProgressStore;
import com.doge.quests.challenge.ChallengeTokenStore;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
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
import java.util.UUID;

public class QuestChallengesPage extends InteractiveCustomUIPage<QuestChallengesPage.Data> {

    private final QuestNativeGuiManager manager;
    private final List<ChallengeCategory> categories;
    private final ChallengeProgressStore progressStore;
    private final ChallengeTokenStore tokenStore;
    private String selectedCategoryId;
    private String selectedChallengeId;

    public QuestChallengesPage(@Nonnull PlayerRef playerRef, QuestNativeGuiManager manager,
                               List<ChallengeCategory> categories,
                               ChallengeProgressStore progressStore,
                               ChallengeTokenStore tokenStore,
                               String selectedCategoryId) {
        this(playerRef, manager, categories, progressStore, tokenStore, selectedCategoryId, null);
    }

    public QuestChallengesPage(@Nonnull PlayerRef playerRef, QuestNativeGuiManager manager,
                               List<ChallengeCategory> categories,
                               ChallengeProgressStore progressStore,
                               ChallengeTokenStore tokenStore,
                               String selectedCategoryId,
                               String selectedChallengeId) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.categories = categories;
        this.progressStore = progressStore;
        this.tokenStore = tokenStore;
        this.selectedCategoryId = selectedCategoryId != null ? selectedCategoryId
            : (categories.isEmpty() ? null : categories.get(0).getId());
        this.selectedChallengeId = resolveChallengeSel(selectedChallengeId);
    }

    private String resolveChallengeSel(String requestedId) {
        ChallengeCategory cat = currentCat();
        if (cat == null || cat.getChallenges().isEmpty()) return null;
        if (requestedId != null && cat.getChallenges().stream().anyMatch(c -> c.getId().equals(requestedId)))
            return requestedId;
        return cat.getChallenges().get(0).getId();
    }

    private ChallengeCategory currentCat() {
        return categories.stream().filter(c -> c.getId().equals(selectedCategoryId)).findFirst().orElse(null);
    }

    // ── Initial build ─────────────────────────────────────────────────────────

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestJournal_Challenges.ui");

        UUID uuid = playerRef.getUuid();
        buildStats(cmd, uuid);
        buildCategorySidebar(cmd, evt);
        buildChallengeSidebar(cmd, evt, uuid);
        buildDetail(cmd, evt, uuid);

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabQuests",
            EventData.of("Action", "quests"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabLeaderboard",
            EventData.of("Action", "leaderboard"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabSuggestions",
            EventData.of("Action", "suggestions"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Action", "close"), false);
    }

    // ── Partial update helpers ────────────────────────────────────────────────

    private void buildStats(UICommandBuilder cmd, UUID uuid) {
        long tokens = tokenStore.get(uuid);
        long total  = categories.stream().mapToLong(c -> c.getChallenges().size()).sum();
        long done   = categories.stream().flatMap(c -> c.getChallenges().stream())
            .filter(ch -> progressStore.hasClaimed(ch.getId(), uuid)).count();
        cmd.set("#StatsTokens.Text",    "Tokens: " + tokens);
        cmd.set("#StatsCompleted.Text", "Completed: " + done + " / " + total);
    }

    private void buildCategorySidebar(UICommandBuilder cmd, UIEventBuilder evt) {
        for (int i = 0; i < categories.size(); i++) {
            ChallengeCategory cat = categories.get(i);
            boolean sel = cat.getId().equals(selectedCategoryId);
            String tmpl = sel
                ? "Pages/DogeQuests/QuestJournal_SidebarItemOrange.ui"
                : "Pages/DogeQuests/QuestJournal_SidebarItem.ui";
            cmd.append("#CategoryItems", tmpl);
            cmd.set("#CategoryItems[" + i + "] #SidebarButton.Text", cat.getName());
            cmd.set("#CategoryItems[" + i + "] #SidebarIcon.ItemId", categoryIcon(cat.getId()));
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#CategoryItems[" + i + "] #SidebarButton",
                EventData.of("Cat", cat.getId()), false);
        }
    }

    private void buildChallengeSidebar(UICommandBuilder cmd, UIEventBuilder evt, UUID uuid) {
        ChallengeCategory cat = currentCat();
        if (cat == null) return;

        // Sort: claimable first, then by completion % descending, then claimed last
        List<Challenge> challenges = cat.getChallenges().stream().sorted((a, b) -> {
            boolean claimedA   = progressStore.hasClaimed(a.getId(), uuid);
            boolean claimedB   = progressStore.hasClaimed(b.getId(), uuid);
            boolean claimableA = !claimedA && progressStore.isComplete(a, uuid);
            boolean claimableB = !claimedB && progressStore.isComplete(b, uuid);
            if (claimableA != claimableB) return claimableA ? -1 : 1;
            if (claimedA != claimedB) return claimedA ? 1 : -1;
            // Sort by completion percentage descending
            double pctA = completionPct(a, uuid);
            double pctB = completionPct(b, uuid);
            return Double.compare(pctB, pctA);
        }).toList();

        for (int i = 0; i < challenges.size(); i++) {
            Challenge ch = challenges.get(i);
            boolean sel       = ch.getId().equals(selectedChallengeId);
            boolean claimed   = progressStore.hasClaimed(ch.getId(), uuid);
            boolean claimable = !claimed && progressStore.isComplete(ch, uuid);
            String tmpl = claimed   ? "Pages/DogeQuests/QuestJournal_SidebarItemGreen.ui"
                : claimable         ? (sel ? "Pages/DogeQuests/QuestJournal_SidebarItemOrange.ui"
                                           : "Pages/DogeQuests/QuestJournal_SidebarItemYellow.ui")
                : sel               ? "Pages/DogeQuests/QuestJournal_SidebarItemOrange.ui"
                                    : "Pages/DogeQuests/QuestJournal_SidebarItem.ui";
            cmd.append("#ChallengeList", tmpl);
            cmd.set("#ChallengeList[" + i + "] #SidebarButton.Text", ch.getName());
            cmd.set("#ChallengeList[" + i + "] #SidebarIcon.ItemId", firstObjIcon(ch, selectedCategoryId));
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#ChallengeList[" + i + "] #SidebarButton",
                EventData.of("ChalSel", ch.getId()), false);
        }
    }

    private double completionPct(Challenge ch, UUID uuid) {
        List<QuestObjective> objs = ch.getObjectives();
        if (objs.isEmpty()) return 0;
        double total = 0, done = 0;
        for (QuestObjective obj : objs) {
            total += obj.getAmount();
            done  += Math.min(progressStore.get(uuid, ch.getId(), obj.getId()), obj.getAmount());
        }
        return total == 0 ? 0 : done / total;
    }

    private void buildDetail(UICommandBuilder cmd, UIEventBuilder evt, UUID uuid) {
        ChallengeCategory cat = currentCat();
        Challenge selectedCh = cat == null ? null : cat.getChallenges().stream()
            .filter(c -> c.getId().equals(selectedChallengeId)).findFirst().orElse(null);

        cmd.append("#ChallengeDetailContent", "Pages/DogeQuests/QuestJournal_ChallengeCard.ui");
        String p = "#ChallengeDetailContent[0] ";

        if (selectedCh == null) {
            cmd.set(p + "#ChallengeName.Text",
                cat == null ? "No categories configured." : "No challenges in this category.");
            cmd.set(p + "#RewardsLabel.Text", "");
            return;
        }

        boolean claimed  = progressStore.hasClaimed(selectedCh.getId(), uuid);
        boolean complete = !claimed && progressStore.isComplete(selectedCh, uuid);

        cmd.set(p + "#ChallengeName.Text", selectedCh.getName());
        if (claimed) {
            cmd.set(p + "#ChallengeName.Style.TextColor", "#55ff55");
            cmd.set(p + "#ClaimedLabel.Text", "COMPLETED");
        } else if (selectedCh.getNameColor() != null && !selectedCh.getNameColor().isBlank()) {
            cmd.set(p + "#ChallengeName.Style.TextColor", selectedCh.getNameColor());
        }

        List<QuestObjective> objs = selectedCh.getObjectives();
        for (int j = 0; j < objs.size(); j++) {
            QuestObjective obj = objs.get(j);
            int current = Math.min(progressStore.get(uuid, selectedCh.getId(), obj.getId()), obj.getAmount());
            boolean done = current >= obj.getAmount();
            cmd.append(p + "#ChallengeObjRows", "Pages/DogeQuests/QuestJournal_ObjRow.ui");
            cmd.set(p + "#ChallengeObjRows[" + j + "] #ObjLabel.Text",
                obj.getDescription() + ":  " + current + " / " + obj.getAmount());
            cmd.set(p + "#ChallengeObjRows[" + j + "] #ObjLabel.Style.TextColor",
                done ? "#55ff55" : "#ffffff");
            cmd.set(p + "#ChallengeObjRows[" + j + "] #ObjIcon.ItemId", toItemIdWithFallback(obj, selectedCategoryId));
        }

        if (complete) {
            cmd.append(p + "#ChallengeObjRows", "Pages/DogeQuests/QuestJournal_ClaimButton.ui");
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                p + "#ChallengeObjRows[" + objs.size() + "] #ClaimButton",
                EventData.of("Action", "claim").append("ChalId", selectedCh.getId()), false);
        }

        List<QuestReward> rewards = selectedCh.getRewards();
        if (rewards.isEmpty()) cmd.set(p + "#RewardsLabel.Text", "");
        for (int j = 0; j < rewards.size(); j++) {
            cmd.append(p + "#RewardRows", "Pages/DogeQuests/QuestJournal_RewardRow.ui");
            cmd.set(p + "#RewardRows[" + j + "] #RewardLabel.Text",
                "+  " + rewards.get(j).getDisplay());
        }
    }

    // ── Events ────────────────────────────────────────────────────────────────

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        UUID uuid = playerRef.getUuid();

        if (data.chalSel != null) {
            selectedChallengeId = data.chalSel;
            UICommandBuilder upd = new UICommandBuilder();
            UIEventBuilder evtUpd = new UIEventBuilder();
            upd.clear("#ChallengeList");
            buildChallengeSidebar(upd, evtUpd, uuid);
            upd.clear("#ChallengeDetailContent");
            buildDetail(upd, evtUpd, uuid);
            sendUpdate(upd, evtUpd, false);
            return;
        }

        if (data.cat != null) {
            selectedCategoryId  = data.cat;
            selectedChallengeId = resolveChallengeSel(null);
            UICommandBuilder upd = new UICommandBuilder();
            UIEventBuilder evtUpd = new UIEventBuilder();
            upd.clear("#CategoryItems");
            buildCategorySidebar(upd, evtUpd);
            upd.clear("#ChallengeList");
            buildChallengeSidebar(upd, evtUpd, uuid);
            upd.clear("#ChallengeDetailContent");
            buildDetail(upd, evtUpd, uuid);
            sendUpdate(upd, evtUpd, false);
            return;
        }

        if (data.action == null) return;
        switch (data.action) {
            case "quests"      -> manager.openQuestList(playerRef, ref, store);
            case "leaderboard" -> manager.openLeaderboard(playerRef, ref, store);
            case "suggestions" -> { com.doge.quests.SuggestionsProvider sp = com.doge.quests.SuggestionsProvider.Registry.get(); if (sp != null) sp.openHome(playerRef, store, ref, () -> manager.openChallengesHome(playerRef, ref, store)); }
            case "close"       -> close();
            case "claim"       -> {
                if (data.chalId != null) claimAndUpdate(ref, store, data.chalId, uuid);
            }
        }
    }

    private void claimAndUpdate(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                String challengeId, UUID uuid) {
        ChallengeCategory cat = currentCat();
        if (cat == null) return;
        manager.claimChallengeInternal(playerRef, ref, store, challengeId, cat, challengeId);
        // claimChallengeInternal reopens the page with updated state (unavoidable for reward execution)
        // If we want scroll preservation here too, we'd need to inline the claim logic — skip for now
    }

    // ── Utilities ─────────────────────────────────────────────────────────────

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

    private static String firstObjIcon(Challenge ch, String catId) {
        List<QuestObjective> objs = ch.getObjectives();
        if (objs.isEmpty()) return categoryIcon(catId);
        String icon = toItemId(objs.get(0));
        return icon.isBlank() ? categoryIcon(catId) : icon;
    }

    private static String toItemIdWithFallback(QuestObjective obj, String catId) {
        String icon = toItemId(obj);
        return icon.isBlank() ? categoryIcon(catId) : icon;
    }

    private static String toItemId(QuestObjective obj) {
        if (obj.getIcon() != null && !obj.getIcon().isBlank()) return obj.getIcon();
        return switch (obj.getAction()) {
            case KILL    -> "Weapon_Longsword_Flame";
            case HARVEST -> harvestItemId(obj.getTarget());
            case EXPLORE -> "Plant_Cactus_3";
            case WALK    -> "Armor_Wool_Legs";
            case SWIM    -> "Fluid_Water";
            default -> {
                String target = obj.getTarget();
                if (target == null || target.isBlank()) yield "";
                String[] parts = target.split("_");
                StringBuilder sb = new StringBuilder();
                for (String part : parts) {
                    if (!part.isEmpty()) {
                        if (sb.length() > 0) sb.append('_');
                        sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
                    }
                }
                yield sb.toString();
            }
        };
    }

    private static String harvestItemId(String target) {
        if (target == null || target.isBlank()) return "Plant_Crop_Wheat_Item";
        String s = target.split("\\|")[0].trim();
        String crop = com.doge.quests.model.QuestObjective.toCropName(s);
        return crop.isEmpty() ? "Plant_Crop_Wheat_Item" : "Plant_Crop_" + crop + "_Item";
    }

    public static class Data {
        private String cat;
        private String action;
        private String chalId;
        private String chalSel;

        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Cat",     Codec.STRING), (d, v) -> d.cat     = v, d -> d.cat)
            .addField(new KeyedCodec<>("Action",  Codec.STRING), (d, v) -> d.action  = v, d -> d.action)
            .addField(new KeyedCodec<>("ChalId",  Codec.STRING), (d, v) -> d.chalId  = v, d -> d.chalId)
            .addField(new KeyedCodec<>("ChalSel", Codec.STRING), (d, v) -> d.chalSel = v, d -> d.chalSel)
            .build();
    }
}
