package com.doge.quests.editor;

import com.doge.quests.model.QuestAction;
import com.doge.quests.model.QuestObjective;

public class ObjectiveDraft {

    public QuestAction action  = QuestAction.BREAK;
    public String      target  = "";
    public int         amount  = 1;
    public String      icon    = "";
    public boolean     antiAbuse    = true;
    public int         antiAbuseAge = 0;

    public ObjectiveDraft() {}

    public ObjectiveDraft(QuestAction action, String target, int amount,
                          boolean antiAbuse, int antiAbuseAge) {
        this.action       = action;
        this.target       = target;
        this.amount       = amount;
        this.antiAbuse    = antiAbuse;
        this.antiAbuseAge = antiAbuseAge;
    }

    public ObjectiveDraft copy() {
        ObjectiveDraft d = new ObjectiveDraft(action, target, amount, antiAbuse, antiAbuseAge);
        d.icon = this.icon;
        return d;
    }

    public String describe() {
        if (action == QuestAction.WALK) return "Walk  " + amount + " blocks";
        if (action == QuestAction.SWIM) return "Swim  " + amount + " blocks";
        if (action == QuestAction.EXPLORE && target != null && !target.isBlank()) {
            String zoneName = HytaleTypes.ZONE_LIST.stream()
                .filter(z -> z.id().equals(target.split("\\|")[0].trim()))
                .findFirst()
                .map(z -> {
                    String d = z.display();
                    if (d.matches("Zone \\d+ - .+")) {
                        String[] p = d.split(" - ", 2);
                        return p[1] + " (" + p[0] + ")";
                    }
                    return d;
                })
                .orElseGet(() -> target.split("\\|")[0].trim().replace("_", " "));
            return "Explore  " + zoneName + "  ×" + amount;
        }
        String[] parts = target == null || target.isBlank() ? new String[]{""} : target.split("\\|");
        String displayTarget = parts.length > 1
            ? QuestObjective.commonDisplayName(parts, action == QuestAction.HARVEST)
                + " (" + parts.length + " types)"
            : parts[0].trim().replace("_", " ");
        return action.name().charAt(0) + action.name().substring(1).toLowerCase()
            + "  " + displayTarget + "  ×" + amount;
    }
}
