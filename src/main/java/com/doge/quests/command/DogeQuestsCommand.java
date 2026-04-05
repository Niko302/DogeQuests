package com.doge.quests.command;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestType;
import com.doge.quests.progress.ProgressTracker;
import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.Message;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * /dogequests — root command
 *
 * <p>Subcommands:
 * <ul>
 *   <li>{@code /dogequests progress} — shows per-objective progress for all active quests</li>
 *   <li>{@code /dogequests reload}   — reloads quest configs (admin only)</li>
 * </ul>
 */
public class DogeQuestsCommand extends AbstractCommand {

    private final List<Quest> quests;
    private final ProgressTracker progressTracker;

    public DogeQuestsCommand(List<Quest> quests, ProgressTracker progressTracker) {
        super("dogequests", "DogeQuests main command");
        this.quests = quests;
        this.progressTracker = progressTracker;

        this.addSubCommand(new ProgressSubCommand());
    }

    @Override
    protected CompletableFuture<Void> execute(CommandContext context) {
        context.sendMessage(Message.raw("Usage: /dogequests progress"));
        return CompletableFuture.completedFuture(null);
    }

    // ── /dogequests progress ──────────────────────────────────────────────────

    private class ProgressSubCommand extends AbstractCommand {

        ProgressSubCommand() {
            super("progress", "Show your quest progress");
        }

        @Override
        protected CompletableFuture<Void> execute(CommandContext context) {
            if (!context.isPlayer()) {
                context.sendMessage(Message.raw("This command can only be used by players."));
                return CompletableFuture.completedFuture(null);
            }

            Player player = context.senderAs(Player.class);
            UUID playerUUID = player.getPlayerRef().getUuid();

            StringBuilder sb = new StringBuilder("=== Quest Progress ===\n");

            for (Quest quest : quests) {
                sb.append("\n[").append(quest.getId()).append("] (").append(quest.getType()).append(")\n");

                for (QuestObjective obj : quest.getObjectives()) {
                    int current = quest.getType() == QuestType.GLOBAL
                        ? progressTracker.getGlobalProgress(quest.getId(), obj.getId())
                        : progressTracker.getIndividualProgress(playerUUID, quest.getId(), obj.getId());

                    sb.append("  - ").append(obj.getDescription())
                      .append(": ").append(current).append(" / ").append(obj.getAmount())
                      .append("\n");
                }

                if (quest.getType() == QuestType.GLOBAL) {
                    int contribution = progressTracker.getParticipation(quest.getId(), playerUUID);
                    sb.append("  Your contribution: ").append(contribution)
                      .append(" / ").append(quest.getParticipationMin()).append(" required\n");
                }

                boolean complete = progressTracker.isQuestComplete(quest, playerUUID);
                boolean claimed = progressTracker.hasClaimedReward(quest.getId(), playerUUID);
                if (complete && !claimed) {
                    sb.append("  *** COMPLETE — speak to NPC '").append(quest.getNpcId()).append("' to claim your reward! ***\n");
                } else if (claimed) {
                    sb.append("  [Reward claimed]\n");
                }
            }

            context.sendMessage(Message.raw(sb.toString()));
            return CompletableFuture.completedFuture(null);
        }
    }

}
