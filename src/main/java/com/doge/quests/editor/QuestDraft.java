package com.doge.quests.editor;

import com.doge.quests.model.QuestType;

import java.util.ArrayList;
import java.util.List;

public class QuestDraft {

    public String    name             = "New Quest";
    public String    nameColor        = "#FFAA00";
    public String    description      = "";
    public QuestType type             = QuestType.INDIVIDUAL;
    public int       participationMin = 0;

    public List<ObjectiveDraft> objectives = new ArrayList<>();
    public List<RewardDraft>    rewards    = new ArrayList<>();

    public QuestDraft() {}
}
