package com.doge.quests.editor;

import com.doge.quests.DogeQuestsPlugin;
import com.doge.quests.editor.gui.*;
import com.doge.quests.model.QuestAction;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.yaml.snakeyaml.Yaml;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Manages the in-game Quest Editor using the native Hytale UI system
 * (InteractiveCustomUIPage + .ui template files), following the same
 * pattern as DogeStaff.
 */
public class QuestEditorManager {

    private final DogeQuestsPlugin plugin;
    private final Path questsDir;
    private final QuestWriter writer;

    private final Map<UUID, QuestEditorSession> sessions = new ConcurrentHashMap<>();

    public QuestEditorManager(DogeQuestsPlugin plugin) {
        this.plugin    = plugin;
        this.questsDir = plugin.getDataDirectory().resolve("quests");
        this.writer    = new QuestWriter(plugin.getDataDirectory());
    }

    public boolean isAvailable() { return true; }

    // ── Session ───────────────────────────────────────────────────────────────

    public QuestEditorSession getOrCreateSession(UUID uuid) {
        return sessions.computeIfAbsent(uuid, k -> new QuestEditorSession());
    }

    public void clearSession(UUID uuid) {
        sessions.remove(uuid);
    }

    // ── Open: home (list of files) ────────────────────────────────────────────

    public void openHome(PlayerRef playerRef, Store<EntityStore> store,
                         Ref<EntityStore> ref, World world) {
        QuestEditorSession session = getOrCreateSession(playerRef.getUuid());
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.HOME;
        session.awaitingChatInput = null;
        session.fileDrafts = loadFileDrafts();

        Player player = store.getComponent(ref, Player.getComponentType());
        player.getPageManager().openCustomPage(ref, store,
            new QuestEditorHomeGui(playerRef, this));
    }

    // ── Open: file editor ─────────────────────────────────────────────────────

    public void openFile(PlayerRef playerRef, Store<EntityStore> store,
                         Ref<EntityStore> ref, World world, String fileId) {
        QuestEditorSession session = getOrCreateSession(playerRef.getUuid());
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.FILE;
        session.currentFileId = fileId;
        session.awaitingChatInput = null;

        if (session.getCurrentFile() == null) {
            playerRef.sendMessage(Message.raw("File not found: " + fileId).color(Color.RED));
            return;
        }

        Player player = store.getComponent(ref, Player.getComponentType());
        player.getPageManager().openCustomPage(ref, store,
            new QuestEditorFileGui(playerRef, this));
    }

    // ── Open: quest editor ────────────────────────────────────────────────────

    public void openQuest(PlayerRef playerRef, Store<EntityStore> store,
                          Ref<EntityStore> ref, World world,
                          String fileId, int questIdx) {
        QuestEditorSession session = getOrCreateSession(playerRef.getUuid());
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.QUEST;
        session.currentFileId   = fileId;
        session.currentQuestIdx = questIdx;
        session.awaitingChatInput = null;

        FileDraft fd = session.getCurrentFile();
        if (fd == null) {
            playerRef.sendMessage(Message.raw("File not found: " + fileId).color(Color.RED));
            return;
        }

        if (questIdx < 0 || questIdx >= fd.quests.size()) {
            fd.quests.add(new QuestDraft());
            session.currentQuestIdx = fd.quests.size() - 1;
        }

        Player player = store.getComponent(ref, Player.getComponentType());
        player.getPageManager().openCustomPage(ref, store,
            new QuestEditorQuestGui(playerRef, this));
    }

    /** Reopen the quest editor with current session state. */
    public void refreshQuestGui(QuestEditorSession session) {
        Player player = session.store.getComponent(session.ref, Player.getComponentType());
        player.getPageManager().openCustomPage(session.ref, session.store,
            new QuestEditorQuestGui(session.playerRef, this));
    }

    // ── Open: objective action picker ─────────────────────────────────────────

    public void openObjActionPicker(PlayerRef playerRef, Store<EntityStore> store,
                                    Ref<EntityStore> ref, World world) {
        QuestEditorSession session = getOrCreateSession(playerRef.getUuid());
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.OBJ_ACTION;
        session.pendingObjective = new ObjectiveDraft();

        Player player = store.getComponent(ref, Player.getComponentType());
        player.getPageManager().openCustomPage(ref, store,
            new QuestEditorObjActionGui(playerRef, this));
    }

    // ── Open: target picker ───────────────────────────────────────────────────

    public void openTargetPicker(PlayerRef playerRef, Store<EntityStore> store,
                                 Ref<EntityStore> ref, World world,
                                 QuestAction action, int page) {
        QuestEditorSession session = getOrCreateSession(playerRef.getUuid());
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.OBJ_TARGET;
        if (session.pendingObjective != null) session.pendingObjective.action = action;
        session.targetPage = page;

        Player player = store.getComponent(ref, Player.getComponentType());
        player.getPageManager().openCustomPage(ref, store,
            new QuestEditorTargetGui(playerRef, this, action, page));
    }

    // ── Chat-input handler (called from PlayerChatEvent listener) ─────────────

