package com.doge.quests.editor;

import java.util.ArrayList;
import java.util.List;

public class ChallengeDraft {

    public String localId     = "new_challenge";
    public String name        = "New Challenge";
    public String nameColor   = "#FFAA00";
    public String description = "";
    public String displayIcon = "";

    public List<ObjectiveDraft> objectives = new ArrayList<>();
    public List<RewardDraft>    rewards    = new ArrayList<>();

    public ChallengeDraft() {}

    public ChallengeDraft copy() {
        ChallengeDraft c = new ChallengeDraft();
        c.localId     = incrementId(localId);
        c.name        = name + " (Copy)";
        c.nameColor   = nameColor;
        c.description = description;
        c.displayIcon = displayIcon;
        for (ObjectiveDraft o : objectives) c.objectives.add(o.copy());
        for (RewardDraft r : rewards)       c.rewards.add(new RewardDraft(r.command, r.display));
        return c;
    }

    private static String incrementId(String id) {
        int under = id.lastIndexOf('_');
        if (under >= 0) {
            String suffix = id.substring(under + 1);
            try {
                int n = Integer.parseInt(suffix);
                return id.substring(0, under + 1) + (n + 1);
            } catch (NumberFormatException ignored) {}
        }
        return id + "_2";
    }
}
