package com.doge.quests.editor;

import com.doge.quests.model.QuestType;

import java.util.ArrayList;
import java.util.List;

public class QuestDraft {

    public String    name             = "New Quest";
    public String    nameColor        = "#FFAA00";
    public String    description      = "";
    public String    displayIcon      = "";
    public QuestType type             = QuestType.INDIVIDUAL;
    public int       participationMin = 0;

    public List<ObjectiveDraft> objectives = new ArrayList<>();
    public List<RewardDraft>    rewards    = new ArrayList<>();

    public QuestDraft() {}

    public QuestDraft copy() {
        QuestDraft c = new QuestDraft();
        c.name             = name + " (Copy)";
        c.nameColor        = nameColor;
        c.description      = description;
        c.displayIcon      = displayIcon;
        c.type             = type;
        c.participationMin = participationMin;
        for (ObjectiveDraft o : objectives) c.objectives.add(o.copy());
        for (RewardDraft r    : rewards)    c.rewards.add(new RewardDraft(r.command, r.display));
        return c;
    }
}
