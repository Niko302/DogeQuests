package com.doge.quests.editor;

import com.doge.quests.model.QuestAction;

public class ObjectiveDraft {

    public QuestAction action  = QuestAction.BREAK;
    public String      target  = "";
    public int         amount  = 1;
    public boolean     antiAbuse    = false;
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
        return new ObjectiveDraft(action, target, amount, antiAbuse, antiAbuseAge);
    }

    public String describe() {
        String base = action.name().charAt(0) + action.name().substring(1).toLowerCase()
            + "  " + target + "  ×" + amount;
        return antiAbuse ? base + "  [anti-abuse]" : base;
    }
}
