package com.doge.quests.model;

import java.util.List;

public class Quest {

    private final String id;
    private final QuestType type;
    private final String npcId;
    private final List<QuestObjective> objectives;
    private final int participationMin;
    private final List<String> rewardCommands;

    public Quest(String id, QuestType type, String npcId,
                 List<QuestObjective> objectives, int participationMin,
                 List<String> rewardCommands) {
        this.id = id;
        this.type = type;
        this.npcId = npcId;
        this.objectives = objectives;
        this.participationMin = participationMin;
        this.rewardCommands = rewardCommands;
    }

    public String getId() {
        return id;
    }

    public QuestType getType() {
        return type;
    }

    public String getNpcId() {
        return npcId;
    }

    public List<QuestObjective> getObjectives() {
        return objectives;
    }

    public int getParticipationMin() {
        return participationMin;
    }

    public List<String> getRewardCommands() {
        return rewardCommands;
    }
}
