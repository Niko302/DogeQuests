package com.doge.quests.editor;

import com.doge.quests.DogeQuestsPlugin;
import com.doge.quests.model.QuestAction;
import com.doge.quests.model.QuestType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.niko.dogegui.DogeGuiPlugin;
import com.niko.dogegui.api.ActionResult;
import com.niko.dogegui.api.DogeGuiAPI;
import com.niko.dogegui.api.GuiContext;
import com.niko.dogegui.config.GuiConfig;
import com.niko.dogegui.config.elements.*;
import org.yaml.snakeyaml.Yaml;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Manages the in-game Quest Editor GUI.
 *
 * <p><b>Screens:</b>
 * <ol>
 *   <li>Home — list of all quest YAML files</li>
 *   <li>File — rotation settings + quest variants for one file</li>
 *   <li>Quest — full field editor for one quest variant</li>
 *   <li>Obj Action — pick BREAK / PLACE / KILL / CRAFT / FISH</li>
 *   <li>Obj Target — paginated entity / block picker (like {@code /npc spawn})</li>
 * </ol>
 *
 * <p>Text-field editing uses a <em>chat-input capture</em> pattern: the GUI
 * closes, the player types the value in chat, and the GUI reopens automatically.
 *
 * <p>No-op if DogeGui is not installed.
 */
public class QuestEditorManager {

    private static final int TARGETS_PER_PAGE = 12;

    private final DogeQuestsPlugin plugin;
    private final Path questsDir;
    private final QuestWriter writer;
    private final boolean available;

    private final Map<UUID, QuestEditorSession> sessions = new ConcurrentHashMap<>();

    public QuestEditorManager(DogeQuestsPlugin plugin) {
        this.plugin    = plugin;
        this.questsDir = plugin.getDataDirectory().resolve("quests");
        this.writer    = new QuestWriter(plugin.getDataDirectory());
        this.available = DogeGuiAPI.isAvailable();

        if (available) {
            registerGuis();
            registerActions();
        }
    }

    public boolean isAvailable() { return available; }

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
        if (!available) return;

        UUID uuid = playerRef.getUuid();
        QuestEditorSession session = getOrCreateSession(uuid);
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.HOME;
        session.awaitingChatInput = null;

        // Load fresh from disk every time home is opened
        session.fileDrafts = loadFileDrafts();

        List<Map<String, Object>> rows = new ArrayList<>();
        for (FileDraft fd : session.fileDrafts) {
            Map<String, Object> r = new HashMap<>();
            r.put("file_id",   fd.baseId);
            r.put("npc_name",  fd.npcName);
            r.put("rotation",  fd.weekly ? "Weekly" : "Daily");
            r.put("q_count",   fd.quests.size() + " quest" + (fd.quests.size() == 1 ? "" : "s"));
            rows.add(r);
        }

        GuiContext ctx = GuiContext.builder()
            .forPlayer(uuid)
            .set("file_rows", rows)
            .build();

