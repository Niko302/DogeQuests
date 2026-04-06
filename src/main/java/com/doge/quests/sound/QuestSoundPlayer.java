package com.doge.quests.sound;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.protocol.Position;
import com.hypixel.hytale.protocol.packets.world.PlaySoundEvent3D;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.util.logging.Level;

public class QuestSoundPlayer {

    private static final HytaleLogger LOGGER = HytaleLogger.getLogger().getSubLogger("DogeQuests");

    private static final String ACCEPT_SOUND   = "QuestAccept";
    private static final String COMPLETE_SOUND = "QuestComplete";

    private static int acceptIndex   = -1;
    private static int completeIndex = -1;
    private static boolean resolved  = false;

    private static void resolve() {
        if (resolved) return;
        acceptIndex   = SoundEvent.getAssetMap().getIndex(ACCEPT_SOUND);
        completeIndex = SoundEvent.getAssetMap().getIndex(COMPLETE_SOUND);
        if (acceptIndex < 0)   LOGGER.at(Level.WARNING).log("DogeQuests: SoundEvent not found: " + ACCEPT_SOUND);
        if (completeIndex < 0) LOGGER.at(Level.WARNING).log("DogeQuests: SoundEvent not found: " + COMPLETE_SOUND);
        resolved = true;
    }

    public static void playAccept(PlayerRef playerRef) {
        play(playerRef, getAcceptIndex());
    }

    public static void playComplete(PlayerRef playerRef) {
        play(playerRef, getCompleteIndex());
    }

    private static int getAcceptIndex() {
        resolve();
        return acceptIndex;
    }

    private static int getCompleteIndex() {
        resolve();
        return completeIndex;
    }

    private static void play(PlayerRef playerRef, int soundIndex) {
        if (soundIndex < 0) return;
        try {
            Transform transform = playerRef.getTransform();
            Vector3d vec = transform.getPosition();
            Position pos = new Position(vec.getX(), vec.getY(), vec.getZ());
            playerRef.getPacketHandler().write(
                new PlaySoundEvent3D(soundIndex, com.hypixel.hytale.protocol.SoundCategory.SFX, pos, 1.5f, 1.0f));
        } catch (Exception e) {
            LOGGER.at(Level.WARNING).log("DogeQuests: Failed to play sound: " + e.getMessage());
        }
    }
}
