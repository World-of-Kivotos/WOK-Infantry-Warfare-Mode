package wok.armor;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Preserve the damage type and attribution, while exposing the actual blast origin. */
public final class BlastSource extends DamageSource {
    private final Vec3 origin;
    public BlastSource(DamageSource original,Entity projectile,Entity owner,Vec3 origin) {
        super(original.m_269150_(),projectile,owner); this.origin=origin;
    }
    @Override public Vec3 m_7270_() { return origin; }
    @Override public Vec3 m_269181_() { return origin; }
}
