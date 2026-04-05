package com.doge.quests;

import com.doge.quests.command.DogeQuestsCommand;
import com.doge.quests.config.QuestConfigLoader;
import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.listener.BreakBlockListener;
import com.doge.quests.listener.CraftListener;
import com.doge.quests.listener.KillListener;
import com.doge.quests.listener.PlaceBlockListener;
import com.doge.quests.model.Quest;
import com.doge.quests.progress.ProgressTracker;
import com.hypixel.hytale.server.core.event.events.player.PlayerCraftEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.logging.Level;

public class DogeQuestsPlugin extends JavaPlugin {

    private ProgressTracker progressTracker;
    private ActionDispatcher dispatcher;
    private List<Quest> quests;

    public DogeQuestsPlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        try {
            Files.createDirectories(this.getDataDirectory());
        } catch (IOException e) {
            this.getLogger().at(Level.SEVERE).log("DogeQuests: Failed to create data directory: " + e.getMessage());
        }

        QuestConfigLoader loader = new QuestConfigLoader(this.getDataDirectory());
        quests = loader.loadAll();

        progressTracker = new ProgressTracker(this.getDataDirectory());
        progressTracker.load();

        dispatcher = new ActionDispatcher(quests, progressTracker);

        this.getLogger().at(Level.INFO).log("DogeQuests: Loaded " + quests.size() + " quest(s).");
    }

    @Override
    protected void start() {
        // ECS event listeners (block break / place / kill) — fire per entity
        this.getEntityStoreRegistry().registerSystem(new BreakBlockListener(dispatcher));
        this.getEntityStoreRegistry().registerSystem(new PlaceBlockListener(dispatcher));
        this.getEntityStoreRegistry().registerSystem(new KillListener(dispatcher));

        // Player-level events — registered globally
        this.getEventRegistry().registerGlobal(PlayerCraftEvent.class, new CraftListener(dispatcher));

        // Commands
        this.getCommandRegistry().registerCommand(new DogeQuestsCommand(quests, progressTracker));

        this.getLogger().at(Level.INFO).log("DogeQuests started!");
    }

    @Override
    protected void shutdown() {
        progressTracker.save();
        this.getLogger().at(Level.INFO).log("DogeQuests: Progress saved. Shutting down.");
    }
}
