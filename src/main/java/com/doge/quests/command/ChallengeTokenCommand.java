package com.doge.quests.command;

import com.doge.quests.challenge.ChallengeTokenStore;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.NameMatching;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.awt.Color;

public class ChallengeTokenCommand extends AbstractPlayerCommand {

    private final ChallengeTokenStore tokenStore;

    public ChallengeTokenCommand(ChallengeTokenStore tokenStore) {
        super("challengetokens", "Challenge Token balance and management");
        this.tokenStore = tokenStore;
        this.setAllowsExtraArguments(true);
    }

    @Override
    protected boolean canGeneratePermission() {
        return false;
    }

    @Override
    protected void execute(@Nonnull CommandContext context,
                           @Nonnull Store<EntityStore> store,
                           @Nonnull Ref<EntityStore> ref,
                           @Nonnull PlayerRef sender,
                           @Nonnull World world) {
        String input = context.getInputString().trim();
        String[] args = input.split("\\s+");

        if (args.length < 2 || args[1].equalsIgnoreCase("balance")) {
            long bal = tokenStore.get(sender.getUuid());
            sender.sendMessage(Message.raw("Your Challenge Tokens: " + bal).color(new Color(0xFFAA00)));
            return;
        }

        if (args[1].equalsIgnoreCase("give") && args.length >= 4) {
            String targetName = args[2];
            long amount;
            try { amount = Long.parseLong(args[3]); }
            catch (NumberFormatException e) {
                sender.sendMessage(Message.raw("Invalid amount.").color(Color.RED));
                return;
            }
            PlayerRef target = findByName(targetName);
            if (target == null) {
                sender.sendMessage(Message.raw("Player not found: " + targetName).color(Color.RED));
                return;
            }
            tokenStore.give(target.getUuid(), amount);
            sender.sendMessage(Message.raw("Gave " + amount + " Challenge Tokens to " + targetName + ".").color(new Color(0x55FF55)));
            return;
        }

        if (args[1].equalsIgnoreCase("set") && args.length >= 4) {
            String targetName = args[2];
            long amount;
            try { amount = Long.parseLong(args[3]); }
            catch (NumberFormatException e) {
                sender.sendMessage(Message.raw("Invalid amount.").color(Color.RED));
                return;
            }
            PlayerRef target = findByName(targetName);
            if (target == null) {
                sender.sendMessage(Message.raw("Player not found: " + targetName).color(Color.RED));
                return;
            }
            tokenStore.set(target.getUuid(), amount);
            sender.sendMessage(Message.raw("Set " + targetName + "'s Challenge Tokens to " + amount + ".").color(new Color(0x55FF55)));
            return;
        }

        sender.sendMessage(Message.raw(
            "Usage: /challengetokens [balance | give <player> <amount> | set <player> <amount>]"
        ).color(Color.YELLOW));
    }

    private static PlayerRef findByName(String name) {
        return Universe.get().getPlayerByUsername(name, NameMatching.EXACT_IGNORE_CASE);
    }
}
