package com.doge.quests.model;

public class QuestObjective {

    private final String id;
    private final QuestAction action;
    private final String target;
    private final int amount;

    /** Whether this BREAK objective rejects player-placed blocks. */
    private final boolean naturalBlocksCheck;
    /**
     * How long (seconds) a placed block stays "protected".
     * {@code 0} = never expires (permanently blocked).
     */
    private final int naturalBlocksAge;

    public QuestObjective(String id, QuestAction action, String target, int amount) {
        this(id, action, target, amount, false, 0);
    }

    public QuestObjective(String id, QuestAction action, String target, int amount,
                          boolean naturalBlocksCheck, int naturalBlocksAge) {
        this.id = id;
        this.action = action;
        this.target = target;
        this.amount = amount;
        this.naturalBlocksCheck = naturalBlocksCheck;
        this.naturalBlocksAge = naturalBlocksAge;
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

    public boolean hasNaturalBlocksCheck() {
        return naturalBlocksCheck;
    }

    public int getNaturalBlocksAge() {
        return naturalBlocksAge;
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
