package com.doge.quests;

import com.doge.quests.command.DogeQuestsCommand;
import com.doge.quests.command.QuestCommand;
import com.doge.quests.gui.QuestGuiManager;
import com.doge.quests.config.QuestConfigLoader;
import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.listener.BreakBlockListener;
import com.doge.quests.listener.CraftListener;
import com.doge.quests.listener.KillListener;
import com.doge.quests.listener.PlaceBlockListener;
import com.doge.quests.model.Quest;
import com.doge.quests.npc.NpcBindManager;
import com.doge.quests.npc.NpcInteractionHandler;
import com.doge.quests.npc.NpcLinkStore;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationGroup;
import com.doge.quests.rotation.QuestRotationManager;
import com.hypixel.hytale.server.core.event.events.player.PlayerCraftEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import org.yaml.snakeyaml.Yaml;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

public class DogeQuestsPlugin extends JavaPlugin {

    private ProgressTracker progressTracker;
    private QuestAcceptStore acceptStore;
    private QuestGuiManager guiManager;
    private ActionDispatcher dispatcher;
    private NpcBindManager npcBindManager;
    private NpcLinkStore npcLinkStore;
    private QuestRotationManager rotationManager;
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

        // ── Load rotation config ──────────────────────────────────────────────
        int dailyHours  = 24;
        int weeklyHours = 168;

        copyDefaultConfig();
        try (InputStream in = Files.newInputStream(this.getDataDirectory().resolve("config.yml"))) {
            Map<String, Object> cfg = new Yaml().load(in);
            if (cfg != null) {
                Object d = cfg.get("daily-rotation-hours");
                Object w = cfg.get("weekly-rotation-hours");
                if (d instanceof Number n) dailyHours  = n.intValue();
                if (w instanceof Number n) weeklyHours = n.intValue();
            }
        } catch (IOException e) {
            this.getLogger().at(Level.WARNING).log("DogeQuests: Could not read config.yml, using defaults.");
        }

        this.getLogger().at(Level.INFO).log(
            "DogeQuests: Rotation — daily=" + dailyHours + "h, weekly=" + weeklyHours + "h");

        // ── Load progress data ────────────────────────────────────────────────
        progressTracker = new ProgressTracker(this.getDataDirectory());
        progressTracker.load();

        acceptStore = new QuestAcceptStore(this.getDataDirectory());
        acceptStore.load();

        npcLinkStore = new NpcLinkStore(this.getDataDirectory());
        npcLinkStore.load();

        // ── Load quest definitions ────────────────────────────────────────────
        QuestConfigLoader loader = new QuestConfigLoader(this.getDataDirectory());
        List<QuestRotationGroup> groups = loader.loadGroups();
        List<Quest> singles = loader.loadSingles();

        // CopyOnWriteArrayList — safe for concurrent reads, rotation writes are rare
        quests = new CopyOnWriteArrayList<>(singles);

        // ── Rotation manager — appends active quest per group to quests list ──
        rotationManager = new QuestRotationManager(
            groups, dailyHours, weeklyHours,
            quests, progressTracker, acceptStore,
            this.getDataDirectory());
        rotationManager.init();

        this.getLogger().at(Level.INFO).log("DogeQuests: Loaded " + quests.size() + " active quest(s).");

        // ── Dispatcher (built after quests list is fully populated) ───────────
        npcBindManager = new NpcBindManager();
        dispatcher = new ActionDispatcher(quests, progressTracker, acceptStore);
        rotationManager.setDispatcher(dispatcher);
    }

    @Override
    protected void start() {
        // Block and kill action listeners
        this.getEntityStoreRegistry().registerSystem(new BreakBlockListener(dispatcher));
        this.getEntityStoreRegistry().registerSystem(new PlaceBlockListener(dispatcher));
        this.getEntityStoreRegistry().registerSystem(new KillListener(dispatcher));

        // Player-level events
        this.getEventRegistry().registerGlobal(PlayerCraftEvent.class, new CraftListener(dispatcher));

        // GUI integration (no-op if DogeGui not installed)
        guiManager = new QuestGuiManager(quests, progressTracker, acceptStore, rotationManager);

        // NPC interaction via HyCitizens (no-op if HyCitizens not installed)
        new NpcInteractionHandler(npcBindManager, npcLinkStore, progressTracker, acceptStore, guiManager, rotationManager, quests);

        // Commands
        this.getCommandRegistry().registerCommand(
            new DogeQuestsCommand(quests, progressTracker, acceptStore, npcBindManager, npcLinkStore));
        this.getCommandRegistry().registerCommand(
            new QuestCommand(quests, progressTracker, acceptStore, guiManager, rotationManager));

        this.getLogger().at(Level.INFO).log("DogeQuests started!");
    }

    @Override
    protected void shutdown() {
        if (rotationManager != null) rotationManager.shutdown();
        progressTracker.save();
        acceptStore.save();
        npcLinkStore.save();
        this.getLogger().at(Level.INFO).log("DogeQuests: Progress saved. Shutting down.");
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void copyDefaultConfig() {
        var configPath = this.getDataDirectory().resolve("config.yml");
        if (Files.exists(configPath)) return;
        try (InputStream in = getClass().getResourceAsStream("/config.yml")) {
            if (in != null) Files.copy(in, configPath);
        } catch (IOException e) {
            this.getLogger().at(Level.WARNING).log("DogeQuests: Could not copy default config.yml: " + e.getMessage());
        }
    }
}
