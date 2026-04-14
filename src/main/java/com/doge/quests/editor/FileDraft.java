package com.doge.quests.editor;

import java.util.ArrayList;
import java.util.List;

public class FileDraft {

    public String  baseId;
    public String  npcName;
    public boolean weekly;
    public int     activeQuestIdx = 0; // which variant is currently active in the rotation

    public List<QuestDraft> quests = new ArrayList<>();

    public FileDraft(String baseId, String npcName, boolean weekly) {
        this.baseId  = baseId;
        this.npcName = npcName;
        this.weekly  = weekly;
    }
}
