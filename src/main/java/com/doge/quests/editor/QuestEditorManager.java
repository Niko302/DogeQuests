package com.doge.quests.editor;

import com.doge.quests.DogeQuestsPlugin;
import com.doge.quests.editor.gui.*;
import com.doge.quests.model.QuestAction;
import com.doge.quests.rotation.QuestRotationManager;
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
    private final Path challengesDir;
    private final QuestWriter     writer;
    private final ChallengeWriter challengeWriter;

    private final Map<UUID, QuestEditorSession> sessions = new ConcurrentHashMap<>();

    public QuestEditorManager(DogeQuestsPlugin plugin) {
        this.plugin          = plugin;
        this.questsDir       = plugin.getDataDirectory().resolve("quests");
        this.challengesDir   = plugin.getDataDirectory().resolve("challenges");
        this.writer          = new QuestWriter(plugin.getDataDirectory());
        this.challengeWriter = new ChallengeWriter(plugin.getDataDirectory());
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
            QuestDraft draft = new QuestDraft();
            if (!fd.quests.isEmpty()) draft.nameColor = fd.quests.get(0).nameColor;
            fd.quests.add(draft);
            session.currentQuestIdx = fd.quests.size() - 1;
        }

        Player player = store.getComponent(ref, Player.getComponentType());
        player.getPageManager().openCustomPage(ref, store,
            new QuestEditorQuestGui(playerRef, this));
    }

    // ── Open: challenges home (list of categories) ────────────────────────────

    public void openChallengesHome(PlayerRef playerRef, Store<EntityStore> store,
                                   Ref<EntityStore> ref, World world) {
        QuestEditorSession session = getOrCreateSession(playerRef.getUuid());
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.CHALLENGES_HOME;
        session.editingChallenge = false;
        session.awaitingChatInput = null;
        session.categoryDrafts = loadCategoryDrafts();

        Player player = store.getComponent(ref, Player.getComponentType());
        player.getPageManager().openCustomPage(ref, store,
            new QuestEditorChallengesHomeGui(playerRef, this));
    }

    // ── Open: category editor ─────────────────────────────────────────────────

    public void openCategory(PlayerRef playerRef, Store<EntityStore> store,
                             Ref<EntityStore> ref, World world, String categoryId) {
        QuestEditorSession session = getOrCreateSession(playerRef.getUuid());
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.CATEGORY;
        session.editingChallenge = false;
        session.currentCategoryId = categoryId;
        session.awaitingChatInput = null;

        if (session.getCurrentCategory() == null) {
            playerRef.sendMessage(Message.raw("Category not found: " + categoryId).color(java.awt.Color.RED));
            return;
        }

        Player player = store.getComponent(ref, Player.getComponentType());
        player.getPageManager().openCustomPage(ref, store,
            new QuestEditorCategoryGui(playerRef, this));
    }

    // ── Open: challenge editor ────────────────────────────────────────────────

    public void openChallenge(PlayerRef playerRef, Store<EntityStore> store,
                              Ref<EntityStore> ref, World world,
                              String categoryId, int challengeIdx) {
        QuestEditorSession session = getOrCreateSession(playerRef.getUuid());
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.CHALLENGE;
        session.editingChallenge = true;
        session.currentCategoryId = categoryId;
        session.currentChallengeIdx = challengeIdx;
        session.awaitingChatInput = null;

        CategoryDraft cat = session.getCurrentCategory();
        if (cat == null) {
            playerRef.sendMessage(Message.raw("Category not found: " + categoryId).color(java.awt.Color.RED));
            return;
        }

        if (challengeIdx < 0 || challengeIdx >= cat.challenges.size()) {
            ChallengeDraft draft = new ChallengeDraft();
            draft.localId = "challenge_" + (cat.challenges.size() + 1);
            draft.name = "New Challenge " + (cat.challenges.size() + 1);
            if (!cat.challenges.isEmpty()) draft.nameColor = cat.challenges.get(0).nameColor;
            cat.challenges.add(draft);
            session.currentChallengeIdx = cat.challenges.size() - 1;
        }

        Player player = store.getComponent(ref, Player.getComponentType());
        player.getPageManager().openCustomPage(ref, store,
            new QuestEditorChallengeGui(playerRef, this));
    }

    /** Reopen the challenge editor with current session state. */
    public void refreshChallengeGui(QuestEditorSession session) {
        Player player = session.store.getComponent(session.ref, Player.getComponentType());
        player.getPageManager().openCustomPage(session.ref, session.store,
            new QuestEditorChallengeGui(session.playerRef, this));
    }

    // ── Save challenge category ───────────────────────────────────────────────

    public void saveCurrentCategory(QuestEditorSession session) {
        CategoryDraft cat = session.getCurrentCategory();
        if (cat == null) {
            session.playerRef.sendMessage(Message.raw("No category selected.").color(java.awt.Color.RED));
            return;
        }
        try {
            challengeWriter.write(cat);
            session.playerRef.sendMessage(
                Message.raw("Saved " + cat.categoryId + ".yml  —  reloading…").color(java.awt.Color.GREEN));
            plugin.reload(session.playerRef);
            session.world.execute(() ->
                openChallengesHome(session.playerRef, session.store, session.ref, session.world));
        } catch (IOException e) {
            session.playerRef.sendMessage(
                Message.raw("Failed to save: " + e.getMessage()).color(java.awt.Color.RED));
        }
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
        session.targetSearch = "";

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

    // ── Chat-input handler (legacy — kept for any remaining command-based cases) ─

    /**
     * Returns {@code true} if the message was consumed (cancel the chat event).
     * All text input is now handled inline in the GUI; this is a no-op stub.
     */
    public boolean handleChatInput(UUID playerUUID, String message) {
        QuestEditorSession session = sessions.get(playerUUID);
        if (session == null || session.awaitingChatInput == null) return false;
        session.awaitingChatInput = null;
        return false;
    }

    private void scheduleReopenHome(QuestEditorSession session) {
        session.world.execute(() ->
            openHome(session.playerRef, session.store, session.ref, session.world));
    }

    // ── Active quest switching ────────────────────────────────────────────────

    public void setActiveQuest(QuestEditorSession session, int idx) {
        FileDraft fd = session.getCurrentFile();
        if (fd == null || idx < 0 || idx >= fd.quests.size()) return;
        fd.activeQuestIdx = idx;
        QuestRotationManager rm = plugin.getRotationManager();
        if (rm != null) rm.forceActivate(fd.baseId, idx);
        openFile(session.playerRef, session.store, session.ref, session.world, fd.baseId);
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

    // ── Load CategoryDrafts from disk ────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private List<CategoryDraft> loadCategoryDrafts() {
        List<CategoryDraft> drafts = new ArrayList<>();
        if (!Files.exists(challengesDir)) return drafts;

        try (Stream<Path> stream = Files.list(challengesDir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".yml"))
                  .sorted()
                  .forEach(path -> {
                      try (InputStream in = Files.newInputStream(path)) {
                          Map<String, Object> root = new Yaml().load(in);
                          if (root == null || !root.containsKey("category")) return;

                          Map<String, Object> catMap = (Map<String, Object>) root.get("category");
                          String catId   = (String) catMap.get("id");
                          String catName = (String) catMap.getOrDefault("name", catId);
                          if (catId == null) return;

                          CategoryDraft cat = new CategoryDraft(catId, catName);
                          cat.icon = str(catMap, "icon", "");

                          List<Map<String, Object>> rawChallenges =
                              (List<Map<String, Object>>) root.get("challenges");
                          if (rawChallenges != null) {
                              for (Map<String, Object> cm : rawChallenges) {
                                  cat.challenges.add(parseChallengeDraft(cm));
                              }
                          }
                          drafts.add(cat);
                      } catch (Exception e) {
                          plugin.getLogger().at(Level.WARNING).log(
                              "QuestEditor: failed to load " + path.getFileName() + ": " + e.getMessage());
                      }
                  });
        } catch (IOException e) {
            plugin.getLogger().at(Level.WARNING).log(
                "QuestEditor: failed to list challenge files: " + e.getMessage());
        }

        return drafts;
    }

    @SuppressWarnings("unchecked")
    private ChallengeDraft parseChallengeDraft(Map<String, Object> m) {
        ChallengeDraft ch = new ChallengeDraft();
        ch.localId      = str(m, "id",           "new_challenge");
        ch.name         = str(m, "name",          "Challenge");
        ch.nameColor    = str(m, "name-color",    "#FFAA00");
        ch.description  = str(m, "description",   "");
        ch.displayIcon  = str(m, "display-icon",  "");

        List<Map<String, Object>> rawObjs = (List<Map<String, Object>>) m.get("objectives");
        if (rawObjs != null) {
            for (Map<String, Object> o : rawObjs) {
                ObjectiveDraft obj = new ObjectiveDraft();
                try { obj.action = com.doge.quests.model.QuestAction.fromString(str(o, "action", "BREAK")); }
                catch (Exception ignored) {}
                obj.target = str(o, "target", "");
                Object amt = o.get("amount");
                if (amt instanceof Number n) obj.amount = n.intValue();
                ch.objectives.add(obj);
            }
        }

        List<?> rawRews = (List<?>) m.get("rewards");
        if (rawRews != null) {
            for (Object r : rawRews) {
                if (r instanceof Map<?, ?> rMap) {
                    String cmd = (String) rMap.get("command");
                    String dis = (String) rMap.get("display");
                    if (cmd != null) ch.rewards.add(new RewardDraft(cmd, dis != null ? dis : cmd));
                }
            }
        }
        return ch;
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

                          // Load active variant index from rotation state
                          QuestRotationManager rm = plugin.getRotationManager();
                          if (rm != null) fd.activeQuestIdx = rm.getActiveIndex(baseId);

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
        q.name        = str(m, "name",         "Quest");
        q.nameColor   = str(m, "name-color",   "#FFAA00");
        q.description = str(m, "description",  "");
        q.displayIcon = str(m, "display-icon", "");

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
                } else { obj.antiAbuse = true; } // default on when absent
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
