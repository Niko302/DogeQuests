package com.doge.quests.command;

import com.doge.quests.DogeQuestsPlugin;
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

    public DogeQuestsCommand(List<Quest> quests, ProgressTracker progressTracker,
                             QuestAcceptStore acceptStore,
                             NpcBindManager bindManager, NpcLinkStore linkStore,
                             DogeQuestsPlugin plugin) {
        super("dogequests", "DogeQuests commands");
        this.quests = quests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.bindManager = bindManager;
        this.linkStore = linkStore;
        this.plugin = plugin;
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
            case "resetplayer"  -> handleResetPlayer(playerRef, store, ref, args);
            case "reload"       -> handleReload(playerRef, store, ref);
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
        if (player == null || !player.hasPermission("dogequests.admin")) {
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
        if (player == null || !player.hasPermission("dogequests.admin")) {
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
        if (player == null || !player.hasPermission("dogequests.admin")) {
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
        if (player == null || !player.hasPermission("dogequests.admin")) {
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

    // ── /dogequests reload ────────────────────────────────────────────────────

    private void handleReload(PlayerRef playerRef,
                              Store<EntityStore> store,
                              Ref<EntityStore> ref) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || !player.hasPermission("dogequests.admin")) {
            playerRef.sendMessage(Message.raw("You don't have permission to use this command.").color(Color.RED));
            return;
        }
        plugin.reload(playerRef);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void sendHelp(PlayerRef playerRef) {
        playerRef.sendMessage(Message.raw(
            "=== DogeQuests ===\n" +
            "  /dq progress                        — show your quest progress\n" +
            "  /dq link <questId>                  — link an NPC to a quest [admin]\n" +
            "  /dq unlink <questId>                — remove NPC links for a quest [admin]\n" +
            "  /dq links                           — list all NPC links [admin]\n" +
            "  /dq reload                          — reload config and quest files [admin]\n" +
            "  /bq resetplayer <player> <questId>  — reset a player's quest [admin]\n" +
            "  /bq resetplayer <player> all        — reset all quests for a player [admin]"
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
