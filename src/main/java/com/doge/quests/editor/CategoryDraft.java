package com.doge.quests.editor;

import java.util.ArrayList;
import java.util.List;

public class CategoryDraft {

    public String categoryId;
    public String categoryName;

    public List<ChallengeDraft> challenges = new ArrayList<>();

    public CategoryDraft(String categoryId, String categoryName) {
        this.categoryId   = categoryId;
        this.categoryName = categoryName;
    }
}