    /**
     * Returns {@code true} if the message was consumed (cancel the chat event).
     */
    public boolean handleChatInput(UUID playerUUID, String message) {
        QuestEditorSession session = sessions.get(playerUUID);
        if (session == null || session.awaitingChatInput == null) return false;

        String field = session.awaitingChatInput;
        session.awaitingChatInput = null;
        String value = message.trim();

        PlayerRef playerRef = session.playerRef;

        switch (field) {
            // ── Quest fields ─────────────────────────────────────────────────
            case "q_name" -> {
                QuestDraft q = session.getCurrentQuest();
                if (q != null) q.name = value;
                scheduleReopenQuest(session);
            }
            case "q_color" -> {
                QuestDraft q = session.getCurrentQuest();
                if (q != null) q.nameColor = value.startsWith("#") ? value : "#" + value;
                scheduleReopenQuest(session);
            }
            case "q_desc" -> {
                QuestDraft q = session.getCurrentQuest();
                if (q != null) q.description = value;
                scheduleReopenQuest(session);
            }
            case "q_part_min" -> {
                QuestDraft q = session.getCurrentQuest();
                if (q != null) {
                    try { q.participationMin = Integer.parseInt(value); }
                    catch (NumberFormatException e) {
                        playerRef.sendMessage(Message.raw("Not a number: " + value).color(Color.RED));
                    }
                }
                scheduleReopenQuest(session);
            }
            // ── Objective amount ──────────────────────────────────────────────
            case "obj_amount" -> {
                try {
                    int amount = Integer.parseInt(value);
                    ObjectiveDraft pending = session.pendingObjective;
                    if (pending != null && !pending.target.isBlank()) {
                        pending.amount = amount;
                        QuestDraft q = session.getCurrentQuest();
                        if (q != null) q.objectives.add(pending);
                        session.pendingObjective = null;
                        playerRef.sendMessage(Message.raw(
                            "Objective added: " + pending.action.name() + " " + pending.target + " x" + amount)
                            .color(Color.GREEN));
                    }
                } catch (NumberFormatException e) {
                    playerRef.sendMessage(Message.raw("Not a number: " + value).color(Color.RED));
                }
                scheduleReopenQuest(session);
            }
            // ── Custom target ─────────────────────────────────────────────────
            case "custom_target" -> {
                ObjectiveDraft pending = session.pendingObjective;
                if (pending != null) {
                    pending.target = value;
                    promptChatInput(session, "obj_amount", "Enter the amount (e.g. 30):");
                }
            }
            // ── File fields ───────────────────────────────────────────────────
            case "npc_name" -> {
                FileDraft fd = session.getCurrentFile();
                if (fd != null) fd.npcName = value;
                scheduleReopenFile(session);
            }
            // ── New file ──────────────────────────────────────────────────────
            case "new_file_id" -> {
                String baseId = value.toLowerCase().replaceAll("[^a-z0-9_]", "_");
                if (baseId.isBlank()) {
                    playerRef.sendMessage(Message.raw("Invalid file ID.").color(Color.RED));
                    scheduleReopenHome(session);
                    break;
                }
                boolean exists = session.fileDrafts != null && session.fileDrafts.stream()
                    .anyMatch(f -> f.baseId.equals(baseId));
                if (exists) {
                    playerRef.sendMessage(Message.raw("File already exists: " + baseId).color(Color.RED));
                    scheduleReopenHome(session);
                    break;
                }
                FileDraft newFile = new FileDraft(baseId, toTitleCase(baseId) + " NPC", false);
                if (session.fileDrafts == null) session.fileDrafts = new ArrayList<>();
                session.fileDrafts.add(newFile);
                session.currentFileId = baseId;
                playerRef.sendMessage(Message.raw("Created new file: " + baseId + ".yml  — edit it below.").color(Color.GREEN));
                scheduleReopenFile(session);
            }
            // ── Reward command ────────────────────────────────────────────────
            case "reward_cmd" -> {
                session.pendingReward = new RewardDraft();
                session.pendingReward.command = value;
                session.pendingReward.display = value;
                promptChatInput(session, "reward_display",
                    "Enter the display text (or type SAME to reuse the command):");
            }
            // ── Reward display ────────────────────────────────────────────────
            case "reward_display" -> {
                if (session.pendingReward != null) {
                    session.pendingReward.display =
                        value.equalsIgnoreCase("SAME") ? session.pendingReward.command : value;
                    QuestDraft q = session.getCurrentQuest();
                    if (q != null) q.rewards.add(session.pendingReward);
                    session.pendingReward = null;
                    playerRef.sendMessage(Message.raw("Reward added.").color(Color.GREEN));
                }
                scheduleReopenQuest(session);
            }
        }

        return true;
    }

    public void promptChatInput(QuestEditorSession session, String field, String prompt) {
        session.awaitingChatInput = field;
        session.playerRef.sendMessage(Message.raw(prompt).color(new Color(0xFFAA00)));
    }

    private void scheduleReopenQuest(QuestEditorSession session) {
        session.world.execute(() -> refreshQuestGui(session));
    }

