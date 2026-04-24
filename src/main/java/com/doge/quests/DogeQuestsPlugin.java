package com.doge.quests;

import com.doge.quests.challenge.ChallengeCategory;
import com.doge.quests.hud.QuestProgressHudManager;
import com.doge.quests.challenge.ChallengeConfigLoader;
import com.doge.quests.challenge.ChallengeDispatcher;
import com.doge.quests.challenge.ChallengeProgressStore;
import com.doge.quests.challenge.ChallengeTokenStore;
import com.doge.quests.command.ChallengeTokenCommand;
import com.doge.quests.command.ChallengesCommand;
import com.doge.quests.command.DogeQuestsCommand;
import com.doge.quests.command.QuestCommand;
import com.doge.quests.config.QuestConfigLoader;
import com.doge.quests.dispatcher.ActionDispatcher;
import com.doge.quests.editor.QuestEditorManager;
import com.doge.quests.gui.native_.QuestNativeGuiManager;
import com.doge.quests.leaderboard.LeaderboardManager;
import com.doge.quests.listener.BreakBlockListener;
import com.doge.quests.listener.ExploreListener;
import com.doge.quests.listener.HarvestListener;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.doge.quests.listener.KillListener;
import com.doge.quests.listener.PlaceBlockListener;
import com.doge.quests.listener.WalkSwimListener;
import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestReward;
import com.doge.quests.npc.NpcBindManager;
import com.doge.quests.npc.NpcInteractionHandler;
import com.doge.quests.npc.NpcLinkStore;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.doge.quests.rotation.QuestRotationGroup;
import com.doge.quests.rotation.QuestRotationManager;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.event.events.player.PlayerChatEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerConnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.awt.Color;
import org.yaml.snakeyaml.Yaml;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.util.UUID;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public class DogeQuestsPlugin extends JavaPlugin {

    private static DogeQuestsPlugin INSTANCE;

    public static DogeQuestsPlugin getInstance() {
        return INSTANCE;
    }

    private ProgressTracker progressTracker;
    private QuestAcceptStore acceptStore;
    private QuestProgressHudManager hudManager;
    private WalkSwimListener walkSwimListener;
    private ExploreListener  exploreListener;
    private QuestNativeGuiManager guiManager;
    private QuestEditorManager editorManager;
    private ActionDispatcher dispatcher;
    private ChallengeDispatcher challengeDispatcher;
    private ChallengeProgressStore challengeProgressStore;
    private ChallengeTokenStore challengeTokenStore;
    private ChallengeConfigLoader challengeConfigLoader;
    private List<ChallengeCategory> challengeCategories;
    private NpcBindManager npcBindManager;
    private NpcLinkStore npcLinkStore;
    private QuestRotationManager rotationManager;
    private LeaderboardManager leaderboardManager;
    private List<Quest> quests;
    private final List<QuestReward> monthlyTopRewards = new ArrayList<>();
    private int dailyHours  = 24;
    private int weeklyHours = 168;
    private ScheduledExecutorService autoSaveScheduler;

    public DogeQuestsPlugin(@Nonnull JavaPluginInit init) {
        super(init);
        INSTANCE = this;
    }

    @Override
    protected void setup() {
        try {
            Files.createDirectories(this.getDataDirectory());
        } catch (IOException e) {
            this.getLogger().at(Level.SEVERE).log("DogeQuests: Failed to create data directory: " + e.getMessage());
        }

        // ── Load config ───────────────────────────────────────────────────────
        copyDefaultConfig();
        try (InputStream in = Files.newInputStream(this.getDataDirectory().resolve("config.yml"))) {
            Map<String, Object> cfg = new Yaml().load(in);
            if (cfg != null) {
                Object d = cfg.get("daily-rotation-hours");
                Object w = cfg.get("weekly-rotation-hours");
                if (d instanceof Number n) dailyHours  = n.intValue();
                if (w instanceof Number n) weeklyHours = n.intValue();

                monthlyTopRewards.clear();
                monthlyTopRewards.addAll(parseMonthlyRewards(cfg));
            }
        } catch (IOException e) {
            this.getLogger().at(Level.WARNING).log("DogeQuests: Could not read config.yml, using defaults.");
        }

        this.getLogger().at(Level.INFO).log(
            "DogeQuests: Rotation — daily=" + dailyHours + "h, weekly=" + weeklyHours + "h");
        this.getLogger().at(Level.INFO).log(
            "DogeQuests: Monthly leaderboard rewards — " + monthlyTopRewards.size() + " place(s) configured.");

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

        quests = new CopyOnWriteArrayList<>(singles);

        // ── Rotation manager ──────────────────────────────────────────────────
        rotationManager = new QuestRotationManager(
            groups, dailyHours, weeklyHours,
            quests, progressTracker, acceptStore,
            this.getDataDirectory());
        rotationManager.init();

        this.getLogger().at(Level.INFO).log("DogeQuests: Loaded " + quests.size() + " active quest(s).");

        // ── Dispatcher ────────────────────────────────────────────────────────
        npcBindManager = new NpcBindManager();
        dispatcher = new ActionDispatcher(quests, progressTracker, acceptStore);
        rotationManager.setDispatcher(dispatcher);

        // ── Challenge definitions & progress ──────────────────────────────────
        challengeConfigLoader = new ChallengeConfigLoader(this.getDataDirectory());
        challengeCategories   = new CopyOnWriteArrayList<>(challengeConfigLoader.loadCategories());

        challengeProgressStore = new ChallengeProgressStore(this.getDataDirectory());
        challengeProgressStore.load();

        challengeTokenStore = new ChallengeTokenStore(this.getDataDirectory());
        challengeTokenStore.load();

        challengeDispatcher = new ChallengeDispatcher(challengeCategories, challengeProgressStore);

        // ── Leaderboard manager ───────────────────────────────────────────────
        leaderboardManager = new LeaderboardManager(progressTracker, challengeProgressStore, monthlyTopRewards, this.getDataDirectory());
    }

    @Override
    protected void start() {
        // Quest progress HUD (optional — only if MultipleHUD is installed)
        if (QuestProgressHudManager.isAvailable()) {
            hudManager = new QuestProgressHudManager(quests, progressTracker, acceptStore, this.getDataDirectory());
            dispatcher.setHudManager(hudManager);
            acceptStore.setOnAcceptCallback(hudManager::refresh);
            progressTracker.setOnRewardClaimedCallback(hudManager::refresh);
        }

        // Block, kill, harvest, explore, and walk/swim action listeners
        this.getEntityStoreRegistry().registerSystem(new BreakBlockListener(dispatcher, challengeDispatcher, hudManager));
        this.getEntityStoreRegistry().registerSystem(new PlaceBlockListener(dispatcher, challengeDispatcher, hudManager));
        this.getEntityStoreRegistry().registerSystem(new KillListener(dispatcher, challengeDispatcher, hudManager));
        new HarvestListener(dispatcher, challengeDispatcher, hudManager).register();
        exploreListener = new ExploreListener(dispatcher, challengeDispatcher, hudManager);
        this.getEntityStoreRegistry().registerSystem(exploreListener);
        walkSwimListener = new WalkSwimListener(dispatcher, challengeDispatcher, hudManager);
        this.getEntityStoreRegistry().registerSystem(walkSwimListener);

        // Record player names on connect
        this.getEventRegistry().registerGlobal(PlayerConnectEvent.class,
            event -> leaderboardManager.onPlayerConnect(event.getPlayerRef()));

        // Show HUD once the player is fully in the world (Player component exists)
        if (hudManager != null) {
            final QuestProgressHudManager hm = hudManager;
            this.getEventRegistry().registerGlobal(PlayerReadyEvent.class, event -> {
                Player player = event.getPlayer();
                var entityRef = event.getPlayerRef();
                PlayerRef playerRef = entityRef.getStore().getComponent(entityRef, PlayerRef.getComponentType());
                if (player == null || playerRef == null) return;
                hm.ensureRegistered(player, playerRef);
                CompletableFuture.runAsync(() -> hm.refresh(playerRef.getUuid()));
            });
        }

        // Clean up HUD, walk/swim, and explore state when player disconnects
        final WalkSwimListener wsListener  = walkSwimListener;
        final ExploreListener  exListener  = exploreListener;
        this.getEventRegistry().registerGlobal(PlayerDisconnectEvent.class, event -> {
            UUID disconnected = event.getPlayerRef().getUuid();
            if (hudManager  != null) hudManager.removePlayer(disconnected);
            if (wsListener  != null) wsListener.removePlayer(disconnected);
            if (exListener  != null) exListener.removePlayer(disconnected);
        });

        // Leaderboard — checks monthly reset immediately, then daily
        leaderboardManager.init();

        // Auto-save progress every 5 minutes to protect against crashes
        autoSaveScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DogeQuests-AutoSave");
            t.setDaemon(true);
            return t;
        });
        autoSaveScheduler.scheduleWithFixedDelay(() -> {
            progressTracker.save();
            acceptStore.save();
            challengeProgressStore.save();
            challengeTokenStore.save();
        }, 5, 5, TimeUnit.MINUTES);

        // GUI integration (no-op if DogeGui not installed)
        guiManager = new QuestNativeGuiManager(
            quests, progressTracker, acceptStore, rotationManager, monthlyTopRewards,
            challengeCategories, challengeProgressStore, challengeTokenStore);

        // Quest editor GUI (no-op if DogeGui not installed)
        editorManager = new QuestEditorManager(this);

        // NPC interaction via HyCitizens (no-op if HyCitizens not installed)
        new NpcInteractionHandler(npcBindManager, npcLinkStore, progressTracker, acceptStore,
            guiManager, rotationManager, quests);

        // Chat event: capture editor chat-input mode (field editing, amounts, etc.)
        this.getEventRegistry().registerGlobal(PlayerChatEvent.class, event -> {
            if (event.getSender() == null) return;
            boolean consumed = editorManager.handleChatInput(
                event.getSender().getUuid(),
                event.getContent()
            );
            if (consumed) event.setCancelled(true);
        });

        // Commands
        this.getCommandRegistry().registerCommand(
            new DogeQuestsCommand(quests, progressTracker, acceptStore, npcBindManager, npcLinkStore, this, editorManager, challengeCategories, challengeProgressStore));
        this.getCommandRegistry().registerCommand(
            new QuestCommand(quests, progressTracker, acceptStore, guiManager, rotationManager, editorManager, hudManager));
        this.getCommandRegistry().registerCommand(
            new ChallengeTokenCommand(challengeTokenStore));
        this.getCommandRegistry().registerCommand(
            new ChallengesCommand(guiManager));

        this.getLogger().at(Level.INFO).log("DogeQuests started!");
    }

    @Override
    protected void shutdown() {
        if (autoSaveScheduler   != null) autoSaveScheduler.shutdownNow();
        if (rotationManager     != null) rotationManager.shutdown();
        if (leaderboardManager  != null) leaderboardManager.shutdown();
        progressTracker.save();
        acceptStore.save();
        npcLinkStore.save();
        if (challengeProgressStore != null) challengeProgressStore.save();
        if (challengeTokenStore    != null) challengeTokenStore.save();
        this.getLogger().at(Level.INFO).log("DogeQuests: Progress saved. Shutting down.");
    }

    // ── Reload ────────────────────────────────────────────────────────────────

    /**
     * Reloads config.yml and quest YAML files without restarting the server.
     * GUI accept screens for newly added quests will not be available until restart.
     */
    public QuestRotationManager getRotationManager() {
        return rotationManager;
    }

    public ActionDispatcher getDispatcher() {
        return dispatcher;
    }

    public void reload(PlayerRef requester) {
        this.getLogger().at(Level.INFO).log("DogeQuests: Reloading...");

        // Shutdown current managers and save state
        if (autoSaveScheduler  != null) autoSaveScheduler.shutdownNow();
        if (rotationManager    != null) rotationManager.shutdown();
        if (leaderboardManager != null) leaderboardManager.shutdown();
        progressTracker.save();
        acceptStore.save();
        if (challengeProgressStore != null) challengeProgressStore.save();
        if (challengeTokenStore    != null) challengeTokenStore.save();

        // Reload config
        dailyHours  = 24;
        weeklyHours = 168;
        monthlyTopRewards.clear();
        try (InputStream in = Files.newInputStream(this.getDataDirectory().resolve("config.yml"))) {
            Map<String, Object> cfg = new Yaml().load(in);
            if (cfg != null) {
                Object d = cfg.get("daily-rotation-hours");
                Object w = cfg.get("weekly-rotation-hours");
                if (d instanceof Number n) dailyHours  = n.intValue();
                if (w instanceof Number n) weeklyHours = n.intValue();
                monthlyTopRewards.addAll(parseMonthlyRewards(cfg));
            }
        } catch (IOException e) {
            this.getLogger().at(Level.WARNING).log("DogeQuests: Could not read config.yml during reload, using current values.");
        }

        // Reload quest definitions
        QuestConfigLoader loader = new QuestConfigLoader(this.getDataDirectory());
        List<QuestRotationGroup> groups = loader.loadGroups();
        List<Quest> singles = loader.loadSingles();
        quests.clear();
        quests.addAll(singles);

        // Recreate rotation manager
        rotationManager = new QuestRotationManager(
            groups, dailyHours, weeklyHours,
            quests, progressTracker, acceptStore,
            this.getDataDirectory());
        rotationManager.init();
        rotationManager.setDispatcher(dispatcher);
        dispatcher.rebuild(quests);

        // Recreate leaderboard manager (monthlyTopRewards list is the same reference — already updated)
        leaderboardManager = new LeaderboardManager(progressTracker, challengeProgressStore, monthlyTopRewards, this.getDataDirectory());
        leaderboardManager.init();

        // Restart auto-save scheduler
        autoSaveScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DogeQuests-AutoSave");
            t.setDaemon(true);
            return t;
        });
        autoSaveScheduler.scheduleWithFixedDelay(() -> {
            progressTracker.save();
            acceptStore.save();
            challengeProgressStore.save();
            challengeTokenStore.save();
        }, 5, 5, TimeUnit.MINUTES);

        // Clear target-picker block cache so next open rescans the asset map
        com.doge.quests.editor.HytaleTypes.clearCache();

        // Reload challenge categories and rebuild dispatcher index
        challengeCategories.clear();
        challengeCategories.addAll(challengeConfigLoader.loadCategories());
        if (challengeDispatcher != null) challengeDispatcher.rebuild(challengeCategories);

        // Update GUI manager references
        if (guiManager != null) {
            guiManager.setRotationManager(rotationManager);
            guiManager.setChallengeCategories(challengeCategories);
        }

        this.getLogger().at(Level.INFO).log("DogeQuests: Reload complete — "
            + quests.size() + " quest(s), daily=" + dailyHours + "h, weekly=" + weeklyHours + "h.");

        // Refresh HUDs for all online players so they reflect the new quest data
        if (hudManager != null) hudManager.refreshAll();

        if (requester != null) {
            requester.sendMessage(Message.raw("DogeQuests reloaded successfully.").color(Color.GREEN));
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private List<QuestReward> parseMonthlyRewards(Map<String, Object> cfg) {
        List<QuestReward> rewards = new ArrayList<>();
        Object mlSection = cfg.get("monthly-leaderboard");
        if (!(mlSection instanceof Map<?, ?> mlMap)) return rewards;
        Object topRewardsObj = mlMap.get("top-rewards");
        if (!(topRewardsObj instanceof List<?> rawList)) return rewards;
        for (Object entry : rawList) {
            if (entry instanceof Map<?, ?> map) {
                String command = (String) map.get("command");
                String display = (String) map.get("display");
                if (command != null) rewards.add(new QuestReward(command, display));
            }
        }
        return rewards;
    }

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
