package com.doge.quests.editor;

import java.util.ArrayList;
import java.util.List;

public class ChallengeDraft {

    public String localId     = "new_challenge";
    public String name        = "New Challenge";
    public String nameColor   = "#FFAA00";
    public String description = "";

    public List<ObjectiveDraft> objectives = new ArrayList<>();
    public List<RewardDraft>    rewards    = new ArrayList<>();

    public ChallengeDraft() {}
}
