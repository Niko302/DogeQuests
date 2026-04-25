package com.doge.quests.gui.native_;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;
import com.doge.quests.model.QuestType;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationManager;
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
import java.util.Set;
import java.util.UUID;

public class QuestMainPage extends InteractiveCustomUIPage<QuestMainPage.Data> {

    private final QuestNativeGuiManager manager;
    private final List<Quest> quests;
    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;
    private final QuestRotationManager rotationManager;
    private final int selectedIdx;

    public QuestMainPage(@Nonnull PlayerRef playerRef, QuestNativeGuiManager manager,
                         List<Quest> quests, ProgressTracker progressTracker,
                         QuestAcceptStore acceptStore, QuestRotationManager rotationManager) {
        this(playerRef, manager, quests, progressTracker, acceptStore, rotationManager, 0);
    }

    public QuestMainPage(@Nonnull PlayerRef playerRef, QuestNativeGuiManager manager,
                         List<Quest> quests, ProgressTracker progressTracker,
                         QuestAcceptStore acceptStore, QuestRotationManager rotationManager,
                         int selectedIdx) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.quests = quests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.rotationManager = rotationManager;
        this.selectedIdx = selectedIdx;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestJournal_Main.ui");

        UUID uuid = playerRef.getUuid();
        Set<String> accepted = acceptStore.getAcceptedQuestIds(uuid);

        List<Quest> activeQuests = quests.stream()
            .filter(q -> accepted.contains(q.getId()))
            .filter(q -> !progressTracker.hasClaimedReward(q.getId(), uuid))
            .toList();

        int sel = activeQuests.isEmpty() ? -1 : Math.max(0, Math.min(selectedIdx, activeQuests.size() - 1));

        // ── Sidebar ───────────────────────────────────────────────────────────
        for (int i = 0; i < activeQuests.size(); i++) {
            Quest q = activeQuests.get(i);
            String tmpl = (i == sel)
                ? "Pages/DogeQuests/QuestJournal_SidebarItemOrange.ui"
                : "Pages/DogeQuests/QuestJournal_SidebarItem.ui";
            cmd.append("#SidebarItems", tmpl);
            cmd.set("#SidebarItems[" + i + "] #SidebarButton.Text", q.getDisplayName());
            cmd.set("#SidebarItems[" + i + "] #SidebarIcon.ItemId", firstObjIcon(q));
            evt.addEventBinding(CustomUIEventBindingType.Activating,
                "#SidebarItems[" + i + "] #SidebarButton",
                EventData.of("Select", String.valueOf(i)), false);
        }

