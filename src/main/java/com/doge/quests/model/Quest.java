package com.doge.quests.model;

import java.util.List;

public class Quest {

    private final String id;
    private final String displayName;
    private final String nameColor;
    private final QuestType type;
    private final String npcId;
    private final List<QuestObjective> objectives;
    private final int participationMin;
    private final List<QuestReward> rewards;

    public Quest(String id, String displayName, String nameColor, QuestType type, String npcId,
                 List<QuestObjective> objectives, int participationMin,
                 List<QuestReward> rewards) {
        this.id = id;
        this.displayName = (displayName != null && !displayName.isBlank()) ? displayName : id;
        this.nameColor = (nameColor != null && !nameColor.isBlank()) ? nameColor : "#FFAA00";
        this.type = type;
        this.npcId = npcId;
        this.objectives = objectives;
        this.participationMin = participationMin;
        this.rewards = rewards;
    }

    public String getId() {
        return id;
    }

    /** Display name shown in GUIs and chat. Defaults to the quest ID if not configured. */
    public String getDisplayName() {
        return displayName;
    }

    /** Hex color string (e.g. "#FFAA00") for the quest name in GUIs. */
    public String getNameColor() {
        return nameColor;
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

    public List<QuestReward> getRewards() {
        return rewards;
    }
}
