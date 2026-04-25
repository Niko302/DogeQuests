package com.doge.quests.editor;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Serialises a {@link CategoryDraft} to a challenge YAML file in {@code challenges/}.
 */
public class ChallengeWriter {

    private final Path challengesDir;

    public ChallengeWriter(Path dataDirectory) {
        this.challengesDir = dataDirectory.resolve("challenges");
    }

    public void write(CategoryDraft draft) throws IOException {
        Files.createDirectories(challengesDir);

        Map<String, Object> root = new LinkedHashMap<>();

        Map<String, Object> category = new LinkedHashMap<>();
        category.put("id",   draft.categoryId);
        category.put("name", draft.categoryName);
        if (draft.icon != null && !draft.icon.isBlank()) category.put("icon", draft.icon);
        root.put("category", category);

        List<Map<String, Object>> challengesList = new ArrayList<>();
        for (ChallengeDraft ch : draft.challenges) {
            challengesList.add(serialiseChallenge(ch));
        }
        root.put("challenges", challengesList);

        DumperOptions opts = new DumperOptions();
        opts.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        opts.setIndent(2);
        opts.setPrettyFlow(true);

        Path out = challengesDir.resolve(draft.categoryId + ".yml");
        try (Writer w = Files.newBufferedWriter(out)) {
            new Yaml(opts).dump(root, w);
        }
    }

    private Map<String, Object> serialiseChallenge(ChallengeDraft ch) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id",          ch.localId);
        m.put("name",        ch.name);
        m.put("name-color",  ch.nameColor);
        m.put("description", ch.description);
        if (ch.displayIcon != null && !ch.displayIcon.isBlank()) m.put("display-icon", ch.displayIcon);

        List<Map<String, Object>> objs = new ArrayList<>();
        for (ObjectiveDraft obj : ch.objectives) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("action", obj.action.name().toLowerCase());
            o.put("target", obj.target.replace("*", ""));
            o.put("amount", obj.amount);
            if (obj.icon != null && !obj.icon.isBlank()) o.put("icon", obj.icon);
            if (obj.antiAbuse) {
                if (obj.antiAbuseAge > 0) {
                    Map<String, Object> aa = new LinkedHashMap<>();
                    aa.put("natural-blocks", true);
                    aa.put("age", obj.antiAbuseAge);
                    o.put("anti-abuse", aa);
                } else {
                    o.put("anti-abuse", true);
                }
            }
            objs.add(o);
        }
        m.put("objectives", objs);

        List<Map<String, Object>> rewards = new ArrayList<>();
        for (RewardDraft r : ch.rewards) {
            Map<String, Object> rMap = new LinkedHashMap<>();
            rMap.put("command", r.command);
            if (!r.display.isBlank() && !r.display.equals(r.command)) {
                rMap.put("display", r.display);
            }
            rewards.add(rMap);
        }
        m.put("rewards", rewards);

        return m;
    }
}
