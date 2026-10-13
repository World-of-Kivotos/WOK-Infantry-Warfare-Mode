package com.wok.commandersupport.cluster;

import com.wok.commandersupport.registry.CommanderSupportSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Small helper around the cluster strike's two sound events, mirroring {@code ArtillerySounds}:
 * a failure here is only ever logged, never a mission failure.
 */
public final class ClusterSounds {
    /** The carrier is heard across the whole danger area. */
    public static final float CARRIER_VOLUME = 1.0F;
    /**
     * Whistles are local to one falling bomblet, but a bomblet whistles from its release height:
     * at least volume 1 combined with the sounds.json wrapper, or the client would hear it only
     * in part of the danger area (see SoundAssetContractTest).
     */
    public static final float WHISTLE_VOLUME = 1.0F;

    private ClusterSounds() {
    }

    static void play(ServerLevel level, double x, double y, double z, SoundEvent event,
                     float volume, float pitch) {
        level.playSound(null, x, y, z, event, SoundSource.HOSTILE, volume, pitch);
    }

    static SoundEvent carrier() {
        return CommanderSupportSounds.CLUSTER_CARRIER.get();
    }

    static SoundEvent whistle() {
        return CommanderSupportSounds.CLUSTER_WHISTLE.get();
    }
}
