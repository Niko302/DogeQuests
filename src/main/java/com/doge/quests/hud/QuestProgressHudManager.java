package com.doge.quests.hud;

import com.doge.quests.model.Quest;
import com.doge.quests.model.QuestObjective;
import com.doge.quests.model.QuestType;
import com.doge.quests.progress.ProgressTracker;
import com.doge.quests.progress.QuestAcceptStore;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public class QuestProgressHudManager {

    public static final String HUD_ID = "DogeQuests_Progress";

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final List<Quest> quests;
    private final ProgressTracker progressTracker;
    private final QuestAcceptStore acceptStore;
    private final Path dataDir;

    private final Map<UUID, QuestProgressHud> huds = new ConcurrentHashMap<>();
    private final Map<UUID, Player> players = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerRef> playerRefs = new ConcurrentHashMap<>();
    private final Set<UUID> hiddenPlayers = ConcurrentHashMap.newKeySet();

    public QuestProgressHudManager(List<Quest> quests, ProgressTracker progressTracker,
                                   QuestAcceptStore acceptStore, Path dataDir) {
        this.quests = quests;
        this.progressTracker = progressTracker;
        this.acceptStore = acceptStore;
        this.dataDir = dataDir;
        load();
    }

    public static boolean isAvailable() {
        return true;
    }

    /** Toggles the HUD on/off for a player. Returns true if now visible. */
    public boolean toggle(UUID uuid) {
        boolean wasHidden = hiddenPlayers.remove(uuid);
        if (!wasHidden) {
            hiddenPlayers.add(uuid);
            Player player = players.get(uuid);
            PlayerRef playerRef = playerRefs.get(uuid);
            if (player != null && playerRef != null && player.getWorld() != null) {
                player.getWorld().execute(() -> player.getHudManager().removeCustomHud(playerRef, HUD_ID));
            }
        } else {
            refresh(uuid);
        }
        save();
        return wasHidden;
    }

    /** Call from ECS listeners on each player event to keep player references current. */
    public void ensureRegistered(Player player, PlayerRef playerRef) {
        UUID uuid = playerRef.getUuid();
        players.put(uuid, player);
        playerRefs.put(uuid, playerRef);
        huds.computeIfAbsent(uuid, k -> new QuestProgressHud(playerRef));
    }

    /** Rebuild and push the HUD for this player. Safe to call from any thread. */
    public void refresh(UUID uuid) {
        if (hiddenPlayers.contains(uuid)) return;

        QuestProgressHud hud = huds.get(uuid);
        Player player = players.get(uuid);
        PlayerRef playerRef = playerRefs.get(uuid);
        if (hud == null || player == null || playerRef == null || player.getWorld() == null) return;

        List<QuestProgressHud.QuestEntry> entries = buildEntries(uuid);
        hud.setEntries(entries);

        if (entries.isEmpty()) {
            player.getWorld().execute(() -> player.getHudManager().removeCustomHud(playerRef, HUD_ID));
        } else {
            player.getWorld().execute(() -> {
                player.getHudManager().removeCustomHud(playerRef, HUD_ID);
                player.getHudManager().addCustomHud(playerRef, hud);
            });
        }
    }

    /** Refresh HUDs for all online players after a reload, staggered to spread server load. */
    public void refreshAll() {
        List<UUID> uuids = new ArrayList<>(huds.keySet());
        ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DogeQuests-HudRefresh");
            t.setDaemon(true);
            return t;
        });
        for (int i = 0; i < uuids.size(); i++) {
            final UUID uuid = uuids.get(i);
            exec.schedule(() -> refresh(uuid), i * 50L, TimeUnit.MILLISECONDS);
        }
        exec.shutdown();
    }

    public void removePlayer(UUID uuid) {
        Player player = players.remove(uuid);
        PlayerRef playerRef = playerRefs.remove(uuid);
        if (player != null && playerRef != null && player.getWorld() != null) {
            player.getWorld().execute(() -> player.getHudManager().removeCustomHud(playerRef, HUD_ID));
        }
        huds.remove(uuid);
    }

    private void load() {
        Path file = dataDir.resolve("hud_hidden.json");
        if (!Files.exists(file)) return;
        try (Reader r = Files.newBufferedReader(file)) {
            Type type = new TypeToken<Set<String>>() {}.getType();
            Set<String> raw = GSON.fromJson(r, type);
            if (raw != null) raw.forEach(s -> hiddenPlayers.add(UUID.fromString(s)));
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Could not load hud_hidden.json: " + e.getMessage());
        }
    }

    private void save() {
        Path file = dataDir.resolve("hud_hidden.json");
        Set<String> raw = new HashSet<>();
        hiddenPlayers.forEach(uuid -> raw.add(uuid.toString()));
        try (Writer w = Files.newBufferedWriter(file)) {
            GSON.toJson(raw, w);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Could not save hud_hidden.json: " + e.getMessage());
        }
    }

    private List<QuestProgressHud.QuestEntry> buildEntries(UUID uuid) {
        List<QuestProgressHud.QuestEntry> result = new ArrayList<>();
        for (Quest quest : quests) {
            if (!acceptStore.hasAccepted(uuid, quest.getId())) continue;
            if (progressTracker.hasClaimedReward(quest.getId(), uuid)) continue;

            List<String> objLines = new ArrayList<>();
            if (progressTracker.isQuestComplete(quest, uuid)) {
                objLines.add("Complete! Go claim reward");
            } else if (quest.getType() == QuestType.GLOBAL) {
                for (QuestObjective obj : quest.getObjectives()) {
                    int serverCurrent = progressTracker.getGlobalProgress(quest.getId(), obj.getId());
                    objLines.add("Server: " + obj.getDescription() + " " + Math.min(serverCurrent, obj.getAmount()) + "/" + obj.getAmount());
                    if (objLines.size() >= QuestProgressHud.MAX_OBJS - 1) break;
                }
                int contribution = progressTracker.getParticipation(quest.getId(), uuid);
                int minNeeded = quest.getParticipationMin();
                objLines.add("You: " + Math.min(contribution, minNeeded) + "/" + minNeeded);
            } else {
                for (QuestObjective obj : quest.getObjectives()) {
                    int current = progressTracker.getIndividualProgress(uuid, quest.getId(), obj.getId());
                    objLines.add(obj.getDescription() + " " + Math.min(current, obj.getAmount()) + "/" + obj.getAmount());
                    if (objLines.size() >= QuestProgressHud.MAX_OBJS) break;
                }
            }
            result.add(new QuestProgressHud.QuestEntry(quest.getDisplayName(), quest.getNameColor(), objLines));
            if (result.size() >= QuestProgressHud.MAX_QUESTS) break;
        }
        return result;
    }
}
