package com.doge.quests.npc;

import com.doge.quests.model.Quest;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.awt.Color;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Manages pending NPC-link sessions.
 *
 * <p>Flow:
 * <ol>
 *   <li>Admin runs {@code /dogequests link <questId>} → {@link #startBinding} is called.</li>
 *   <li>Admin right-clicks a HyCitizens NPC within 30 seconds.</li>
 *   <li>{@link NpcInteractionHandler} calls {@link #completeBinding}, the citizen ID is saved
 *       to {@link NpcLinkStore}.</li>
 *   <li>If no NPC is clicked in time, the session expires automatically.</li>
 * </ol>
 */
public class NpcBindManager {

    private static final ScheduledExecutorService SCHEDULER =
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DogeQuests-NpcBind");
            t.setDaemon(true);
            return t;
        });

    private static final int TIMEOUT_SECONDS = 30;

    public static class BindingSession {
        public final PlayerRef playerRef;
        public final Quest quest;
        final ScheduledFuture<?> timeout;

        BindingSession(PlayerRef playerRef, Quest quest, ScheduledFuture<?> timeout) {
            this.playerRef = playerRef;
            this.quest = quest;
            this.timeout = timeout;
        }
    }

    /** playerUUID → active session */
    private final Map<UUID, BindingSession> sessions = new ConcurrentHashMap<>();

    /**
     * Starts a 30-second window in which the next NPC the player interacts with
     * will be linked to {@code quest}.
     */
    public void startBinding(@Nonnull PlayerRef playerRef, @Nonnull Quest quest) {
        UUID uuid = playerRef.getUuid();
        cancelBinding(uuid);

        ScheduledFuture<?> timeout = SCHEDULER.schedule(() -> {
            sessions.remove(uuid);
            playerRef.sendMessage(
                Message.raw("NPC link timed out. Run the command again to retry.")
                       .color(Color.RED));
        }, TIMEOUT_SECONDS, TimeUnit.SECONDS);

        sessions.put(uuid, new BindingSession(playerRef, quest, timeout));

        playerRef.sendMessage(
            Message.raw("Right-click any NPC within 30 seconds to link it to quest \"" + quest.getId() + "\".")
                   .color(Color.YELLOW));
    }

    @Nullable
    public BindingSession getActiveSession(@Nonnull UUID playerUUID) {
        return sessions.get(playerUUID);
    }

    /** Removes the session (call after a successful link). */
    public void completeBinding(@Nonnull UUID playerUUID) {
        BindingSession session = sessions.remove(playerUUID);
        if (session != null) session.timeout.cancel(false);
    }

    /** Cancels a pending session without completing it. */
    public void cancelBinding(@Nonnull UUID playerUUID) {
        BindingSession session = sessions.remove(playerUUID);
        if (session != null) session.timeout.cancel(false);
    }
}
