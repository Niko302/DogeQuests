package com.doge.quests.model;

public enum QuestAction {
    BREAK,
    PLACE,
    KILL,
    HARVEST,
    EXPLORE,
    WALK,
    SWIM;

    public static QuestAction fromString(String s) {
        return valueOf(s.toUpperCase());
    }
}
