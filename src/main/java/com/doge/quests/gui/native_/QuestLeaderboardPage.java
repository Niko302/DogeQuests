package com.doge.quests.gui.native_;

import com.doge.quests.challenge.ChallengeProgressStore;
import com.doge.quests.model.QuestReward;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.ProgressTracker.LeaderboardEntry;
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
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

public class QuestLeaderboardPage extends InteractiveCustomUIPage<QuestLeaderboardPage.Data> {

    private final QuestNativeGuiManager manager;
    private final ProgressTracker progressTracker;
    private final List<QuestReward> monthlyTopRewards;
    private final ChallengeProgressStore challengeProgressStore;

    public QuestLeaderboardPage(@Nonnull PlayerRef playerRef, QuestNativeGuiManager manager,
                                ProgressTracker progressTracker, List<QuestReward> monthlyTopRewards,
                                ChallengeProgressStore challengeProgressStore) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.manager = manager;
        this.progressTracker = progressTracker;
        this.monthlyTopRewards = monthlyTopRewards;
        this.challengeProgressStore = challengeProgressStore;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
                      @Nonnull UIEventBuilder evt, @Nonnull Store<EntityStore> store) {
        cmd.append("Pages/DogeQuests/QuestJournal_Leaderboard.ui");

        UUID uuid = playerRef.getUuid();
        List<LeaderboardEntry> monthlyFull = progressTracker.getLeaderboardMonthly();
        List<LeaderboardEntry> allTimeFull = progressTracker.getLeaderboardAllTime();

        // Monthly reset countdown (shared)
        String resetText = "Resets in " + monthlyResetText();
        cmd.set("#MonthlyReset.Text", resetText);
        cmd.set("#ChalMonthlyReset.Text", resetText);

        // Prizes
        List<QuestReward> prizes = monthlyTopRewards.stream()
            .filter(r -> r.getDisplay() != null && !r.getDisplay().isBlank())
            .toList();
        if (prizes.isEmpty()) {
            cmd.append("#PrizeRows", "Pages/DogeQuests/QuestJournal_PrizeRow.ui");
            cmd.set("#PrizeRows[0] #PrizeLabel.Text", "No prizes configured.");
        } else {
            for (int i = 0; i < prizes.size(); i++) {
                cmd.append("#PrizeRows", "Pages/DogeQuests/QuestJournal_PrizeRow.ui");
                cmd.set("#PrizeRows[" + i + "] #PrizeLabel.Text", prizes.get(i).getDisplay());
            }
        }

        // Quest top 10
        buildEntries(cmd, "#MonthlyEntries", monthlyFull.stream().limit(10).toList(), "#ffaa00");
        buildEntries(cmd, "#AllTimeEntries", allTimeFull.stream().limit(10).toList(), "#ffaa00");

        // Challenge leaderboard
        List<ChallengeProgressStore.LeaderboardEntry> chalMonthlyFull = challengeProgressStore.getLeaderboardMonthly();
        List<ChallengeProgressStore.LeaderboardEntry> chalAllTimeFull = challengeProgressStore.getLeaderboardAllTime();
        buildChallengeEntries(cmd, "#ChalMonthlyEntries", chalMonthlyFull.stream().limit(10).toList());
        buildChallengeEntries(cmd, "#ChalAllTimeEntries", chalAllTimeFull.stream().limit(10).toList());

        // Quest rank footer
        int monthlyRank = findRank(monthlyFull, uuid);
        int allTimeRank = findRank(allTimeFull, uuid);

        cmd.set("#MonthlyRank.Text", monthlyRank > 0 ? "#" + monthlyRank : "—");
        cmd.set("#MonthlyRank.Style.TextColor", monthlyRank > 0 ? "#ffaa00" : "#aaaaaa");
        cmd.set("#MonthlyCount.Text", monthlyRank > 0
            ? "(" + monthlyFull.get(monthlyRank - 1).completedCount() + " quests)" : "");

        cmd.set("#AllTimeRank.Text", allTimeRank > 0 ? "#" + allTimeRank : "—");
        cmd.set("#AllTimeRank.Style.TextColor", allTimeRank > 0 ? "#ffaa00" : "#aaaaaa");
        cmd.set("#AllTimeCount.Text", allTimeRank > 0
            ? "(" + allTimeFull.get(allTimeRank - 1).completedCount() + " quests)" : "");

        // Challenge rank footer
        int chalMonthlyRank = findChallengeRank(chalMonthlyFull, uuid);
        int chalAllTimeRank = findChallengeRank(chalAllTimeFull, uuid);

        cmd.set("#ChalMonthlyRank.Text", chalMonthlyRank > 0 ? "#" + chalMonthlyRank : "—");
        cmd.set("#ChalMonthlyRank.Style.TextColor", chalMonthlyRank > 0 ? "#55ffff" : "#aaaaaa");
        cmd.set("#ChalMonthlyCount.Text", chalMonthlyRank > 0
            ? "(" + chalMonthlyFull.get(chalMonthlyRank - 1).completedCount() + " chal.)" : "");

        cmd.set("#ChalAllTimeRank.Text", chalAllTimeRank > 0 ? "#" + chalAllTimeRank : "—");
        cmd.set("#ChalAllTimeRank.Style.TextColor", chalAllTimeRank > 0 ? "#55ffff" : "#aaaaaa");
        cmd.set("#ChalAllTimeCount.Text", chalAllTimeRank > 0
            ? "(" + chalAllTimeFull.get(chalAllTimeRank - 1).completedCount() + " chal.)" : "");

        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabQuests",
            EventData.of("Tab", "quests"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabChallenges",
            EventData.of("Tab", "challenges"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#TabSuggestions",
            EventData.of("Tab", "suggestions"), false);
        evt.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton",
            EventData.of("Action", "close"), false);
    }

    private void buildEntries(UICommandBuilder cmd, String group, List<LeaderboardEntry> entries, String topColor) {
        if (entries.isEmpty()) {
            cmd.append(group, "Pages/DogeQuests/QuestJournal_LeaderEntry.ui");
            cmd.set(group + "[0] #Rank.Text", "—");
            cmd.set(group + "[0] #PlayerName.Text", "No quests completed yet.");
            cmd.set(group + "[0] #QuestCount.Text", "");
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            LeaderboardEntry e = entries.get(i);
            int rank = i + 1;
            cmd.append(group, "Pages/DogeQuests/QuestJournal_LeaderEntry.ui");
            cmd.set(group + "[" + i + "] #Rank.Text", "#" + rank);
            cmd.set(group + "[" + i + "] #Rank.Style.TextColor", switch (rank) {
                case 1  -> topColor;
                case 2  -> "#cccccc";
                case 3  -> "#cc7744";
                default -> "#ffffff";
            });
            cmd.set(group + "[" + i + "] #PlayerName.Text", e.name());
            cmd.set(group + "[" + i + "] #QuestCount.Text",
                e.completedCount() + (e.completedCount() == 1 ? " quest" : " quests"));
        }
    }

    private void buildChallengeEntries(UICommandBuilder cmd, String group,
                                       List<ChallengeProgressStore.LeaderboardEntry> entries) {
        if (entries.isEmpty()) {
            cmd.append(group, "Pages/DogeQuests/QuestJournal_LeaderEntry.ui");
            cmd.set(group + "[0] #Rank.Text", "—");
            cmd.set(group + "[0] #PlayerName.Text", "No challenges completed yet.");
            cmd.set(group + "[0] #QuestCount.Text", "");
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            ChallengeProgressStore.LeaderboardEntry e = entries.get(i);
            int rank = i + 1;
            cmd.append(group, "Pages/DogeQuests/QuestJournal_LeaderEntry.ui");
            cmd.set(group + "[" + i + "] #Rank.Text", "#" + rank);
            cmd.set(group + "[" + i + "] #Rank.Style.TextColor", switch (rank) {
                case 1  -> "#55ffff";
                case 2  -> "#cccccc";
                case 3  -> "#cc7744";
                default -> "#ffffff";
            });
            cmd.set(group + "[" + i + "] #PlayerName.Text", e.name());
            cmd.set(group + "[" + i + "] #QuestCount.Text",
                e.completedCount() + (e.completedCount() == 1 ? " challenge" : " challenges"));
        }
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                @Nonnull Data data) {
        super.handleDataEvent(ref, store, data);
        if ("quests".equals(data.tab)) {
            manager.openQuestList(playerRef, ref, store);
        } else if ("challenges".equals(data.tab)) {
            manager.openChallengesHome(playerRef, ref, store);
        } else if ("suggestions".equals(data.tab)) {
            com.doge.quests.SuggestionsProvider sp = com.doge.quests.SuggestionsProvider.Registry.get();
            if (sp != null) sp.openHome(playerRef, store, ref);
        } else if ("close".equals(data.action)) {
            close();
        }
    }

    private static int findRank(List<LeaderboardEntry> entries, UUID uuid) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).uuid().equals(uuid)) return i + 1;
        }
        return -1;
    }

    private static int findChallengeRank(List<ChallengeProgressStore.LeaderboardEntry> entries, UUID uuid) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).uuid().equals(uuid)) return i + 1;
        }
        return -1;
    }

    private static String monthlyResetText() {
        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        ZonedDateTime next = now.plusMonths(1).withDayOfMonth(1)
            .withHour(0).withMinute(0).withSecond(0).withNano(0);
        long ms = next.toInstant().toEpochMilli() - System.currentTimeMillis();
        if (ms <= 0) return "soon";
        long days = ms / 86_400_000L, hours = (ms % 86_400_000L) / 3_600_000L,
            minutes = (ms % 3_600_000L) / 60_000L;
        if (days > 0) return days + "d " + hours + "h " + minutes + "m";
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m";
    }

    public static class Data {
        private String tab;
        private String action;

        public static final BuilderCodec<Data> CODEC = BuilderCodec
            .<Data>builder(Data.class, Data::new)
            .addField(new KeyedCodec<>("Tab", Codec.STRING), (d, v) -> d.tab = v, d -> d.tab)
            .addField(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action)
            .build();
    }
}
