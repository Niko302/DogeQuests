package com.doge.quests.command;

import com.doge.quests.DogeQuestsPlugin;
import com.doge.quests.editor.QuestEditorManager;
import com.doge.quests.editor.QuestEditorSession;
import com.doge.quests.challenge.ChallengeCategory;
import com.doge.quests.challenge.ChallengeProgressStore;
import com.doge.quests.model.QuestAction;
import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestType;
import com.doge.quests.npc.NpcBindManager;
import com.doge.quests.npc.NpcLinkStore;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.NameMatching;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.permissions.PermissionsModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * /dogequests — root command
 *
 * <p>Subcommands:
 * <ul>
 *   <li>{@code /dogequests progress}            — show your quest progress</li>
 *   <li>{@code /dogequests link <questId>}       — start NPC link session (admin)</li>
 *   <li>{@code /dogequests unlink <questId>}     — remove all NPC links for a quest (admin)</li>
 *   <li>{@code /dogequests links}                — list all current NPC links (admin)</li>
 * </ul>
 */
public class DogeQuestsCommand extends AbstractPlayerCommand {

    private final List<Quest> quests;
    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;
    private final NpcBindManager bindManager;
    private final NpcLinkStore linkStore;
    private final DogeQuestsPlugin plugin;
    private final QuestEditorManager editorManager;
    private final List<ChallengeCategory> challengeCategories;
    private final ChallengeProgressStore challengeProgressStore;

    public DogeQuestsCommand(List<Quest> quests, ProgressTracker progressTracker,
                             QuestAcceptStore acceptStore,
                             NpcBindManager bindManager, NpcLinkStore linkStore,
                             DogeQuestsPlugin plugin,
                             QuestEditorManager editorManager,
                             List<ChallengeCategory> challengeCategories,
                             ChallengeProgressStore challengeProgressStore) {
        super("dogequests", "DogeQuests commands");
        this.quests = quests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.bindManager = bindManager;
        this.linkStore = linkStore;
        this.plugin = plugin;
        this.editorManager = editorManager;
        this.challengeCategories = challengeCategories;
        this.challengeProgressStore = challengeProgressStore;
        this.setAllowsExtraArguments(true);
        this.addAliases("dq", "bq");
    }

    @Override
    protected boolean canGeneratePermission() {
        return false;
    }

    @Override
    protected void execute(@Nonnull CommandContext context,
                           @Nonnull Store<EntityStore> store,
                           @Nonnull Ref<EntityStore> ref,
                           @Nonnull PlayerRef playerRef,
                           @Nonnull World world) {

        // getInputString() returns the full input including the command name as args[0]
        // e.g. "/dq link stone_master" → args[0]="dq", args[1]="link", args[2]="stone_master"
        String input = context.getInputString().trim();
        String[] args = input.split("\\s+");

        if (args.length < 2) {
            sendHelp(playerRef);
            return;
        }

        switch (args[1].toLowerCase()) {
            case "progress"     -> handleProgress(playerRef, store, ref);
            case "link"         -> handleLink(playerRef, store, ref, args);
            case "unlink"       -> handleUnlink(playerRef, store, ref, args);
            case "links"        -> handleLinks(playerRef, store, ref);
            case "resetplayer"     -> handleResetPlayer(playerRef, store, ref, args);
            case "resetchallenge"  -> handleResetChallenge(playerRef, store, ref, args);
            case "reload"          -> handleReload(playerRef, store, ref);
            case "bypass"       -> handleBypass(playerRef, store, ref);
            // ── Quest editor ──────────────────────────────────────────────────
            case "editor",
                 "create"       -> handleEditor(playerRef, store, ref, world, args);
            default             -> sendHelp(playerRef);
        }
    }

    // ── /dogequests progress ──────────────────────────────────────────────────

