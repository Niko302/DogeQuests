package com.doge.quests.model;

public enum QuestAction {
    BREAK,
    PLACE,
    KILL,
    HARVEST,
    EXPLORE;

    public static QuestAction fromString(String s) {
        return valueOf(s.toUpperCase());
    }
}
