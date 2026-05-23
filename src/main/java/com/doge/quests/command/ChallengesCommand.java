package com.doge.quests.command;

import com.doge.quests.gui.native_.QuestNativeGuiManager;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;

public class ChallengesCommand extends AbstractPlayerCommand {

    private final QuestNativeGuiManager guiManager;

    public ChallengesCommand(QuestNativeGuiManager guiManager) {
        super("challenges", "Open the Challenges page");
        this.guiManager = guiManager;
        this.setAllowsExtraArguments(true);
        this.requirePermission("dogequests.open");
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
        if (!guiManager.isAvailable()) return;
        String input = context.getInputString().trim();
        String[] args = input.split("\\s+");
        String catId = args.length >= 2 ? args[1] : null;
        guiManager.openChallengesGui(playerRef, store, catId);
    }
}
