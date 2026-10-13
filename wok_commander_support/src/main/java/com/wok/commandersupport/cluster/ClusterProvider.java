package com.wok.commandersupport.cluster;

import com.wok.commandersupport.WokCommanderSupportMod;
import com.wok.commandersupport.airstrike.SuperbWarfareExplosionAdapter;
import com.wok.infantry.support.adapter.AbstractSoftSupportProvider;
import com.wok.infantry.support.adapter.ProviderAvailability;
import com.wok.infantry.support.adapter.SupportSpawnContext;
import com.wok.infantry.support.adapter.SupportSpawnException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.fml.ModList;

import java.util.OptionalInt;

/**
 * The cluster bomb strike: one carrier opens a dispenser above the target and lets 45 small batches of
 * four bomblets go, two ticks apart across one continuous 4.4-second rain.
 *
 * <p>Design and numbers: {@code wok_commander_support/docs/CLUSTER_BOMB_DESIGN.md}. The strike is
 * one dense blanket of real falling bomblets ({@link ClusterBombletEntity}), which is the
 * difference from the howitzer barrages: those burst straight at their planned points, while a
 * cluster strike has to be seen coming. Each wave lets its whole load go in a single step, so the
 * mission step table only has {@value ClusterBomb#WAVES} release steps; the bomblets then fall and
 * burst on their own. The plan is rebuilt from the call id on every step
 * ({@link ClusterFirePlan}), so the provider stores no per-mission state.</p>
 *
 * <p>Failures follow {@link ClusterFailures}: anything failing on step 0 returns the cooldown, a
 * fault after the release began trips the module without a refund, and every bomblet whose column
 * is not loaded is simply skipped.</p>
 */
public final class ClusterProvider extends AbstractSoftSupportProvider {
    private static final String SUPERB_WARFARE_MOD_ID = "superbwarfare";

    public ClusterProvider() {
        super(ClusterBomb.ID);
    }

    @Override
    protected ProviderAvailability probeAvailability() {
        if (!ModList.get().isLoaded(SUPERB_WARFARE_MOD_ID)) {
            return ProviderAvailability.unavailable("需要安装卓越前线");
        }
        if (!SuperbWarfareExplosionAdapter.available()) {
            return ProviderAvailability.unavailable("卓越前线 CustomExplosion 接口不可用");
        }
        return ProviderAvailability.present();
    }

    /**
     * Acceptance only makes noise: the carrier is heard coming in over the target while the
     * ten-second inbound countdown runs. It places nothing and reads no unloaded chunk.
     */
    @Override
    public void accepted(SupportSpawnContext context) {
        if (context == null) {
            return;
        }
        try {
            double x = context.target().startX();
            double z = context.target().startZ();
            ServerLevel level = context.level();
            OptionalInt surface = loadedSurfaceY(level, x, z);
            double y = surface.isPresent()
                    ? surface.getAsInt() + ClusterBomb.RELEASE_HEIGHT * 0.5D
                    : context.owner().getY() + ClusterBomb.RELEASE_HEIGHT;
            ClusterSounds.play(level, x, y, z, ClusterSounds.carrier(),
                    ClusterSounds.CARRIER_VOLUME, 1.0F);
        } catch (RuntimeException | LinkageError failure) {
            WokCommanderSupportMod.LOGGER.warn("Cluster bomb strike {} could not play its "
                    + "carrier overflight", context.callId(), failure);
        }
    }

    @Override
    protected void doExecuteStep(SupportSpawnContext context)
            throws ReflectiveOperationException, SupportSpawnException {
        try {
            if (context.stepIndex() == ClusterBomb.RELEASE_STEP) {
                precheck(context);
            }
            release(context);
            releaseWhistle(context);
            if (context.stepIndex() == ClusterBomb.STEP_COUNT - 1) {
                ClusterBomblets.forget(context.callId());
            }
        } catch (SupportSpawnException failure) {
            ClusterBomblets.abandon(context.callId());
            throw failure;
        } catch (RuntimeException | LinkageError failure) {
            ClusterBomblets.abandon(context.callId());
            throw ClusterFailures.executionBroken(failure);
        }
    }

    /** The core called the strike off: every bomblet still in the air is removed. */
    @Override
    public void abandon(SupportSpawnContext context) {
        if (context == null) {
            return;
        }
        ClusterBomblets.abandon(context.callId());
    }

    /** Step 0: nothing has been released yet, so every failure here returns the cooldown. */
    private void precheck(SupportSpawnContext context) throws SupportSpawnException {
        ServerLevel level = context.level();
        double x = context.target().startX();
        double z = context.target().startZ();
        if (!level.getWorldBorder().isWithinBounds(
                BlockPos.containing(x, level.getMinBuildHeight(), z))) {
            throw ClusterFailures.targetOutsideBorder();
        }
        try {
            SuperbWarfareExplosionAdapter.verifyCluster();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            throw ClusterFailures.explosionUnavailable(failure);
        }
        if (loadedSurfaceY(level, x, z).isEmpty()) {
            throw ClusterFailures.releaseBlocked();
        }
    }

