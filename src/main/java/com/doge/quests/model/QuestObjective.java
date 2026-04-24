package com.doge.quests.model;

public class QuestObjective {

    private final String id;
    private final QuestAction action;
    private final String target;
    private final int amount;

    /** Explicit icon item/block ID; empty = auto-derive from target. */
    private final String icon;
    /** Whether this BREAK objective rejects player-placed blocks. */
    private final boolean naturalBlocksCheck;
    /**
     * How long (seconds) a placed block stays "protected".
     * {@code 0} = never expires (permanently blocked).
     */
    private final int naturalBlocksAge;

    public QuestObjective(String id, QuestAction action, String target, int amount) {
        this(id, action, target, amount, "", false, 0);
    }

    public QuestObjective(String id, QuestAction action, String target, int amount,
                          boolean naturalBlocksCheck, int naturalBlocksAge) {
        this(id, action, target, amount, "", naturalBlocksCheck, naturalBlocksAge);
    }

    public QuestObjective(String id, QuestAction action, String target, int amount,
                          String icon, boolean naturalBlocksCheck, int naturalBlocksAge) {
        this.id = id;
        this.action = action;
        this.target = target;
        this.amount = amount;
        this.icon = icon != null ? icon : "";
        this.naturalBlocksCheck = naturalBlocksCheck;
        this.naturalBlocksAge = naturalBlocksAge;
    }

    public String getId() {
        return id;
    }

    public String getIcon() {
        return icon;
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
            String name = parts.length > 1 ? commonDisplayName(parts, true) : toCropName(parts[0].trim());
            return "Harvest " + name;
        }
        if (action == QuestAction.EXPLORE) {
            String zoneName = zoneDisplayName(parts[0].trim());
            return "Explore " + zoneName;
        }
        if (action == QuestAction.WALK) return "Walk " + amount + " blocks";
        if (action == QuestAction.SWIM) return "Swim " + amount + " blocks";
        String verb = switch (action) {
            case BREAK -> "Break";
            case PLACE -> "Place";
            case KILL  -> "Kill";
            default    -> action.name();
        };
        String name = parts.length > 1 ? commonDisplayName(parts, false) : parts[0].trim().replace("_", " ");
        return verb + " " + name;
    }

    private static String zoneDisplayName(String zoneId) {
        return switch (zoneId) {
            case "Emerald_Wilds"          -> "Emerald Wilds (Zone 1)";
            case "Howling_Sands"          -> "Howling Sands (Zone 2)";
            case "Whisperfrost_Frontiers" -> "Whisperfrost Frontiers (Zone 3)";
            case "Devastated_Lands"       -> "Devastated Lands (Zone 4)";
            case "Oceans"                 -> "Oceans";
            default -> zoneId.replace("_", " ");
        };
    }

    /** Returns the longest common word-prefix shared by all targets, formatted as a display name. */
    public static String commonDisplayName(String[] parts, boolean isCrop) {
        String[][] words = new String[parts.length][];
        for (int i = 0; i < parts.length; i++) {
            String t = parts[i].trim();
            if (isCrop) t = toCropName(t);
            else {
                int bi = t.toLowerCase().indexOf("_block_");
                if (bi > 0) t = t.substring(0, bi);
            }
            words[i] = t.split("[_\\s]+");
        }
        int minLen = Integer.MAX_VALUE;
        for (String[] w : words) minLen = Math.min(minLen, w.length);
        java.util.List<String> common = new java.util.ArrayList<>();
        for (int i = 0; i < minLen; i++) {
            String w = words[0][i];
            boolean allMatch = true;
            for (String[] ws : words) {
                if (!ws[i].equalsIgnoreCase(w)) { allMatch = false; break; }
            }
            if (allMatch) common.add(w);
            else break;
        }
        if (common.isEmpty()) return parts[0].trim().replace("_", " ");
        return common.stream()
            .map(w -> w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1).toLowerCase())
            .collect(java.util.stream.Collectors.joining(" "));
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
