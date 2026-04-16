package com.doge.quests.challenge;

import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestReward;

import java.util.List;

public class Challenge {

    private final String id;
    private final String name;
    private final String nameColor;
    private final String description;
    private final List<QuestObjective> objectives;
    private final List<QuestReward> rewards;

    public Challenge(String id, String name, String nameColor, String description,
                     List<QuestObjective> objectives, List<QuestReward> rewards) {
        this.id = id;
        this.name = name;
        this.nameColor = nameColor;
        this.description = description;
        this.objectives = objectives;
        this.rewards = rewards;
    }

    public String getId()                    { return id; }
    public String getName()                  { return name; }
    public String getNameColor()             { return nameColor; }
    public String getDescription()           { return description; }
    public List<QuestObjective> getObjectives() { return objectives; }
    public List<QuestReward> getRewards()    { return rewards; }
}
