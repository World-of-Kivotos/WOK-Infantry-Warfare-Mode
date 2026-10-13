package com.wok.vehiclehealth.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.damage.DamageModifier;
import com.wok.vehiclehealth.balance.VehicleBalanceProfile;
import com.wok.vehiclehealth.balance.VehicleBalanceProfiles;
import com.wok.vehiclehealth.balance.VehicleDamageBalancer;
import com.wok.vehiclehealth.integration.sbw.SbwDamageMethod;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import java.lang.invoke.MethodHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies WOK category/tier values only to explicitly registered formation vehicles. */
@Mixin(value = VehicleEntity.class, remap = false)
public abstract class VehicleEntityBalanceMixin {
    @Inject(method = "getMaxHealth", at = @At("RETURN"), cancellable = true, remap = false)
    private void wokVehicleHealth$maxHealth(CallbackInfoReturnable<Float> callback) {
        profile().ifPresent(profile -> callback.setReturnValue(profile.hullHealth()));
    }

    @Inject(method = {"getWheelMaxHealth", "getLeftWheelMaxHealth", "getRightWheelMaxHealth"},
            at = @At("RETURN"), cancellable = true, remap = false, require = 1)
    private void wokVehicleHealth$wheelHealth(CallbackInfoReturnable<Float> callback) {
        profile().ifPresent(profile -> callback.setReturnValue(profile.runningGearHealth()));
    }

    @Inject(method = {"getEngineMaxHealth", "getMainEngineMaxHealth", "getSubEngineMaxHealth"},
            at = @At("RETURN"), cancellable = true, remap = false, require = 1)
    private void wokVehicleHealth$engineHealth(CallbackInfoReturnable<Float> callback) {
        profile().ifPresent(profile -> callback.setReturnValue(profile.engineHealth()));
    }

    @Inject(method = "getTurretMaxHealth", at = @At("RETURN"), cancellable = true, remap = false)
    private void wokVehicleHealth$turretHealth(CallbackInfoReturnable<Float> callback) {
        profile().ifPresent(profile -> callback.setReturnValue(profile.turretHealth()));
    }

    @Group(name = "wokDamageCompute", min = 1, max = 1)
    @Redirect(
            method = {"m_6469_", "hurt"},
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/entity/vehicle/damage/DamageModifier;compute(Lnet/minecraft/world/damagesource/DamageSource;F)F"),
            remap = false, require = 0)
    private float wokVehicleHealth$normalizeDamage(DamageModifier modifier,
                                                    DamageSource source,
                                                    float rawAmount) {
        return wokVehicleHealth$compute(modifier, (Entity) (Object) this, source, rawAmount);
    }

    @Group(name = "wokDamageCompute", min = 1, max = 1)
    @Redirect(method = {"m_6469_", "hurt"}, at = @At(value = "INVOKE",
            target = "Lcom/atsuishio/superbwarfare/entity/vehicle/damage/DamageModifier;compute(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)F"),
            remap = false, require = 0)
    private float wokVehicleHealth$normalizeModernDamage(DamageModifier modifier, Entity target,
                                                         DamageSource source, float rawAmount) {
        return wokVehicleHealth$compute(modifier, target, source, rawAmount);
    }

    @Unique
    private static MethodHandle wokVehicleHealth$damageComputer;

    @Unique
    private float wokVehicleHealth$compute(DamageModifier modifier, Entity target,
                                           DamageSource source, float rawAmount) {
        float addonComputedAmount;
        try {
            if (wokVehicleHealth$damageComputer == null) {
                wokVehicleHealth$damageComputer = SbwDamageMethod.bind(
                        DamageModifier.class, Entity.class, DamageSource.class);
            }
            addonComputedAmount = (float) wokVehicleHealth$damageComputer.invokeExact(
                    (Object) modifier, (Object) target, (Object) source, rawAmount);
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Cannot invoke Superb Warfare damage calculation", failure);
        }
        return VehicleDamageBalancer.normalize(
                (VehicleEntity) (Object) this, source, rawAmount, addonComputedAmount);
    }

    private java.util.Optional<VehicleBalanceProfile> profile() {
        return VehicleBalanceProfiles.find((VehicleEntity) (Object) this);
    }
}
