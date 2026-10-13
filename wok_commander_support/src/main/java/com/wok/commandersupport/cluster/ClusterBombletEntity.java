package com.wok.commandersupport.cluster;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * One falling cluster bomblet: a small body that drifts to its planned column and bursts.
 *
 * <p>Two things are deliberately simple. The descent is a straight line from the release point to
 * the burst point, not physics: a bomblet is released {@value ClusterBomb#RELEASE_HEIGHT} blocks
 * up, which is far above the usual drag-limited fall, and hitting the planned step exactly is what
 * makes the staggered rhythm and the fragment pass predictable. Contact with blocks is never
 * simulated; the {@value ClusterBomb#BOMBLET_RADIUS}-block burst on the surface is all the reach it
 * needs.</p>
 *
 * <p>The entity is never saved ({@code noSave} on the type) and cannot be hurt, picked or pushed:
 * it exists for the few seconds between release and burst. A bomblet spawned outside a strike
 * (for example by {@code /summon}) is discarded unarmed, and one whose column is not loaded removes
 * itself rather than making anything wait for a chunk.</p>
 */
public class ClusterBombletEntity extends Entity {
    /** Ticks from spawn to burst; the strike sets it from the plan. */
    private int burstInTicks = ClusterBomb.FALL_TICKS;
    /**
     * Planned burst point, or {@code NaN} while the bomblet is not armed (see {@link #isAimed()}).
     * Never left at 0: a zeroed point would detonate at the world origin.
     */
    private double burstX = Double.NaN;
    private double burstY = Double.NaN;
    private double burstZ = Double.NaN;
    /** Server ticks this entity has lived; also the fall progress. */
    private int ageTicks;
    private double releaseY;
    private java.util.UUID ownerId;
    public void owner(Entity owner) { ownerId = owner == null ? null : owner.getUUID(); }
    public Entity owner() { return ownerId != null && level() instanceof ServerLevel l ? l.getEntity(ownerId) : null; }
    /** True once the burst was handed to the provider, so it only happens once. */
    private boolean burst;

    public ClusterBombletEntity(EntityType<? extends ClusterBombletEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    /** Arms one bomblet at its release point, aimed at the planned burst point. */
    public void aim(double targetX, double targetY, double targetZ, int fallTicks) {
        if (!Double.isFinite(targetX) || !Double.isFinite(targetY) || !Double.isFinite(targetZ)) throw new IllegalArgumentException("Non-finite target");
        burstX = targetX;
        burstY = targetY;
        burstZ = targetZ;
        burstInTicks = Math.max(1, fallTicks);
        releaseY = Math.max(targetY, Math.min(level().getMaxBuildHeight() - 1.0, targetY + ClusterBomb.RELEASE_HEIGHT));
        setPos(targetX, releaseY, targetZ);
        setDeltaMovement(Vec3.ZERO);
    }

    /**
     * True once {@link #aim} fixed a burst point. A bomblet that was never aimed - one spawned
     * with {@code /summon}, for instance - has no planned column, and must never fall back to
     * (0, 0, 0): it is discarded without causing damage.
     */
    public boolean isAimed() {
        return Double.isFinite(burstX) && Double.isFinite(burstY) && Double.isFinite(burstZ);
    }

    /** Server-authoritative fall length, so the watchdog can tell a stuck bomblet from a fresh one. */
    public int burstInTicks() {
        return burstInTicks;
    }

    public boolean hasBurst() {
        return burst;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            // The server owns the descent: it sends a position every couple of ticks and the
            // client snaps to it (`lerpTo`), so nothing is predicted here.
            return;
        }
        if (!isAimed() || !level().hasChunkAt(blockPosition())) { discard(); return; }
        ageTicks++;
        double progress = Math.min(1.0, (double) ageTicks / burstInTicks);
        setPos(burstX, releaseY + (burstY - releaseY) * progress, burstZ);
        setDeltaMovement(0, (burstY - releaseY) / burstInTicks, 0);
        if (ageTicks >= burstInTicks) burst();
    }

    /** Snaps to the server's position instead of interpolating a straight line on its own. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps,
                       boolean teleport) {
        setPos(x, y, z);
        setRot(yRot, xRot);
    }

    /** Bursts on the planned point, then removes itself. */
    private void burst() {
        if (burst) {
            return;
        }
        burst = true;
        if (!(level() instanceof ServerLevel server)) {
            discard();
            return;
        }
        ClusterBursts.burst(server, this, burstX, burstY, burstZ);
        discard();
    }

    /**
     * Nothing can stop a falling bomblet: it is not a target, and a hit would only delay the
     * planned rhythm.
     */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public Packet<net.minecraft.network.protocol.game.ClientGamePacketListener>
            getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
