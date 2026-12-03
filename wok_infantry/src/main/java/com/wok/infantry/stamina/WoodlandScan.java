package com.wok.infantry.stamina;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/** One bounded cylinder, on the server thread. Never request terrain generation or chunk tickets. */
final class WoodlandScan {
    private static final int RADIUS = 12, LEAVES = 80, LOGS = 12;

    record Result(int leaves, int logs, int visited) {
        boolean wooded() { return leaves >= LEAVES && logs >= LOGS; }
    }

    private static boolean vegetation(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS);
    }

    static Result scan(ServerLevel level, BlockPos feet) {
        int x = feet.getX(), z = feet.getZ();
        int bottom = Math.max(level.getMinBuildHeight(), feet.getY() - 3);
        int top = Math.min(level.getMaxBuildHeight() - 1, feet.getY() + 25);
        int leaves = 0, logs = 0, visited = 0;
        for (int cx = (x - RADIUS) >> 4; cx <= (x + RADIUS) >> 4; cx++) {
            for (int cz = (z - RADIUS) >> 4; cz <= (z + RADIUS) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (int cy = bottom >> 4; cy <= top >> 4; cy++) {
                    var section = chunk.getSection(level.getSectionIndexFromSectionY(cy));
                    if (section.hasOnlyAir() || !section.maybeHas(WoodlandScan::vegetation)) continue;
                    int low = Math.max(bottom, cy * 16), high = Math.min(top, cy * 16 + 15);
                    for (int bx = Math.max(x - RADIUS, cx * 16); bx <= Math.min(x + RADIUS, cx * 16 + 15); bx++) {
                        int dx = bx - x;
                        for (int bz = Math.max(z - RADIUS, cz * 16); bz <= Math.min(z + RADIUS, cz * 16 + 15); bz++) {
                            int dz = bz - z;
                            if (dx * dx + dz * dz > RADIUS * RADIUS) continue;
                            for (int by = low; by <= high; by++) {
                                BlockState state = section.getBlockState(bx & 15, by & 15, bz & 15);
                                visited++;
                                if (state.is(BlockTags.LEAVES)) leaves++;
                                if (state.is(BlockTags.LOGS)) logs++;
                                if (leaves >= LEAVES && logs >= LOGS) return new Result(leaves, logs, visited);
                            }
                        }
                    }
                }
            }
        }
        return new Result(leaves, logs, visited);
    }
}
