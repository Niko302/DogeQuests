package com.doge.quests.editor;

import com.doge.quests.model.QuestType;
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
 * Serialises a {@link FileDraft} back to a rotation-format YAML file.
 */
public class QuestWriter {

    private final Path questsDir;

    public QuestWriter(Path dataDirectory) {
        this.questsDir = dataDirectory.resolve("quests");
    }

    /**
     * Writes {@code draft} to {@code <questsDir>/<baseId>.yml}.
     * Overwrites an existing file if present.
     */
    public void write(FileDraft draft) throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();

        // rotation header
        Map<String, Object> rotation = new LinkedHashMap<>();
        rotation.put("base-id",  draft.baseId);
        rotation.put("npc-name", draft.npcName);
        rotation.put("weekly",   draft.weekly);
        root.put("rotation", rotation);

        // quests list
        List<Map<String, Object>> questsList = new ArrayList<>();
        for (QuestDraft q : draft.quests) {
            questsList.add(serialiseQuest(q));
        }
        root.put("quests", questsList);

        // write
        DumperOptions opts = new DumperOptions();
        opts.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        opts.setIndent(2);
        opts.setPrettyFlow(true);

        Yaml yaml = new Yaml(opts);
        Path out = questsDir.resolve(draft.baseId + ".yml");
        try (Writer w = Files.newBufferedWriter(out)) {
            yaml.dump(root, w);
        }
    }

    private Map<String, Object> serialiseQuest(QuestDraft q) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name",        q.name);
        m.put("name-color",  q.nameColor);
        m.put("description", q.description);
        if (q.displayIcon != null && !q.displayIcon.isBlank()) m.put("display-icon", q.displayIcon);
        m.put("type",        q.type.name());

        if (q.type == QuestType.GLOBAL && q.participationMin > 0) {
            m.put("participation-min", q.participationMin);
        }

        // objectives
        List<Map<String, Object>> objs = new ArrayList<>();
        for (ObjectiveDraft obj : q.objectives) {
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

        // rewards
        List<Map<String, Object>> rewards = new ArrayList<>();
        for (RewardDraft r : q.rewards) {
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