    private void handleProgress(PlayerRef playerRef,
                                Store<EntityStore> store,
                                Ref<EntityStore> ref) {
        UUID playerUUID = playerRef.getUuid();
        playerRef.sendMessage(Message.raw("=== Quest Progress ===").color(new Color(0xFFAA00)));

        for (Quest quest : quests) {
            playerRef.sendMessage(Message.raw("[" + quest.getId() + "] (" + quest.getType() + ")").color(new Color(0xFFAA00)));

            for (QuestObjective obj : quest.getObjectives()) {
                int current = quest.getType() == QuestType.GLOBAL
                    ? progressTracker.getGlobalProgress(quest.getId(), obj.getId())
                    : progressTracker.getIndividualProgress(playerUUID, quest.getId(), obj.getId());

                boolean done = current >= obj.getAmount();
                playerRef.sendMessage(
                    Message.raw("  - " + obj.getDescription() + ": " + current + " / " + obj.getAmount())
                           .color(done ? Color.GREEN : Color.GRAY));
            }

            if (quest.getType() == QuestType.GLOBAL) {
                int contribution = progressTracker.getParticipation(quest.getId(), playerUUID);
                playerRef.sendMessage(
                    Message.raw("  Your contribution: " + contribution + " / " + quest.getParticipationMin() + " required")
                           .color(Color.LIGHT_GRAY));
            }

            boolean complete = progressTracker.isQuestComplete(quest, playerUUID);
            boolean claimed  = progressTracker.hasClaimedReward(quest.getId(), playerUUID);

            if (complete && !claimed) {
                playerRef.sendMessage(Message.raw("  *** COMPLETE — find the linked NPC to claim your reward! ***").color(Color.GREEN));
            } else if (claimed) {
                playerRef.sendMessage(Message.raw("  [Reward claimed]").color(Color.GREEN));
            }
        }
    }

    // ── /dogequests link <questId> ────────────────────────────────────────────