    private void scheduleReopenFile(QuestEditorSession session) {
        final String fid = session.currentFileId;
        session.world.execute(() ->
            openFile(session.playerRef, session.store, session.ref, session.world, fid));
    }

    private void scheduleReopenHome(QuestEditorSession session) {
        session.world.execute(() ->
            openHome(session.playerRef, session.store, session.ref, session.world));
    }

    // ── Save ──────────────────────────────────────────────────────────────────

    public void saveCurrentFile(QuestEditorSession session) {
        FileDraft fd = session.getCurrentFile();
        if (fd == null) {
            session.playerRef.sendMessage(Message.raw("No file selected.").color(Color.RED));
            return;
        }
        try {
            writer.write(fd);
            session.playerRef.sendMessage(
                Message.raw("Saved " + fd.baseId + ".yml  —  reloading quests…").color(Color.GREEN));
            plugin.reload(session.playerRef);
            scheduleReopenHome(session);
        } catch (IOException e) {
            session.playerRef.sendMessage(
                Message.raw("Failed to save: " + e.getMessage()).color(Color.RED));
        }
    }

    // ── Load FileDrafts from disk ─────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private List<FileDraft> loadFileDrafts() {
        List<FileDraft> drafts = new ArrayList<>();
        if (!Files.exists(questsDir)) return drafts;

        try (Stream<Path> stream = Files.list(questsDir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".yml"))
                  .forEach(path -> {
                      try (InputStream in = Files.newInputStream(path)) {
                          Map<String, Object> root = new Yaml().load(in);
                          if (root == null || !root.containsKey("rotation")) return;

                          Map<String, Object> rotMap = (Map<String, Object>) root.get("rotation");
                          String baseId  = (String) rotMap.get("base-id");
                          String npcName = (String) rotMap.getOrDefault("npc-name", baseId);
                          boolean weekly = Boolean.TRUE.equals(rotMap.get("weekly"));

                          FileDraft fd = new FileDraft(baseId, npcName, weekly);

                          List<Map<String, Object>> rawQuests =
                              (List<Map<String, Object>>) root.get("quests");
                          if (rawQuests != null) {
                              for (Map<String, Object> qMap : rawQuests) {
                                  fd.quests.add(parseQuestDraft(qMap));
                              }
                          }
                          drafts.add(fd);
                      } catch (Exception e) {
                          plugin.getLogger().at(Level.WARNING).log(
                              "QuestEditor: failed to load " + path.getFileName() + ": " + e.getMessage());
                      }
                  });
        } catch (IOException e) {
            plugin.getLogger().at(Level.WARNING).log(
                "QuestEditor: failed to list quest files: " + e.getMessage());
        }

        return drafts;
    }

    @SuppressWarnings("unchecked")
    private QuestDraft parseQuestDraft(Map<String, Object> m) {
        QuestDraft q = new QuestDraft();
        q.name        = str(m, "name",        "Quest");
        q.nameColor   = str(m, "name-color",  "#FFAA00");
        q.description = str(m, "description", "");

        String typeStr = str(m, "type", "INDIVIDUAL");
        try { q.type = com.doge.quests.model.QuestType.valueOf(typeStr.toUpperCase()); }
        catch (IllegalArgumentException ignored) {}

        Object pm = m.get("participation-min");
        if (pm instanceof Number n) q.participationMin = n.intValue();

        List<Map<String, Object>> rawObjs = (List<Map<String, Object>>) m.get("objectives");
        if (rawObjs != null) {
            for (Map<String, Object> o : rawObjs) {
                ObjectiveDraft obj = new ObjectiveDraft();
                try { obj.action = QuestAction.fromString(str(o, "action", "BREAK")); }
                catch (Exception ignored) {}
                obj.target = str(o, "target", "");
                Object amt = o.get("amount");
                if (amt instanceof Number n) obj.amount = n.intValue();

                Object aa = o.get("anti-abuse");
                if (aa instanceof Boolean b) { obj.antiAbuse = b; }
                else if (aa instanceof Map<?, ?> aaMap) {
                    Object nb = aaMap.get("natural-blocks");
                    if (nb instanceof Boolean b) obj.antiAbuse = b;
                    Object age = aaMap.get("age");
                    if (age instanceof Number n) obj.antiAbuseAge = n.intValue();
                }
                q.objectives.add(obj);
            }
        }

        List<?> rawRews = (List<?>) m.get("rewards");
        if (rawRews != null) {
            for (Object r : rawRews) {
                if (r instanceof Map<?, ?> rMap) {
                    String cmd = (String) rMap.get("command");
                    String dis = (String) rMap.get("display");
                    if (cmd != null) q.rewards.add(new RewardDraft(cmd, dis));
                } else if (r instanceof String s) {
                    q.rewards.add(new RewardDraft(s, s));
                }
            }
        }
        return q;
    }

    // ── Utilities ─────────────────────────────────────────────────────────────

    private static String str(Map<?, ?> m, String key, String def) {
        Object v = m.get(key);
        return (v instanceof String s && !s.isBlank()) ? s : def;
    }

    private static String toTitleCase(String snake) {
        String[] parts = snake.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!p.isEmpty())
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
        }
        return sb.toString().trim();
    }
}
