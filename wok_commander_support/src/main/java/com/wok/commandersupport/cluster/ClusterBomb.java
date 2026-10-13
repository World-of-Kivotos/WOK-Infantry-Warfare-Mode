package com.wok.commandersupport.cluster;

import com.wok.commandersupport.WokCommanderSupportMod;
import net.minecraft.resources.ResourceLocation;

/** Gameplay tuning in blocks, health points and 20 Hz game ticks. */
public final class ClusterBomb {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(
            WokCommanderSupportMod.MOD_ID, "cluster_bomb_strike");
    public static final long COOLDOWN_TICKS = 8L * 60 * 20;
    public static final long INBOUND_TICKS = 10L * 20;
    // These are small server batches within ONE continuous strike, not separate attack waves.
    public static final int WAVES = 45;
    public static final int ROUNDS_PER_WAVE = 4;
    public static final int WAVE_INTERVAL_TICKS = 2;
    public static final int FALL_TICKS = 20;
    public static final int STEP_INTERVAL_TICKS = 2;
    public static final int STEPS_PER_WAVE = 1;
    public static final int ROUND_INTERVAL_STEPS = 0;
    public static final int RELEASE_STEP = 0;
    // First impact tick 20, last 108; two extra steps allow entity ticks and cleanup to finish.
    public static final int STEP_COUNT = WAVES + FALL_TICKS / STEP_INTERVAL_TICKS + 2;
    public static final double AREA_RADIUS = 60.0;
    public static final double FRAGMENT_RADIUS = 7.0;
    public static final double DANGER_RADIUS = AREA_RADIUS + FRAGMENT_RADIUS;
    public static final float FRAGMENT_DAMAGE = 48.0F;
    public static final int DAMAGE_WINDOW_TICKS = 5;
    public static final float WINDOW_DAMAGE_CAP = 72.0F;
    // The small SBW blast handles vehicles and effects; infantry is handled once by fragments.
    public static final float BOMBLET_DAMAGE = 20.0F;
    public static final float BOMBLET_RADIUS = 2.0F;
    public static final String BOMBLET_PARTICLE = "SMALL";
    public static final double RELEASE_HEIGHT = 100.0;
    public static final int BOMBLET_LIFETIME_TICKS = FALL_TICKS + 120;
    public static final int RELEASE_ORDER = 0;
    public static final int IMPACT_ORDER = 1;
    private ClusterBomb() {}
    public static String translationKey() { return "support.wok_commander_support.cluster_bomb_strike"; }
    public static String displayName() { return "集束炸弹攻击"; }
    public static String shortName() { return "集束炸弹"; }
}
