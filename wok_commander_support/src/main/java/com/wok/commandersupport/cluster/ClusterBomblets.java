package com.wok.commandersupport.cluster;

import com.wok.commandersupport.WokCommanderSupportMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bookkeeping for the bomblets of a running strike: which ones are still in the air, plus a
 * server-side watchdog for the ones that stop being ticked.
 *
 * <p>A bomblet is never saved with the world, so it cannot come back from disk. It can, however,
 * stop being ticked: a chunk that stays loaded but falls outside the simulation distance, or a
 * dimension nobody is in, stops ticking entities. The watchdog runs at the end of every server
 * tick, holds only weak references and writes nothing to the save, so a strike reset, a mission
 * cancelled outside this module or a bomblet stuck in an untickable chunk all end the same way:
 * the bomblet is removed instead of hanging in the air forever.</p>
 */
@Mod.EventBusSubscriber(modid = WokCommanderSupportMod.MOD_ID)
public final class ClusterBomblets {
    /**
     * A bomblet that has not been ticked for this long is considered stuck. A loaded bomblet is
     * ticked every server tick, so the margin only has to cover one full tick loop.
     */
    static final int STUCK_TICKS = 20;

    private static final Map<UUID, List<Entry>> MISSIONS = new ConcurrentHashMap<>();
    /** Last tick count and game time seen for each live bomblet, keyed by entity id. */
    private static final Map<UUID, Progress> PROGRESS = new ConcurrentHashMap<>();

    private ClusterBomblets() {
    }

    /** Remembers one bomblet of a mission so {@link #abandon} can find it later. */
    public static void remember(UUID callId, ClusterBombletEntity bomblet) {
        if (callId == null || bomblet == null) {
            return;
        }
        MISSIONS.computeIfAbsent(callId, key -> new ArrayList<>())
                .add(new Entry(new WeakReference<>(bomblet), bomblet.getUUID(),
                        bomblet.burstInTicks()));
    }

    /** Drops every bomblet of a mission that is still in the air. */
    public static void abandon(UUID callId) {
        List<Entry> entries = MISSIONS.remove(callId);
        if (entries == null) {
            return;
        }
        int removed = 0;
        for (Entry entry : entries) {
            ClusterBombletEntity bomblet = entry.bomblet().get();
            if (bomblet != null && !bomblet.isRemoved()) {
                bomblet.discard();
                removed++;
            }
            PROGRESS.remove(entry.id());
        }
        WokCommanderSupportMod.LOGGER.info(
                "Cluster bomb strike {} dropped {} bomblets still in the air", callId, removed);
    }

    /** Forgets a finished mission without touching anything in the world. */
    public static void forget(UUID callId) {
        // Leave live entities under the watchdog even after their mission ends.
        List<Entry> entries = MISSIONS.get(callId);
        if (entries != null && entries.isEmpty()) MISSIONS.remove(callId);
    }

    /** Bomblets of one mission still tracked; used by logging and unit tests. */
    static int tracked(UUID callId) {
        List<Entry> entries = MISSIONS.get(callId);
        return entries == null ? 0 : entries.size();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            sweep(gameTime());
        } catch (RuntimeException | LinkageError failure) {
            WokCommanderSupportMod.LOGGER.warn(
                    "Cluster bomblet watchdog failed this tick", failure);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel) {
            // Positions and tick ages of a level that is going away are not worth keeping.
            PROGRESS.clear();
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        MISSIONS.clear();
        PROGRESS.clear();
    }

    private static void sweep(long now) {
        for (Iterator<Map.Entry<UUID, List<Entry>>> missions = MISSIONS.entrySet().iterator();
             missions.hasNext(); ) {
            Map.Entry<UUID, List<Entry>> mission = missions.next();
            List<Entry> entries = mission.getValue();
            for (Iterator<Entry> iterator = entries.iterator(); iterator.hasNext(); ) {
                Entry entry = iterator.next();
                ClusterBombletEntity bomblet = entry.bomblet().get();
                if (bomblet == null || bomblet.isRemoved()) {
                    PROGRESS.remove(entry.id());
                    iterator.remove();
                    continue;
                }
                if (expired(bomblet, entry) || stalled(bomblet, now)) {
                    bomblet.discard();
                    PROGRESS.remove(entry.id());
                    iterator.remove();
                }
            }
            if (entries.isEmpty()) {
                missions.remove();
            }
        }
    }

    /** True when a bomblet outlives its own fall by more than the agreed margin. */
    private static boolean expired(ClusterBombletEntity bomblet, Entry entry) {
        return bomblet.tickCount > entry.fallTicks() + ClusterBomb.BOMBLET_LIFETIME_TICKS;
    }

    /**
     * True when the server has stopped ticking this bomblet: its tick count has not moved while
     * the world clock kept going.
     */
    private static boolean stalled(ClusterBombletEntity bomblet, long now) {
        UUID id = bomblet.getUUID();
        Progress previous = PROGRESS.get(id);
        if (previous == null || previous.tickCount() != bomblet.tickCount) {
            PROGRESS.put(id, new Progress(bomblet.tickCount, now));
            return false;
        }
        return now - previous.gameTime() > STUCK_TICKS;
    }

    private static long gameTime() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? 0L : server.getTickCount();
    }

    /** Weak handle on one bomblet plus the numbers the watchdog needs without loading it. */
    private record Entry(WeakReference<ClusterBombletEntity> bomblet, UUID id, int fallTicks) {
    }

    /** Last observed tick count of a bomblet and the world clock when it was observed. */
    private record Progress(int tickCount, long gameTime) {
    }
}
