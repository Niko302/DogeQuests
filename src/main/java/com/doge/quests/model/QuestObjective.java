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

    /** Returns all pipe-separated targets as individual strings. */
    public String[] getTargets() {
        return target.split("\\|");
    }

    /** Returns true if any pipe-separated target matches the given id (case-insensitive). */
    public boolean matchesTarget(String id) {
        for (String t : getTargets()) {
            if (t.trim().equalsIgnoreCase(id)) return true;
        }
        return false;
    }

    public String getDescription() {
        String[] parts = target.split("\\|");
        if (action == QuestAction.HARVEST) {
            String cropName = toCropName(parts[0].trim());
            return parts.length > 1
                ? "Harvest " + cropName + " (or " + (parts.length - 1) + " more)"
                : "Harvest " + cropName;
        }
        String verb = switch (action) {
            case BREAK -> "Break";
            case PLACE -> "Place";
            case KILL  -> "Kill";
            default    -> action.name();
        };
        String first = parts[0].trim().replace("_", " ").toLowerCase();
        return parts.length > 1
            ? verb + " " + first + " (or " + (parts.length - 1) + " more)"
            : verb + " " + first;
    }

    public static String toCropName(String raw) {
        String s = raw;
        int bi = s.toLowerCase().indexOf("_block_");
        if (bi > 0) s = s.substring(0, bi);
        s = s.replaceAll("(?i)_?StageFinal.*$", "");
        s = s.replaceAll("(?i)^(Plant_Crop_|plant_seeds_)", "");
        s = s.replace("_", " ").trim();
        return s.isEmpty() ? raw : Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase();
    }
}
