package com.wok.infantry.stamina;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.WeakHashMap;

/** One sample per ranger, with one shared scan slot per server tick across all dimensions. */
final class WoodlandAccess {
    private static final WeakHashMap<MinecraftServer, Integer> LAST_SCAN = new WeakHashMap<>();
    private ResourceKey<Level> dimension;
    private BlockPos center;
    private int sampled;
    private boolean wooded;
    private WoodlandAreas checkedAreas;
    private long revision;
    private BlockPos checkedPosition;
    private boolean manual;

    static WoodlandScan.Result tryScan(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        int tick = server.getTickCount();
        Integer last = LAST_SCAN.get(server);
        if (last != null && last == tick) return null;
        LAST_SCAN.put(server, tick);
        return WoodlandScan.scan(level, pos);
    }

    void reset() { center = null; }

    boolean contains(ServerLevel level, BlockPos pos) {
        WoodlandAreas areas = WoodlandAreas.get(level);
        if (areas != checkedAreas || revision != areas.revision() || !pos.equals(checkedPosition)) {
            checkedAreas = areas;
            revision = areas.revision();
            checkedPosition = pos.immutable();
            manual = areas.containing(pos) != null;
        }
        if (manual) {
            reset();
            return true;
        }
        int now = level.getServer().getTickCount();
        boolean nearby = center != null && dimension == level.dimension() && center.distSqr(pos) <= 144;
        if (nearby && now - sampled < 20) return wooded;
        var result = tryScan(level, pos);
        // Simultaneous arrivals spread over successive ticks. Never carry a bonus across a teleport.
        if (result == null) return nearby && now - sampled < 40 && wooded;
        center = pos.immutable();
        dimension = level.dimension();
        sampled = now;
        wooded = result.wooded();
        return wooded;
    }
}