    /** Opens the dispenser when a wave is due and spawns that wave's whole load at once. */
    private void release(SupportSpawnContext context) throws SupportSpawnException {
        int wave = ClusterFirePlan.releasingWave(context.stepIndex());
        if (wave < 0) {
            return;
        }
        ServerLevel level = context.level();
        int fallTicks = ClusterBomb.FALL_TICKS;
        for (ClusterFirePlan.Bomblet plan : ClusterFirePlan.wave(context.callId(),
                context.target().startX(), context.target().startZ(), wave)) {
            spawn(level, context, plan, fallTicks);
        }
        WokCommanderSupportMod.LOGGER.debug(
                "Cluster bomb strike {} released wave {}/{}: {} bomblets at once",
                context.callId(), wave + 1, ClusterBomb.WAVES, ClusterBomb.ROUNDS_PER_WAVE);
    }

    private void spawn(ServerLevel level, SupportSpawnContext context,
                       ClusterFirePlan.Bomblet plan, int fallTicks) throws SupportSpawnException {
        OptionalInt surface = loadedSurfaceY(level, plan.x(), plan.z());
        if (surface.isEmpty()) {
            // The core keeps the danger area loaded, but a column can still be outside it.
            WokCommanderSupportMod.LOGGER.info(
                    "Cluster bomb strike {} skipped bomblet {}/{}: column [{}, {}] is not loaded",
                    context.callId(), plan.wave(), plan.round(), plan.x(), plan.z());
            return;
        }
        if (!level.getWorldBorder().isWithinBounds(
                BlockPos.containing(plan.x(), surface.getAsInt(), plan.z()))) {
            WokCommanderSupportMod.LOGGER.info(
                    "Cluster bomb strike {} skipped bomblet {}/{}: [{}, {}] is outside the "
                            + "world border",
                    context.callId(), plan.wave(), plan.round(), plan.x(), plan.z());
            return;
        }
        double impactY = ClusterFirePlan.impactY(surface.getAsInt(), level.getMinBuildHeight(),
                level.getMaxBuildHeight());
        ClusterBombletEntity bomblet = new ClusterBombletEntity(
                com.wok.commandersupport.registry.CommanderSupportEntities.CLUSTER_BOMBLET.get(),
                level);
        bomblet.aim(plan.x(), impactY, plan.z(), fallTicks);
        bomblet.owner(context.owner());
        if (!level.addFreshEntity(bomblet)) {
            throw ClusterFailures.bombletFailed(new IllegalStateException(
                    "Bomblet entity was rejected at [" + plan.x() + ", " + impactY + ", "
                            + plan.z() + "]"));
        }
        ClusterBomblets.remember(context.callId(), bomblet);
    }

    /**
     * One whistle per bomblet, played above its own planned column so the sound arrives from where
     * the bomb is falling rather than from the target centre.
     */
    private void releaseWhistle(SupportSpawnContext context) {
        int wave = ClusterFirePlan.releasingWave(context.stepIndex());
        if (wave < 0) {
            return;
        }
        try {
            ServerLevel level = context.level();
            for (ClusterFirePlan.Bomblet plan : ClusterFirePlan.wave(context.callId(),
                    context.target().startX(), context.target().startZ(), wave)) {
                OptionalInt surface = loadedSurfaceY(level, plan.x(), plan.z());
                if (surface.isEmpty()) {
                    continue;
                }
                double y = ClusterFirePlan.impactY(surface.getAsInt(), level.getMinBuildHeight(),
                        level.getMaxBuildHeight()) + ClusterBomb.RELEASE_HEIGHT;
                ClusterSounds.play(level, plan.x(), y, plan.z(), ClusterSounds.whistle(),
                        ClusterSounds.WHISTLE_VOLUME, 1.0F);
            }
        } catch (RuntimeException | LinkageError failure) {
            WokCommanderSupportMod.LOGGER.warn(
                    "Cluster bomb strike {} could not play a bomblet whistle",
                    context.callId(), failure);
        }
    }

    /**
     * Motion-blocking surface (first free block, as {@code Level.getHeight} reports it) of a
     * column whose chunk has finished loading; empty otherwise. Never loads or waits for a chunk.
     */
    private static OptionalInt loadedSurfaceY(ServerLevel level, double x, double z) {
        int blockX = Mth.floor(x);
        int blockZ = Mth.floor(z);
        LevelChunk chunk = level.getChunkSource().getChunkNow(
                SectionPos.blockToSectionCoord(blockX), SectionPos.blockToSectionCoord(blockZ));
        if (chunk == null) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                blockX & 15, blockZ & 15) + 1);
    }
}
