package com.doge.quests.hud;

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

public class QuestProgressHud extends CustomUIHud {

    static final int MAX_QUESTS = 7;
    static final int MAX_OBJS = 4;

    record QuestEntry(String name, String nameColor, List<String> objectives) {}

    private List<QuestEntry> entries = new ArrayList<>();

    public QuestProgressHud(@Nonnull PlayerRef playerRef) {
        super(playerRef, QuestProgressHudManager.HUD_ID);
    }

    public void setEntries(List<QuestEntry> newEntries) {
        entries = new ArrayList<>(newEntries.subList(0, Math.min(newEntries.size(), MAX_QUESTS)));
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    @Override
    protected void build(@Nonnull UICommandBuilder builder) {
        builder.append("Pages/DogeQuests/QuestProgressHud.ui");
        for (int i = 0; i < MAX_QUESTS; i++) {
            if (i < entries.size()) {
                QuestEntry entry = entries.get(i);
                builder.set("#QuestHudEntry" + i + ".Visible", true);
                builder.set("#QuestHudName" + i + ".Text", entry.name());
                builder.set("#QuestHudName" + i + ".Style.TextColor", entry.nameColor());
                List<String> objs = entry.objectives();
                for (int j = 0; j < MAX_OBJS; j++) {
                    if (j < objs.size()) {
                        builder.set("#QuestHudObj" + i + j + ".Visible", true);
                        builder.set("#QuestHudObj" + i + j + ".Text", objs.get(j));
                    } else {
                        builder.set("#QuestHudObj" + i + j + ".Visible", false);
                    }
                }
            } else {
                builder.set("#QuestHudEntry" + i + ".Visible", false);
            }
        }
    }
}
