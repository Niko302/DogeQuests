package com.doge.quests.editor;

public class RewardDraft {

    public String command = "";
    public String display = "";

    public RewardDraft() {}

    public RewardDraft(String command, String display) {
        this.command = command;
        this.display = (display != null && !display.isBlank()) ? display : command;
    }

    public String describe() {
        return display.isBlank() ? command : display + "  (" + command + ")";
    }
}
