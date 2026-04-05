package com.doge.quests.model;

public class QuestReward {

    private final String command;
    private final String display;

    public QuestReward(String command, String display) {
        this.command = command;
        this.display = (display != null && !display.isBlank()) ? display : command;
    }

    public String getCommand() {
        return command;
    }

    /** Human-readable reward text shown in the GUI. */
    public String getDisplay() {
        return display;
    }
}