    private void handleLink(PlayerRef playerRef,
                            Store<EntityStore> store,
                            Ref<EntityStore> ref,
                            String[] args) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || PermissionsModule.get() == null || !PermissionsModule.get().hasPermission(playerRef.getUuid(), "dogequests.admin")) {
            playerRef.sendMessage(Message.raw("You don't have permission to use this command.").color(Color.RED));
            return;
        }

        if (args.length < 3) {
            playerRef.sendMessage(Message.raw("Usage: /dogequests link <questId>").color(Color.RED));
            return;
        }

        String questId = args[2];
        Quest quest = quests.stream().filter(q -> q.getId().equals(questId)).findFirst().orElse(null);
        if (quest == null) {
            playerRef.sendMessage(Message.raw("Unknown quest: \"" + questId + "\"").color(Color.RED));
            listQuestIds(playerRef);
            return;
        }

        bindManager.startBinding(playerRef, quest);
    }

    // ── /dogequests unlink <questId> ──────────────────────────────────────────

    private void handleUnlink(PlayerRef playerRef,
                              Store<EntityStore> store,
                              Ref<EntityStore> ref,
                              String[] args) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || PermissionsModule.get() == null || !PermissionsModule.get().hasPermission(playerRef.getUuid(), "dogequests.admin")) {
            playerRef.sendMessage(Message.raw("You don't have permission to use this command.").color(Color.RED));
            return;
        }

        if (args.length < 3) {
            playerRef.sendMessage(Message.raw("Usage: /dogequests unlink <questId>").color(Color.RED));
            return;
        }

        String questId = args[2];
        linkStore.unlinkAllForQuest(questId);
        playerRef.sendMessage(Message.raw("Removed all NPC links for quest \"" + questId + "\".").color(Color.GREEN));
    }

    // ── /dogequests links ─────────────────────────────────────────────────────

    private void handleLinks(PlayerRef playerRef,
                             Store<EntityStore> store,
                             Ref<EntityStore> ref) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || PermissionsModule.get() == null || !PermissionsModule.get().hasPermission(playerRef.getUuid(), "dogequests.admin")) {
            playerRef.sendMessage(Message.raw("You don't have permission to use this command.").color(Color.RED));
            return;
        }

        Map<String, String> all = linkStore.getAll();
        if (all.isEmpty()) {
            playerRef.sendMessage(Message.raw("No NPCs are currently linked to any quest."));
            return;
        }

        StringBuilder sb = new StringBuilder("=== NPC Links ===\n");
        all.forEach((citizenId, questId) ->
            sb.append("  ").append(citizenId).append(" → ").append(questId).append("\n"));
        playerRef.sendMessage(Message.raw(sb.toString()));
    }

    // ── /bq resetplayer <player> <questId|all> ────────────────────────────────

    private void handleResetPlayer(PlayerRef playerRef,
                                   Store<EntityStore> store,
                                   Ref<EntityStore> ref,
                                   String[] args) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || PermissionsModule.get() == null || !PermissionsModule.get().hasPermission(playerRef.getUuid(), "dogequests.admin")) {
            playerRef.sendMessage(Message.raw("You don't have permission to use this command.").color(Color.RED));
            return;
        }

        if (args.length < 4) {
            playerRef.sendMessage(Message.raw("Usage: /bq resetplayer <player> <questId|all>").color(Color.RED));
            return;
        }

        String targetName = args[2];
        String questArg   = args[3];

        // Resolve target player (must be online)
        PlayerRef target = Universe.get().getPlayerByUsername(targetName, NameMatching.EXACT_IGNORE_CASE);
        if (target == null) {
            playerRef.sendMessage(Message.raw("Player \"" + targetName + "\" is not online.").color(Color.RED));
            return;
        }
        UUID targetUUID = target.getUuid();

        if (questArg.equalsIgnoreCase("all")) {
            progressTracker.resetPlayerAll(targetUUID);
            acceptStore.resetPlayerAll(targetUUID);
            playerRef.sendMessage(
                Message.raw("Reset all quest progress for " + targetName + ".").color(Color.GREEN));
            target.sendMessage(
                Message.raw("Your quest progress has been reset by an admin.").color(Color.GRAY));
        } else {
            Quest quest = quests.stream()
                .filter(q -> q.getId().equalsIgnoreCase(questArg))
                .findFirst()
                .orElse(null);
            if (quest == null) {
                playerRef.sendMessage(Message.raw("Unknown quest: \"" + questArg + "\"").color(Color.RED));
                listQuestIds(playerRef);
                return;
            }
            progressTracker.resetPlayer(targetUUID, quest.getId());
            acceptStore.resetPlayer(targetUUID, quest.getId());
            playerRef.sendMessage(
                Message.raw("Reset quest \"" + quest.getId() + "\" for " + targetName + ".").color(Color.GREEN));
            target.sendMessage(
                Message.raw("Your progress for quest \"" + quest.getDisplayName() + "\" has been reset by an admin.").color(Color.GRAY));
        }
    }

    // ── /bq resetchallenge <player> <challengeId|all> ─────────────────────────

    private void handleResetChallenge(PlayerRef playerRef,
                                      Store<EntityStore> store,
                                      Ref<EntityStore> ref,
                                      String[] args) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || PermissionsModule.get() == null || !PermissionsModule.get().hasPermission(playerRef.getUuid(), "dogequests.admin")) {
            playerRef.sendMessage(Message.raw("You don't have permission to use this command.").color(Color.RED));
            return;
        }

        if (args.length < 4) {
            playerRef.sendMessage(Message.raw("Usage: /bq resetchallenge <player> <challengeId|all>").color(Color.RED));
            return;
        }

        String targetName = args[2];
        String chalArg    = args[3];

        PlayerRef target = Universe.get().getPlayerByUsername(targetName, NameMatching.EXACT_IGNORE_CASE);
        if (target == null) {
            playerRef.sendMessage(Message.raw("Player \"" + targetName + "\" is not online.").color(Color.RED));
            return;
        }
        UUID targetUUID = target.getUuid();

        if (chalArg.equalsIgnoreCase("all")) {
            challengeProgressStore.resetPlayerAll(targetUUID);
            playerRef.sendMessage(
                Message.raw("Reset all challenge progress for " + targetName + ".").color(Color.GREEN));
            target.sendMessage(
                Message.raw("Your challenge progress has been reset by an admin.").color(Color.GRAY));
        } else {
            String matchedId = challengeCategories.stream()
                .flatMap(c -> c.getChallenges().stream())
                .map(c -> c.getId())
                .filter(id -> id.equalsIgnoreCase(chalArg))
                .findFirst().orElse(null);
            if (matchedId == null) {
                playerRef.sendMessage(Message.raw("Unknown challenge: \"" + chalArg + "\"").color(Color.RED));
                return;
            }
            challengeProgressStore.resetPlayer(targetUUID, matchedId);
            playerRef.sendMessage(
                Message.raw("Reset challenge \"" + matchedId + "\" for " + targetName + ".").color(Color.GREEN));
            target.sendMessage(
                Message.raw("Your progress for challenge \"" + matchedId + "\" has been reset by an admin.").color(Color.GRAY));
        }
    }

    // ── /dogequests reload ────────────────────────────────────────────────────

    private void handleReload(PlayerRef playerRef,
                              Store<EntityStore> store,
                              Ref<EntityStore> ref) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || PermissionsModule.get() == null || !PermissionsModule.get().hasPermission(playerRef.getUuid(), "dogequests.admin")) {
            playerRef.sendMessage(Message.raw("You don't have permission to use this command.").color(Color.RED));
            return;
        }
        plugin.reload(playerRef);
    }

    // ── /dq bypass ────────────────────────────────────────────────────────────

    private void handleBypass(PlayerRef playerRef,
                              Store<EntityStore> store,
                              Ref<EntityStore> ref) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || PermissionsModule.get() == null || !PermissionsModule.get().hasPermission(playerRef.getUuid(), "dogequests.admin")) {
            playerRef.sendMessage(Message.raw("You don't have permission to use this command.").color(Color.RED));
            return;
        }
        if (plugin.getDispatcher() == null) return;
        boolean now = plugin.getDispatcher().toggleBypass(playerRef.getUuid());
        if (now) {
            playerRef.sendMessage(Message.raw("Anti-abuse bypass ENABLED — player-placed blocks will still count (you will be notified).").color(new Color(0xFFAA00)));
        } else {
            playerRef.sendMessage(Message.raw("Anti-abuse bypass DISABLED — player-placed blocks will not count.").color(Color.GREEN));
        }
    }

    // ── /dq editor (quest editor GUI) ────────────────────────────────────────

    private void handleEditor(PlayerRef playerRef,
                              Store<EntityStore> store,
                              Ref<EntityStore> ref,
                              World world,
                              String[] args) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || PermissionsModule.get() == null || !PermissionsModule.get().hasPermission(playerRef.getUuid(), "dogequests.admin")) {
            playerRef.sendMessage(Message.raw("You need dogequests.admin to use the editor.").color(Color.RED));
            return;
        }

        if (editorManager == null) {
            playerRef.sendMessage(Message.raw("Quest editor is not available.").color(Color.RED));
            return;
        }

        // Update session context so chat-input handler can reopen GUIs
        QuestEditorSession session = editorManager.getOrCreateSession(playerRef.getUuid());
        session.updateContext(store, ref, playerRef, world);

        // args[0] = "dq"/"dogequests", args[1] = "editor"/"create", args[2+] = sub-subcommand
        String sub = args.length >= 3 ? args[2].toLowerCase() : "";

        switch (sub) {
            // ── Open screens ─────────────────────────────────────────────────
            case "" -> editorManager.openHome(playerRef, store, ref, world);

            case "file" -> {
                if (args.length < 4) { editorManager.openHome(playerRef, store, ref, world); return; }
                editorManager.openFile(playerRef, store, ref, world, args[3]);
            }

            case "quest" -> {
                // /dq editor quest <fileId> <questIdx>   (questIdx = -1 for new)
                if (args.length < 5) { editorManager.openHome(playerRef, store, ref, world); return; }
                int idx;
                try { idx = Integer.parseInt(args[4]); } catch (NumberFormatException e) { idx = -1; }
                editorManager.openQuest(playerRef, store, ref, world, args[3], idx);
            }

            // ── New file ──────────────────────────────────────────────────────
            case "newfile" -> {
                session.awaitingChatInput = "new_file_id";
                playerRef.sendMessage(Message.raw(
                    "Type the new file ID in chat (e.g. blacksmith):").color(new java.awt.Color(0xFFAA00)));
            }

            // ── Field editing (triggers chat input) ───────────────────────────
            case "editfield" -> {
                if (args.length < 4) return;
                String field = args[3];
                String prompt = switch (field) {
                    case "q_name"      -> "Type the new quest name:";
                    case "q_color"     -> "Type the new hex color (e.g. #FF5500 or FF5500):";
                    case "q_desc"      -> "Type the new description:";
                    case "q_part_min"  -> "Type the participation minimum (number):";
                    case "npc_name"    -> "Type the new NPC name:";
                    default            -> "Type the new value:";
                };
                session.awaitingChatInput = field;
                playerRef.sendMessage(Message.raw(prompt).color(new java.awt.Color(0xFFAA00)));
            }

            // ── Add objective flow ────────────────────────────────────────────
            case "addobj" ->
                editorManager.openObjActionPicker(playerRef, store, ref, world);

            case "setaction" -> {
                if (args.length < 4) return;
                QuestAction action;
                try { action = QuestAction.fromString(args[3]); }
                catch (Exception e) {
                    playerRef.sendMessage(Message.raw("Unknown action: " + args[3]).color(Color.RED));
                    return;
                }
                if (session.pendingObjective == null) session.pendingObjective = new com.doge.quests.editor.ObjectiveDraft();
                session.pendingObjective.action = action;
                editorManager.openTargetPicker(playerRef, store, ref, world, action, 0);
            }

            case "settarget" -> {
                if (args.length < 4) return;
                String target = args[3];
                if (session.pendingObjective == null) session.pendingObjective = new com.doge.quests.editor.ObjectiveDraft();
                session.pendingObjective.target = target;
                session.awaitingChatInput = "obj_amount";
                playerRef.sendMessage(Message.raw(
                    "Selected: " + target + "  —  type the amount in chat (e.g. 30):")
                    .color(new java.awt.Color(0xFFAA00)));
            }

            // ── Remove objective/reward ───────────────────────────────────────
            case "removeobj" -> {
                if (args.length < 4) return;
                try {
                    int idx = Integer.parseInt(args[3]);
                    com.doge.quests.editor.QuestDraft q = session.getCurrentQuest();
                    if (q != null && idx >= 0 && idx < q.objectives.size()) {
                        q.objectives.remove(idx);
                    }
                } catch (NumberFormatException ignored) {}
                editorManager.refreshQuestGui(session);
            }

            case "removereward" -> {
                if (args.length < 4) return;
                try {
                    int idx = Integer.parseInt(args[3]);
                    com.doge.quests.editor.QuestDraft q = session.getCurrentQuest();
                    if (q != null && idx >= 0 && idx < q.rewards.size()) {
                        q.rewards.remove(idx);
                    }
                } catch (NumberFormatException ignored) {}
                editorManager.refreshQuestGui(session);
            }

            case "removequest" -> {
                if (args.length < 4) return;
                try {
                    int idx = Integer.parseInt(args[3]);
                    com.doge.quests.editor.FileDraft fd = session.getCurrentFile();
                    if (fd != null && idx >= 0 && idx < fd.quests.size()) {
                        fd.quests.remove(idx);
                        // If current quest index is now invalid, reset it
                        if (session.currentQuestIdx >= fd.quests.size()) {
                            session.currentQuestIdx = -1;
                        }
                        playerRef.sendMessage(Message.raw("Quest variant removed.").color(Color.GREEN));
                    }
                } catch (NumberFormatException ignored) {}
                editorManager.openFile(playerRef, store, ref, world, session.currentFileId);
            }

            // ── Add reward (chat flow) ────────────────────────────────────────
            case "addreward" -> {
                session.pendingReward = null;
                session.awaitingChatInput = "reward_cmd";
                playerRef.sendMessage(Message.raw(
                    "Type the reward command in chat (use %player% for player name, e.g.  eco give 500 %player%):")
                    .color(new java.awt.Color(0xFFAA00)));
            }

            // ── Save current file ─────────────────────────────────────────────
            case "savefile" -> editorManager.saveCurrentFile(session);

            default -> editorManager.openHome(playerRef, store, ref, world);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void sendHelp(PlayerRef playerRef) {
        playerRef.sendMessage(Message.raw(
            "=== DogeQuests ===\n" +
            "  /dq progress                        — show your quest progress\n" +
            "  /dq editor                          — open quest editor GUI [admin]\n" +
            "  /dq link <questId>                  — link an NPC to a quest [admin]\n" +
            "  /dq unlink <questId>                — remove NPC links for a quest [admin]\n" +
            "  /dq links                           — list all NPC links [admin]\n" +
            "  /dq reload                          — reload config and quest files [admin]\n" +
            "  /dq bypass                          — toggle anti-abuse bypass for yourself [admin]\n" +
            "  /bq resetplayer <player> <questId>       — reset a player's quest [admin]\n" +
            "  /bq resetplayer <player> all             — reset all quests for a player [admin]\n" +
            "  /bq resetchallenge <player> <challengeId> — reset a player's challenge [admin]\n" +
            "  /bq resetchallenge <player> all          — reset all challenges for a player [admin]"
        ));
    }

    private void listQuestIds(PlayerRef playerRef) {
        if (quests.isEmpty()) {
            playerRef.sendMessage(Message.raw("No quests loaded.").color(Color.RED));
            return;
        }
        StringBuilder sb = new StringBuilder("Available quest IDs:\n");
        quests.forEach(q -> sb.append("  - ").append(q.getId()).append("\n"));
        playerRef.sendMessage(Message.raw(sb.toString()));
    }
}