        DogeGuiAPI.get().openGui("quest_editor_home", playerRef, store, ctx);
    }

    // ── Open: file editor ─────────────────────────────────────────────────────

    public void openFile(PlayerRef playerRef, Store<EntityStore> store,
                         Ref<EntityStore> ref, World world, String fileId) {
        if (!available) return;

        UUID uuid = playerRef.getUuid();
        QuestEditorSession session = getOrCreateSession(uuid);
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.FILE;
        session.currentFileId = fileId;
        session.awaitingChatInput = null;

        FileDraft fd = session.getCurrentFile();
        if (fd == null) {
            playerRef.sendMessage(Message.raw("File not found: " + fileId).color(Color.RED));
            return;
        }

        List<Map<String, Object>> questRows = new ArrayList<>();
        for (int i = 0; i < fd.quests.size(); i++) {
            QuestDraft q = fd.quests.get(i);
            Map<String, Object> r = new HashMap<>();
            r.put("idx",   String.valueOf(i));
            r.put("name",  q.name);
            r.put("color", q.nameColor);
            r.put("type",  q.type.name());
            questRows.add(r);
        }

        GuiContext ctx = GuiContext.builder()
            .forPlayer(uuid)
            .set("file_id",    fd.baseId)
            .set("npc_name",   fd.npcName)
            .set("rotation",   fd.weekly ? "Weekly" : "Daily")
            .set("quest_rows", questRows)
            .build();

        DogeGuiAPI.get().openGui("quest_editor_file", playerRef, store, ctx);
    }

    // ── Open: quest editor ────────────────────────────────────────────────────

    public void openQuest(PlayerRef playerRef, Store<EntityStore> store,
                          Ref<EntityStore> ref, World world,
                          String fileId, int questIdx) {
        if (!available) return;

        UUID uuid = playerRef.getUuid();
        QuestEditorSession session = getOrCreateSession(uuid);
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.QUEST;
        session.currentFileId  = fileId;
        session.currentQuestIdx = questIdx;
        session.awaitingChatInput = null;

        FileDraft fd = session.getCurrentFile();
        if (fd == null) {
            playerRef.sendMessage(Message.raw("File not found: " + fileId).color(Color.RED));
            return;
        }

        // New quest?
        if (questIdx < 0 || questIdx >= fd.quests.size()) {
            QuestDraft blank = new QuestDraft();
            fd.quests.add(blank);
            session.currentQuestIdx = fd.quests.size() - 1;
        }

        buildAndOpenQuestGui(playerRef, store, session);
    }

    /** Rebuild and reopen the quest editor with current session state. */
    public void refreshQuestGui(QuestEditorSession session) {
        if (!available) return;
        buildAndOpenQuestGui(session.playerRef, session.store, session);
    }

    private void buildAndOpenQuestGui(PlayerRef playerRef,
                                      Store<EntityStore> store,
                                      QuestEditorSession session) {
        QuestDraft q  = session.getCurrentQuest();
        FileDraft  fd = session.getCurrentFile();
        if (q == null || fd == null) return;

        List<Map<String, Object>> objRows = new ArrayList<>();
        for (int i = 0; i < q.objectives.size(); i++) {
            ObjectiveDraft obj = q.objectives.get(i);
            Map<String, Object> r = new HashMap<>();
            r.put("idx",  String.valueOf(i));
            r.put("desc", obj.describe());
            objRows.add(r);
        }

        List<Map<String, Object>> rewRows = new ArrayList<>();
        for (int i = 0; i < q.rewards.size(); i++) {
            RewardDraft rew = q.rewards.get(i);
            Map<String, Object> r = new HashMap<>();
            r.put("idx",  String.valueOf(i));
            r.put("desc", truncate(rew.describe(), 55));
            rewRows.add(r);
        }

        // Description preview: first 60 chars
        String descPreview = q.description.isBlank() ? "(none)"
            : truncate(q.description, 60);

        GuiContext ctx = GuiContext.builder()
            .forPlayer(playerRef.getUuid())
            .set("file_id",        fd.baseId)
            .set("quest_idx",      String.valueOf(session.currentQuestIdx))
            .set("q_name",         q.name)
            .set("q_color",        q.nameColor)
            .set("q_desc_preview", descPreview)
            .set("q_type",         q.type.name())
            .set("q_part_min",     String.valueOf(q.participationMin))
            .set("is_global",      q.type == QuestType.GLOBAL)
            .set("obj_rows",       objRows)
            .set("rew_rows",       rewRows)
            .build();

        DogeGuiAPI.get().openGui("quest_editor_quest", playerRef, store, ctx);
    }

    // ── Open: objective action picker ─────────────────────────────────────────

    public void openObjActionPicker(PlayerRef playerRef, Store<EntityStore> store,
                                    Ref<EntityStore> ref, World world) {
        if (!available) return;

        UUID uuid = playerRef.getUuid();
        QuestEditorSession session = getOrCreateSession(uuid);
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.OBJ_ACTION;
        session.pendingObjective = new ObjectiveDraft();

        GuiContext ctx = GuiContext.builder().forPlayer(uuid).build();
        DogeGuiAPI.get().openGui("quest_editor_obj_action", playerRef, store, ctx);
    }

    // ── Open: target picker ───────────────────────────────────────────────────

    public void openTargetPicker(PlayerRef playerRef, Store<EntityStore> store,
                                 Ref<EntityStore> ref, World world,
                                 QuestAction action, int page) {
        if (!available) return;

        UUID uuid = playerRef.getUuid();
        QuestEditorSession session = getOrCreateSession(uuid);
        session.updateContext(store, ref, playerRef, world);
        session.screen = QuestEditorSession.Screen.OBJ_TARGET;
        if (session.pendingObjective != null) session.pendingObjective.action = action;
        session.targetPage = page;

        List<HytaleTypes.TargetEntry> allTargets = HytaleTypes.forAction(action);
        int totalPages = Math.max(1, (int) Math.ceil((double) allTargets.size() / TARGETS_PER_PAGE));
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));
        session.targetPage = clampedPage;

        int from = clampedPage * TARGETS_PER_PAGE;
        int to   = Math.min(from + TARGETS_PER_PAGE, allTargets.size());
        List<HytaleTypes.TargetEntry> pageItems = allTargets.subList(from, to);

        List<Map<String, Object>> rows = new ArrayList<>();
        for (HytaleTypes.TargetEntry t : pageItems) {
            Map<String, Object> r = new HashMap<>();
            r.put("id",       t.id());
            r.put("display",  t.display());
            r.put("category", t.category());
            r.put("label",    t.display() + "  §7(" + t.id() + ")");
            rows.add(r);
        }

        GuiContext ctx = GuiContext.builder()
            .forPlayer(uuid)
            .set("action_label",  HytaleTypes.actionLabel(action))
            .set("action_name",   action.name())
            .set("page_label",    "Page " + (clampedPage + 1) + " / " + totalPages)
            .set("targets",       rows)
            .set("prev_page",     String.valueOf(Math.max(0, clampedPage - 1)))
            .set("next_page",     String.valueOf(Math.min(totalPages - 1, clampedPage + 1)))
            .set("has_prev",      clampedPage > 0)
            .set("has_next",      clampedPage < totalPages - 1)
            .build();

        DogeGuiAPI.get().openGui("quest_editor_obj_target", playerRef, store, ctx);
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
                if (q != null) { q.name = value; }
                scheduleReopenQuest(session);
            }
            case "q_color" -> {
                QuestDraft q = session.getCurrentQuest();
                if (q != null) {
                    // Accept both "#RRGGBB" and "RRGGBB"
                    q.nameColor = value.startsWith("#") ? value : "#" + value;
                }
                scheduleReopenQuest(session);
            }
            case "q_desc" -> {
                QuestDraft q = session.getCurrentQuest();
                if (q != null) { q.description = value; }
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
                            "Objective added: " + (pending.action.name() + " " + pending.target + " x" + amount))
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
                    promptChatInput(session, "obj_amount",
                        "Enter the amount (e.g. 30):");
                }
                // Don't reopen yet — waiting for amount next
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
                // Check duplicate
                boolean exists = session.fileDrafts.stream()
                    .anyMatch(f -> f.baseId.equals(baseId));
                if (exists) {
                    playerRef.sendMessage(Message.raw("File already exists: " + baseId).color(Color.RED));
                    scheduleReopenHome(session);
                    break;
                }
                FileDraft newFile = new FileDraft(baseId, toTitleCase(baseId) + " NPC", false);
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
                    "Enter the display text shown in GUI (or type SAME to reuse the command):");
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

        return true; // consumed
    }

    private void promptChatInput(QuestEditorSession session, String field, String prompt) {
        session.awaitingChatInput = field;
        session.playerRef.sendMessage(Message.raw(prompt).color(new Color(0xFFAA00)));
    }

    private void scheduleReopenQuest(QuestEditorSession session) {
        session.world.execute(() -> refreshQuestGui(session));
    }

    private void scheduleReopenFile(QuestEditorSession session) {
        final String fid = session.currentFileId;
        session.world.execute(() -> openFile(session.playerRef, session.store, session.ref, session.world, fid));
    }

    private void scheduleReopenHome(QuestEditorSession session) {
        session.world.execute(() -> openHome(session.playerRef, session.store, session.ref, session.world));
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
            // Reload plugin config/quests so the changes take effect immediately
            plugin.reload(session.playerRef);
            // Return admin to home with fresh data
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

                          Map<String, Object> rotMap =
                              (Map<String, Object>) root.get("rotation");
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
        q.name        = str(m, "name",       "Quest");
        q.nameColor   = str(m, "name-color", "#FFAA00");
        q.description = str(m, "description","");

        String typeStr = str(m, "type", "INDIVIDUAL");
        try { q.type = QuestType.valueOf(typeStr.toUpperCase()); }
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

    // ── GUI registration ──────────────────────────────────────────────────────

    private void registerGuis() {
        DogeGuiPlugin plugin = DogeGuiPlugin.getInstance();
        plugin.getGuiRegistry().register("quest_editor_home",       buildHomeGui());
        plugin.getGuiRegistry().register("quest_editor_file",       buildFileGui());
        plugin.getGuiRegistry().register("quest_editor_quest",      buildQuestGui());
        plugin.getGuiRegistry().register("quest_editor_obj_action", buildObjActionGui());
        plugin.getGuiRegistry().register("quest_editor_obj_target", buildTargetPickerGui());
    }

    private void registerActions() {
        // Toggle quest type
        DogeGuiAPI.get().registerAction("dogequests:editor_toggle_type", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            QuestDraft q = session.getCurrentQuest();
            if (q == null) return ActionResult.failure("No quest selected.");
            q.type = (q.type == QuestType.INDIVIDUAL) ? QuestType.GLOBAL : QuestType.INDIVIDUAL;
            refreshQuestGui(session);
            return ActionResult.successAndClose("Toggled.");
        });

        // Toggle rotation period
        DogeGuiAPI.get().registerAction("dogequests:editor_toggle_weekly", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            FileDraft fd = session.getCurrentFile();
            if (fd == null) return ActionResult.failure("No file selected.");
            fd.weekly = !fd.weekly;
            openFile(session.playerRef, session.store, session.ref, session.world, fd.baseId);
            return ActionResult.successAndClose("Toggled.");
        });

        // Toggle anti-abuse on pending objective
        DogeGuiAPI.get().registerAction("dogequests:editor_toggle_antiabuse", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            if (session.pendingObjective != null) {
                session.pendingObjective.antiAbuse = !session.pendingObjective.antiAbuse;
            }
            // Reopen target picker (anti-abuse applies to the pending obj before amount)
            // Just send a message; this is toggled during target picker view
            playerRef.sendMessage(Message.raw(
                "Anti-abuse: " + (session.pendingObjective != null && session.pendingObjective.antiAbuse ? "ON" : "OFF"))
                .color(new Color(0xFFAA00)));
            return ActionResult.success();
        });

        // Navigate back to home from file editor
        DogeGuiAPI.get().registerAction("dogequests:editor_back_home", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            openHome(session.playerRef, session.store, session.ref, session.world);
            return ActionResult.successAndClose("Back.");
        });

        // Navigate back to file editor from quest editor
        DogeGuiAPI.get().registerAction("dogequests:editor_back_file", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            String fid = session.currentFileId;
            if (fid == null) return ActionResult.failure("No file selected.");
            openFile(session.playerRef, session.store, session.ref, session.world, fid);
            return ActionResult.successAndClose("Back.");
        });

        // Navigate back to quest editor from obj picker
        DogeGuiAPI.get().registerAction("dogequests:editor_back_quest", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            session.pendingObjective = null;
            refreshQuestGui(session);
            return ActionResult.successAndClose("Back.");
        });

        // Prev / next target page
        DogeGuiAPI.get().registerAction("dogequests:editor_prev_page", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            if (session.pendingObjective == null) return ActionResult.failure("No pending objective.");
            openTargetPicker(session.playerRef, session.store, session.ref, session.world,
                session.pendingObjective.action, session.targetPage - 1);
            return ActionResult.successAndClose("Prev page.");
        });

        DogeGuiAPI.get().registerAction("dogequests:editor_next_page", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            if (session.pendingObjective == null) return ActionResult.failure("No pending objective.");
            openTargetPicker(session.playerRef, session.store, session.ref, session.world,
                session.pendingObjective.action, session.targetPage + 1);
            return ActionResult.successAndClose("Next page.");
        });

        // Custom target (via chat)
        DogeGuiAPI.get().registerAction("dogequests:editor_custom_target", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            promptChatInput(session, "custom_target",
                "Type the custom target ID (e.g. rock_quartz):");
            return ActionResult.successAndClose("Awaiting chat input.");
        });

        // Save current file
        DogeGuiAPI.get().registerAction("dogequests:editor_save_file", (playerRef, ctx) -> {
            QuestEditorSession session = sessions.get(playerRef.getUuid());
            if (session == null) return ActionResult.failure("No editor session.");
            saveCurrentFile(session);
            return ActionResult.successAndClose("Saving…");
        });
    }

    // ── GUI builders ──────────────────────────────────────────────────────────

    private GuiConfig buildHomeGui() {
        return new GuiConfig("quest_editor_home", "Quest Editor", "default", 620, 580,
            new ContainerConfig(null, null,
                Map.of("padding", "18", "layout-mode", "top"),
                List.of(
                    new TextConfig(null, "Quest Editor",
                        Map.of("font-size", "24", "color", "#FFAA00")),
                    new TextConfig(null, "Select a quest file to edit, or create a new one.",
                        Map.of("font-size", "17", "color", "#AAAAAA")),
                    new SpacerConfig(null, 10, null),

                    // Scrollable file list
                    new ContainerConfig(null, null,
                        Map.of("flex-weight", "1", "layout-mode", "top-scrolling"),
                        List.of(
                            new ForeachConfig(null, "file_rows", "f", null,
                                new ContainerConfig(null, null,
                                    Map.of("anchor-height", "42", "layout-mode", "left",
                                           "margin-bottom", "4"),
                                    List.of(
                                        new ContainerConfig(null, null, Map.of("flex-weight", "1", "layout-mode", "top"), List.of(
                                            new TextConfig(null, "{f.npc_name}  §7({f.file_id})",
                                                Map.of("font-size", "19")),
                                            new TextConfig(null, "{f.rotation} · {f.q_count}",
                                                Map.of("font-size", "16", "color", "#888888"))
                                        )),
                                        new ButtonConfig("edit-btn-{f.file_id}", "Edit", null, null, false,
                                            Map.of("anchor-width", "80"),
                                            List.of(new ButtonConfig.CommandAction("/dq editor file {f.file_id}")))
                                    )
                                )
                            )
                        )
                    ),

                    new SpacerConfig(null, 8, null),
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "40", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("new-btn", "+ New Quest File", null, null, false,
                                Map.of("flex-weight", "1", "margin-right", "8"),
                                List.of(new ButtonConfig.CommandAction("/dq editor newfile"))),
                            new ButtonConfig("close-btn", "Close", null, null, true,
                                Map.of("anchor-width", "90"),
                                List.of())
                        )
                    )
                )
            )
        );
    }

    private GuiConfig buildFileGui() {
        return new GuiConfig("quest_editor_file", "Edit Quest File", "default", 640, 600,
            new ContainerConfig(null, null,
                Map.of("padding", "18", "layout-mode", "top"),
                List.of(
                    new TextConfig(null, "Editing: {file_id}.yml",
                        Map.of("font-size", "22", "color", "#FFAA00")),
                    new SpacerConfig(null, 6, null),

                    // Rotation settings row
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "38", "layout-mode", "left", "margin-bottom", "4"),
                        List.of(
                            new TextConfig(null, "NPC Name:",
                                Map.of("font-size", "18", "anchor-width", "110")),
                            new TextConfig(null, "{npc_name}",
                                Map.of("font-size", "18", "flex-weight", "1", "color", "#FFFF55")),
                            new ButtonConfig("edit-npc", "Edit", null, null, false,
                                Map.of("anchor-width", "70"),
                                List.of(new ButtonConfig.CommandAction("/dq editor editfield npc_name")))
                        )
                    ),
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "38", "layout-mode", "left", "margin-bottom", "8"),
                        List.of(
                            new TextConfig(null, "Rotation:",
                                Map.of("font-size", "18", "anchor-width", "110")),
                            new ButtonConfig("toggle-weekly", "{rotation}", null, null, false,
                                Map.of("flex-weight", "1"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_toggle_weekly")))
                        )
                    ),

                    new TextConfig(null, "Quest Variants:",
                        Map.of("font-size", "19", "color", "#FFFFFF")),
                    new SpacerConfig(null, 4, null),

                    // Quest list
                    new ContainerConfig(null, null,
                        Map.of("flex-weight", "1", "layout-mode", "top-scrolling"),
                        List.of(
                            new ForeachConfig(null, "quest_rows", "qr", null,
                                new ContainerConfig(null, null,
                                    Map.of("anchor-height", "38", "layout-mode", "left",
                                           "margin-bottom", "3"),
                                    List.of(
                                        new ContainerConfig(null, null, Map.of("flex-weight", "1", "layout-mode", "top"), List.of(
                                            new TextConfig(null, "{qr.name}",
                                                Map.of("font-size", "18", "color", "{qr.color}")),
                                            new TextConfig(null, "{qr.type}",
                                                Map.of("font-size", "15", "color", "#888888"))
                                        )),
                                        new ButtonConfig("edit-quest-{qr.idx}", "Edit", null, null, false,
                                            Map.of("anchor-width", "65", "margin-right", "4"),
                                            List.of(new ButtonConfig.CommandAction(
                                                "/dq editor quest {file_id} {qr.idx}"))),
                                        new ButtonConfig("del-quest-{qr.idx}", "✕", null, null, false,
                                            Map.of("anchor-width", "36"),
                                            List.of(new ButtonConfig.CommandAction(
                                                "/dq editor removequest {qr.idx}")))
                                    )
                                )
                            )
                        )
                    ),

                    new SpacerConfig(null, 6, null),
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "40", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("add-quest", "+ Add Quest", null, null, false,
                                Map.of("flex-weight", "1", "margin-right", "6"),
                                List.of(new ButtonConfig.CommandAction("/dq editor quest {file_id} -1"))),
                            new ButtonConfig("save-btn", "💾 Save & Reload", null, null, false,
                                Map.of("flex-weight", "1", "margin-right", "6"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_save_file"))),
                            new ButtonConfig("back-btn", "Back", null, null, false,
                                Map.of("anchor-width", "70"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_back_home")))
                        )
                    )
                )
            )
        );
    }

    private GuiConfig buildQuestGui() {
        return new GuiConfig("quest_editor_quest", "Edit Quest", "default", 660, 660,
            new ContainerConfig(null, null,
                Map.of("padding", "16", "layout-mode", "top"),
                List.of(
                    new TextConfig(null, "{q_name}",
                        Map.of("font-size", "22", "color", "{q_color}")),
                    new SpacerConfig(null, 6, null),

                    // Field rows
                    fieldRow("Name:",        "{q_name}",         "#FFFF55", "/dq editor editfield q_name"),
                    fieldRow("Color:",       "{q_color}",        "{q_color}", "/dq editor editfield q_color"),
                    fieldRow("Description:", "{q_desc_preview}", "#AAAAAA", "/dq editor editfield q_desc"),

                    // Type toggle row
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "36", "layout-mode", "left", "margin-bottom", "4"),
                        List.of(
                            new TextConfig(null, "Type:", Map.of("font-size", "18", "anchor-width", "120")),
                            new ButtonConfig("toggle-type", "{q_type}", null, null, false,
                                Map.of("flex-weight", "1"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_toggle_type")))
                        )
                    ),
                    // Participation-min (shown always; relevant only for GLOBAL)
                    fieldRow("Part. Min:", "{q_part_min}", "#AAAAAA", "/dq editor editfield q_part_min"),

                    new SpacerConfig(null, 8, null),
                    new TextConfig(null, "Objectives:", Map.of("font-size", "19", "color", "#FFFFFF")),
                    new SpacerConfig(null, 4, null),

                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "120", "layout-mode", "top-scrolling"),
                        List.of(
                            new ForeachConfig(null, "obj_rows", "obj", null,
                                new ContainerConfig(null, null,
                                    Map.of("anchor-height", "34", "layout-mode", "left",
                                           "margin-bottom", "3"),
                                    List.of(
                                        new TextConfig(null, "{obj.desc}",
                                            Map.of("font-size", "17", "flex-weight", "1",
                                                   "color", "#CCFFCC")),
                                        new ButtonConfig("del-obj-{obj.idx}", "✕", null, null, false,
                                            Map.of("anchor-width", "36"),
                                            List.of(new ButtonConfig.CommandAction(
                                                "/dq editor removeobj {obj.idx}")))
                                    )
                                )
                            )
                        )
                    ),
                    new ButtonConfig("add-obj", "+ Add Objective", null, null, false,
                        Map.of("anchor-height", "34", "margin-bottom", "8"),
                        List.of(new ButtonConfig.CommandAction("/dq editor addobj"))),

                    new TextConfig(null, "Rewards:", Map.of("font-size", "19", "color", "#FFFFFF")),
                    new SpacerConfig(null, 4, null),

                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "100", "layout-mode", "top-scrolling"),
                        List.of(
                            new ForeachConfig(null, "rew_rows", "rew", null,
                                new ContainerConfig(null, null,
                                    Map.of("anchor-height", "34", "layout-mode", "left",
                                           "margin-bottom", "3"),
                                    List.of(
                                        new TextConfig(null, "{rew.desc}",
                                            Map.of("font-size", "17", "flex-weight", "1",
                                                   "color", "#AAFFFF")),
                                        new ButtonConfig("del-rew-{rew.idx}", "✕", null, null, false,
                                            Map.of("anchor-width", "36"),
                                            List.of(new ButtonConfig.CommandAction(
                                                "/dq editor removereward {rew.idx}")))
                                    )
                                )
                            )
                        )
                    ),
                    new ButtonConfig("add-rew", "+ Add Reward", null, null, false,
                        Map.of("anchor-height", "34", "margin-bottom", "6"),
                        List.of(new ButtonConfig.CommandAction("/dq editor addreward"))),

                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "40", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("save-file", "💾 Save File", null, null, false,
                                Map.of("flex-weight", "1", "margin-right", "6"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_save_file"))),
                            new ButtonConfig("back-btn", "Back", null, null, false,
                                Map.of("anchor-width", "80"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_back_file")))
                        )
                    )
                )
            )
        );
    }

    private GuiConfig buildObjActionGui() {
        return new GuiConfig("quest_editor_obj_action", "Select Action Type", "default", 500, 320,
            new ContainerConfig(null, null,
                Map.of("padding", "20", "layout-mode", "top"),
                List.of(
                    new TextConfig(null, "What should the player do?",
                        Map.of("font-size", "20", "color", "#FFFFFF")),
                    new SpacerConfig(null, 14, null),
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "50", "layout-mode", "left"),
                        List.of(
                            actionBtn("Break Block", "BREAK"),
                            actionBtn("Place Block", "PLACE"),
                            actionBtn("Kill Entity", "KILL")
                        )
                    ),
                    new SpacerConfig(null, 8, null),
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "50", "layout-mode", "left"),
                        List.of(
                            actionBtn("Craft Item",  "CRAFT"),
                            actionBtn("Catch Fish",  "FISH"),
                            new ButtonConfig("cancel-btn", "Cancel", null, null, true,
                                Map.of("flex-weight", "1"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_back_quest")))
                        )
                    )
                )
            )
        );
    }

    private GuiConfig buildTargetPickerGui() {
        return new GuiConfig("quest_editor_obj_target", "Select Target", "default", 640, 580,
            new ContainerConfig(null, null,
                Map.of("padding", "16", "layout-mode", "top"),
                List.of(
                    // Header: action + page
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "32", "layout-mode", "left"),
                        List.of(
                            new TextConfig(null, "{action_label}",
                                Map.of("font-size", "21", "color", "#FFAA00", "flex-weight", "1")),
                            new TextConfig(null, "{page_label}",
                                Map.of("font-size", "17", "color", "#888888", "anchor-width", "100"))
                        )
                    ),
                    new SpacerConfig(null, 6, null),

                    // Scrollable target list
                    // Each row is a button. The button label shows display name + id.
                    // Note: {t.label}, {t.id} use DogeGui's template interpolation inside ForeachConfig.
                    // If your DogeGui version does not support template vars in CommandAction strings,
                    // upgrade DogeGui or use /dq editor settarget_slot with numbered buttons.
                    new ContainerConfig(null, null,
                        Map.of("flex-weight", "1", "layout-mode", "top-scrolling"),
                        List.of(
                            new ForeachConfig(null, "targets", "t", null,
                                new ContainerConfig(null, null,
                                    Map.of("anchor-height", "38", "layout-mode", "left",
                                           "margin-bottom", "3"),
                                    List.of(
                                        new ContainerConfig(null, null,
                                            Map.of("anchor-width", "90"),
                                            List.of(new TextConfig(null, "[{t.category}]",
                                                Map.of("font-size", "14", "color", "#888888")))
                                        ),
                                        new ButtonConfig("target-btn-{t.id}", "{t.display}", null, null, false,
                                            Map.of("flex-weight", "1"),
                                            List.of(new ButtonConfig.CommandAction(
                                                "/dq editor settarget {t.id}")))
                                    )
                                )
                            )
                        )
                    ),

                    new SpacerConfig(null, 6, null),
                    // Navigation row
                    new ContainerConfig(null, null,
                        Map.of("anchor-height", "40", "layout-mode", "left"),
                        List.of(
                            new ButtonConfig("prev-btn", "◄ Prev", null, null, false,
                                Map.of("anchor-width", "90"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_prev_page"))),
                            new ButtonConfig("custom-btn", "Custom ID…", null, null, false,
                                Map.of("flex-weight", "1", "margin-left", "6", "margin-right", "6"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_custom_target"))),
                            new ButtonConfig("next-btn", "Next ►", null, null, false,
                                Map.of("anchor-width", "90"),
                                List.of(new ButtonConfig.CallbackAction("dogequests:editor_next_page")))
                        )
                    ),
                    new SpacerConfig(null, 4, null),
                    new ButtonConfig("cancel-btn", "Cancel", null, null, true,
                        Map.of("anchor-height", "36"),
                        List.of(new ButtonConfig.CallbackAction("dogequests:editor_back_quest")))
                )
            )
        );
    }

    // ── GUI helper constructors ───────────────────────────────────────────────

    /** One editable field row: [Label] [Value text] [Edit button] */
    private static ContainerConfig fieldRow(String label, String valueExpr,
                                            String valueColor, String editCmd) {
        return new ContainerConfig(null, null,
            Map.of("anchor-height", "34", "layout-mode", "left", "margin-bottom", "4"),
            List.of(
                new TextConfig(null, label,
                    Map.of("font-size", "17", "color", "#AAAAAA", "anchor-width", "120")),
                new TextConfig(null, valueExpr,
                    Map.of("font-size", "17", "color", valueColor, "flex-weight", "1")),
                new ButtonConfig("edit-btn", "Edit", null, null, false,
                    Map.of("anchor-width", "65"),
                    List.of(new ButtonConfig.CommandAction(editCmd)))
            )
        );
    }

    /** Action-type button for the action picker. */
    private static ButtonConfig actionBtn(String label, String actionName) {
        return new ButtonConfig("action-" + actionName.toLowerCase(), label,
            null, null, false,
            Map.of("flex-weight", "1", "margin-right", "6"),
            List.of(new ButtonConfig.CommandAction("/dq editor setaction " + actionName)));
    }

    // ── Utilities ─────────────────────────────────────────────────────────────

    private static String str(Map<?, ?> m, String key, String def) {
        Object v = m.get(key);
        return (v instanceof String s && !s.isBlank()) ? s : def;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String toTitleCase(String snake) {
        String[] parts = snake.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!p.isEmpty()) sb.append(Character.toUpperCase(p.charAt(0)))
                               .append(p.substring(1)).append(' ');
        }
        return sb.toString().trim();
    }
}
