package com.doge.quests.model;

public enum QuestAction {
    BREAK,
    PLACE,
    FISH,
    KILL,
    CRAFT;

    public static QuestAction fromString(String s) {
        return valueOf(s.toUpperCase());
    }
}
