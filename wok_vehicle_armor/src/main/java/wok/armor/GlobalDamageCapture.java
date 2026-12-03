package wok.armor;

import net.minecraft.world.damagesource.DamageSource;

public interface GlobalDamageCapture {
    void wok$captureGlobalDamage(DamageSource source, float damage);
}
