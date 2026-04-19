package com.doge.quests.model;

public enum QuestAction {
    BREAK,
    PLACE,
    KILL,
    HARVEST;

    public static QuestAction fromString(String s) {
        return valueOf(s.toUpperCase());
    }
}
