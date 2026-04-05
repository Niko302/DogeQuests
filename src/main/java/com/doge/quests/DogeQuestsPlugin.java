package com.doge.quests;

import com.doge.quests.command.DogeQuestsCommand;
import com.doge.quests.command.QuestCommand;
import com.doge.quests.gui.QuestGuiManager;
import com.doge.quests.config.QuestConfigLoader;
import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.listener.BreakBlockListener;
import com.doge.quests.listener.CraftListener;
import com.doge.quests.listener.PlaceBlockListener;
import com.doge.quests.model.Quest;
import com.doge.quests.npc.NpcBindManager;
import com.doge.quests.npc.NpcInteractionHandler;
import com.doge.quests.npc.NpcLinkStore;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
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
    private QuestAcceptStore acceptStore;
    private QuestGuiManager guiManager;
    private ActionDispatcher dispatcher;
    private NpcBindManager npcBindManager;
    private NpcLinkStore npcLinkStore;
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

        quests = new QuestConfigLoader(this.getDataDirectory()).loadAll();

        progressTracker = new ProgressTracker(this.getDataDirectory());
        progressTracker.load();

        acceptStore = new QuestAcceptStore(this.getDataDirectory());
        acceptStore.load();

        npcLinkStore = new NpcLinkStore(this.getDataDirectory());
        npcLinkStore.load();

        npcBindManager = new NpcBindManager();
        dispatcher = new ActionDispatcher(quests, progressTracker, acceptStore);

        this.getLogger().at(Level.INFO).log("DogeQuests: Loaded " + quests.size() + " quest(s).");
    }

    @Override
    protected void start() {
        // Block action listeners
        this.getEntityStoreRegistry().registerSystem(new BreakBlockListener(dispatcher));
        this.getEntityStoreRegistry().registerSystem(new PlaceBlockListener(dispatcher));
        // KillListener: pending Hytale kill event API — see KillListener.java for TODO

        // Player-level events
        this.getEventRegistry().registerGlobal(PlayerCraftEvent.class, new CraftListener(dispatcher));

        // GUI integration (no-op if DogeGui not installed)
        guiManager = new QuestGuiManager(quests, progressTracker, acceptStore);

        // NPC interaction via HyCitizens (no-op if HyCitizens not installed)
        new NpcInteractionHandler(npcBindManager, npcLinkStore, progressTracker, acceptStore, guiManager, quests);

        // Commands
        this.getCommandRegistry().registerCommand(
            new DogeQuestsCommand(quests, progressTracker, acceptStore, npcBindManager, npcLinkStore));
        this.getCommandRegistry().registerCommand(
            new QuestCommand(quests, progressTracker, acceptStore, guiManager));

        this.getLogger().at(Level.INFO).log("DogeQuests started!");
    }

    @Override
    protected void shutdown() {
        progressTracker.save();
        acceptStore.save();
        npcLinkStore.save();
        this.getLogger().at(Level.INFO).log("DogeQuests: Progress saved. Shutting down.");
    }
}