        // ── Detail panel ──────────────────────────────────────────────────────
        if (sel < 0) {
            long claimed = quests.stream().filter(q -> progressTracker.hasClaimedReward(q.getId(), uuid)).count();
            cmd.append("#DetailContent", "Pages/DogeQuests/QuestJournal_QuestBlock.ui");
            cmd.set("#DetailContent[0] #RewardsLabel.Text", "");
            cmd.set("#DetailContent[0] #QuestName.Text", "No active quests");
            StringBuilder sb = new StringBuilder();
            sb.append("Completed: ").append(claimed).append(" / ").append(quests.size()).append(" quests");
            if (rotationManager != null) {
                String daily = rotationManager.getNextDailyResetText();
                String weekly = rotationManager.getNextWeeklyResetText();
                if (daily != null) sb.append("\nDaily quests reset in ").append(daily);
                if (weekly != null) sb.append("\nWeekly quests reset in ").append(weekly);
            }
            if (claimed == 0 && sb.toString().startsWith("Completed: 0")) {
                sb.append("\nFind a quest NPC to get started!");
            }
            cmd.set("#DetailContent[0] #QuestDesc.Text", sb.toString());
        } else {
            Quest quest = activeQuests.get(sel);
            boolean complete = progressTracker.isQuestComplete(quest, uuid);
            cmd.append("#DetailContent", "Pages/DogeQuests/QuestJournal_QuestBlock.ui");
            String p = "#DetailContent[0] ";
            cmd.set(p + "#QuestName.Text", quest.getDisplayName());
            if (quest.getNameColor() != null && !quest.getNameColor().isBlank()) {
                cmd.set(p + "#QuestName.Style.TextColor", quest.getNameColor());
            }
            if (!quest.getDescription().isEmpty()) {
                cmd.set(p + "#QuestDesc.Text", quest.getDescription());
            }

            if (complete) {
                cmd.append(p + "#ObjRows", "Pages/DogeQuests/QuestJournal_ObjRow.ui");
                cmd.set(p + "#ObjRows[0] #ObjLabel.Text", "Return to " + quest.getNpcName() + " to claim your reward!");
                cmd.set(p + "#ObjRows[0] #ObjLabel.Style.TextColor", "#55ff55");
            } else {
                List<QuestObjective> objectives = quest.getObjectives();
                for (int j = 0; j < objectives.size(); j++) {
                    QuestObjective obj = objectives.get(j);
                    int current = quest.getType() == QuestType.GLOBAL
                        ? progressTracker.getGlobalProgress(quest.getId(), obj.getId())
                        : progressTracker.getIndividualProgress(uuid, quest.getId(), obj.getId());
                    boolean done = current >= obj.getAmount();
                    cmd.append(p + "#ObjRows", "Pages/DogeQuests/QuestJournal_ObjRow.ui");
                    cmd.set(p + "#ObjRows[" + j + "] #ObjLabel.Text",
                        obj.getDescription() + ":  " + current + " / " + obj.getAmount());
                    cmd.set(p + "#ObjRows[" + j + "] #ObjLabel.Style.TextColor", done ? "#55ff55" : "#ffffff");
                    cmd.set(p + "#ObjRows[" + j + "] #ObjIcon.ItemId", toItemIdWithFallback(obj, quest.getId()));
                }
                if (quest.getType() == QuestType.GLOBAL) {
                    int contrib = progressTracker.getParticipation(quest.getId(), uuid);
                    boolean contribDone = contrib >= quest.getParticipationMin();
                    int j = objectives.size();
                    cmd.append(p + "#ObjRows", "Pages/DogeQuests/QuestJournal_ObjRow.ui");
                    cmd.set(p + "#ObjRows[" + j + "] #ObjLabel.Text",
                        "Your contribution:  " + contrib + " / " + quest.getParticipationMin());
                    cmd.set(p + "#ObjRows[" + j + "] #ObjLabel.Style.TextColor", contribDone ? "#55ff55" : "#aaaaaa");
                }
            }

            List<QuestReward> rewards = quest.getRewards();
            if (rewards.isEmpty()) cmd.set(p + "#RewardsLabel.Text", "");
            for (int j = 0; j < rewards.size(); j++) {
                cmd.append(p + "#RewardRows", "Pages/DogeQuests/QuestJournal_RewardRow.ui");
                cmd.set(p + "#RewardRows[" + j + "] #RewardLabel.Text", "+  " + rewards.get(j).getDisplay());
            }

            String timeLeft = rotationManager != null ? rotationManager.getTimeRemainingText(quest.getId()) : null;
            if (timeLeft != null) {
                cmd.set(p + "#ResetTime.Text", "Resets in " + timeLeft);
            }
        }

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabLeaderboard",
            EventData.of("Tab", "leaderboard"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabChallenges",
            EventData.of("Tab", "challenges"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabSuggestions",
            EventData.of("Tab", "suggestions"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Action", "close"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if (data.select != null) {
            try {
                int idx = Integer.parseInt(data.select);
                manager.openPage(ref, store, new QuestMainPage(playerRef, manager, quests,
                    progressTracker, acceptStore, rotationManager, idx));
            } catch (NumberFormatException ignored) {}
        } else if ("leaderboard".equals(data.tab)) {
            manager.openLeaderboard(playerRef, ref, store);
        } else if ("challenges".equals(data.tab)) {
            manager.openChallengesHome(playerRef, ref, store);
        } else if ("suggestions".equals(data.tab)) {
            com.doge.quests.SuggestionsProvider sp = com.doge.quests.SuggestionsProvider.Registry.get();
            if (sp != null) sp.openHome(playerRef, store, ref, () -> manager.openQuestList(playerRef, ref, store));
        } else if ("close".equals(data.action)) {
            close();
        }
    }

    private static String firstObjIcon(Quest q) {
        List<QuestObjective> objs = q.getObjectives();
        if (objs.isEmpty()) return questFileIcon(q.getId());
        String icon = toItemId(objs.get(0));
        return icon.isBlank() ? questFileIcon(q.getId()) : icon;
    }

    private static String toItemIdWithFallback(QuestObjective obj, String questId) {
        String icon = toItemId(obj);
        return icon.isBlank() ? questFileIcon(questId) : icon;
    }

    private static String questFileIcon(String questId) {
        if (questId == null) return "";
        return switch (questId.toLowerCase()) {
            case "hunter", "ranger"         -> "Weapon_Longsword_Flame";
            case "farmer"                   -> "Plant_Crop_Wheat_Item";
            case "builder", "architect"     -> "Rock_Stone";
            case "logger", "woodcutter"     -> "Tool_Hatchet_Adamantite";
            case "miner"                    -> "Tool_Pickaxe_Iron";
            case "explorer", "shared_cause" -> "Plant_Cactus_3";
            default                         -> "";
        };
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
        private String tab;
        private String action;
        private String select;

        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Tab",    Codec.STRING), (d, v) -> d.tab    = v, d -> d.tab)
            .addField(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action)
            .addField(new KeyedCodec<>("Select", Codec.STRING), (d, v) -> d.select = v, d -> d.select)
            .build();
    }
}
