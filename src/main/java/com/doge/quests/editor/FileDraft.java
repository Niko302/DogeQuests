package com.doge.quests.editor;

import java.util.ArrayList;
import java.util.List;

public class FileDraft {

    public String  baseId;
    public String  npcName;
    public boolean weekly;

    public List<QuestDraft> quests = new ArrayList<>();

    public FileDraft(String baseId, String npcName, boolean weekly) {
        this.baseId  = baseId;
        this.npcName = npcName;
        this.weekly  = weekly;
    }
}
