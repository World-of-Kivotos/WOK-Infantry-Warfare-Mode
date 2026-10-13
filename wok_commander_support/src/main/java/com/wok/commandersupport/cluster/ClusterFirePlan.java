package com.wok.commandersupport.cluster;

import com.wok.commandersupport.artillery.ArtilleryFirePlan;
import java.util.*;

/** Stratified annular sectors with bounded jitter, reproducible from the mission UUID. */
public final class ClusterFirePlan {
    public static final int FALL_STEPS = ClusterBomb.FALL_TICKS / ClusterBomb.STEP_INTERVAL_TICKS;
    private static final int[] SECTORS = {6, 18, 30, 36, 42, 48};
    private ClusterFirePlan() {}
    public static int releaseStep(int wave) { requireWave(wave); return wave; }
    public static int burstStepOfLead(int wave) { return releaseStep(wave) + FALL_STEPS; }
    public static int impactStep(int wave, int round) {
        if (round < 0 || round >= ClusterBomb.ROUNDS_PER_WAVE) throw new IllegalArgumentException("round");
        return burstStepOfLead(wave);
    }
    public static int releasingWave(int step) { return step >= 0 && step < ClusterBomb.WAVES ? step : -1; }
    public static int burstingLeadWave(int step) { return releasingWave(step - FALL_STEPS); }
    public static List<Bomblet> bomblets(UUID call, double x, double z) {
        List<Bomblet> all = new ArrayList<>(180);
        for (int w = 0; w < ClusterBomb.WAVES; w++) all.addAll(wave(call, x, z, w));
        return List.copyOf(all);
    }
    public static List<Bomblet> wave(UUID call, double x, double z, int wave) {
        return wave(call, x, z, wave, ClusterBomb.STEPS_PER_WAVE);
    }
    public static List<Bomblet> wave(UUID call, double x, double z, int wave, int spacing) {
        Objects.requireNonNull(call);
        requireWave(wave);
        if (!Double.isFinite(x) || !Double.isFinite(z) || spacing < 1) throw new IllegalArgumentException("target/spacing");
        SplittableRandom mission = new SplittableRandom(ArtilleryFirePlan.seed(call, 0, 0));
        double rotation = mission.nextDouble() * Math.PI * 2;
        int shift = mission.nextInt(180);
        List<Bomblet> selected = new ArrayList<>(ClusterBomb.ROUNDS_PER_WAVE);
        for (int round = 0; round < ClusterBomb.ROUNDS_PER_WAVE; round++) {
            int slot = ((wave * ClusterBomb.ROUNDS_PER_WAVE + round) * 73 + shift) % 180;
            int ring = 0, sector = slot;
            while (sector >= SECTORS[ring]) sector -= SECTORS[ring++];
            SplittableRandom jitter = new SplittableRandom(ArtilleryFirePlan.seed(call, ring, sector + 1));
            double inner = ring * ClusterBomb.AREA_RADIUS / SECTORS.length;
            double outer = (ring + 1) * ClusterBomb.AREA_RADIUS / SECTORS.length;
            double radius = Math.sqrt(inner * inner + (outer * outer - inner * inner) * (0.35 + jitter.nextDouble() * 0.30));
            double angle = rotation + (sector + 0.35 + jitter.nextDouble() * 0.30) * Math.PI * 2 / SECTORS[ring];
            int release = wave * spacing;
            selected.add(new Bomblet(wave, round, x + radius * Math.cos(angle), z + radius * Math.sin(angle),
                    release, release + FALL_STEPS));
        }
        return List.copyOf(selected);
    }
    public static double releaseY(int surface, int min, int max) {
        requireBuildRange(min, max);
        return Math.min(max - 2.0, Math.max(min + 1.0, surface + ClusterBomb.RELEASE_HEIGHT));
    }
    public static double impactY(int surface, int min, int max) {
        requireBuildRange(min, max);
        return Math.min(max - 2.0, Math.max(min + 1.0, surface + 0.25));
    }
    private static void requireBuildRange(int min, int max) {
        if (max - min < 3) throw new IllegalArgumentException("build range");
    }
    private static void requireWave(int wave) {
        if (wave < 0 || wave >= ClusterBomb.WAVES) throw new IllegalArgumentException("wave");
    }
    public record Bomblet(int wave, int round, double x, double z, int releaseStep, int impactStep) {}
}
