package com.doge.quests.model;

public class QuestObjective {

    private final String id;
    private final QuestAction action;
    private final String target;
    private final int amount;

    public QuestObjective(String id, QuestAction action, String target, int amount) {
        this.id = id;
        this.action = action;
        this.target = target;
        this.amount = amount;
    }

    public String getId() {
        return id;
    }

    public QuestAction getAction() {
        return action;
    }

    public String getTarget() {
        return target;
    }

    public int getAmount() {
        return amount;
    }

    public String getDescription() {
        String verb = switch (action) {
            case BREAK -> "Break";
            case PLACE -> "Place";
            case FISH  -> "Catch";
            case KILL  -> "Kill";
            case CRAFT -> "Craft";
        };
        return verb + " " + target.replace("_", " ").toLowerCase();
    }
}
