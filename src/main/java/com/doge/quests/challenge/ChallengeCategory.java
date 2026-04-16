package com.doge.quests.challenge;

import java.util.List;

public class ChallengeCategory {

    private final String id;
    private final String name;
    private final List<Challenge> challenges;

    public ChallengeCategory(String id, String name, List<Challenge> challenges) {
        this.id = id;
        this.name = name;
        this.challenges = challenges;
    }

    public String getId()                  { return id; }
    public String getName()                { return name; }
    public List<Challenge> getChallenges() { return challenges; }
}
