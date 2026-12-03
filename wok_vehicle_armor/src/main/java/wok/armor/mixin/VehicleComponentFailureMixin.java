package wok.armor.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wok.armor.VehicleComponents;
import wok.armor.VehiclePartHealth;
import wok.armor.VehiclePartHealth.Part;
import wok.armor.VehicleStateAccess;
import wok.armor.VehicleStateNetwork;

@Mixin(value = VehicleEntity.class, remap = false)
public abstract class VehicleComponentFailureMixin implements VehicleStateAccess {
    @Unique private boolean wok$readingOrientation;
    @Unique private boolean wok$definingHealth;
    @Unique private boolean wok$sentTurretLock;
    @Unique private boolean wok$receivedTurretLock;
    @Unique private float[] wok$partMaxima;

    @Inject(method = "m_6075_()V", at = @At("HEAD"))
    private void wok$refreshComponents(CallbackInfo callback) {
        wok$refreshPartHealth();
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (wok$receivedTurretLock && VehicleComponents.turretDisabled(vehicle)) wok$receivedTurretLock = false;
        wok$updateTurretLock();
    }

    @Inject(method = "m_8097_()V", at = @At("HEAD"))
    private void wok$defineNativeHealth(CallbackInfo callback) {
        wok$definingHealth = true;
    }

    @Inject(method = "m_8097_()V", at = @At("RETURN"))
    private void wok$recordInitialMaxima(CallbackInfo callback) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (vehicle.m_9236_().f_46443_) {
            wok$definingHealth = false;
            return;
        }
        // Keep the vanilla values as the entity-data defaults, so a custom full health is sent during pairing.
        wok$partMaxima = VehiclePartHealth.currentMaxima(vehicle);
        wok$definingHealth = false;
        wok$readingOrientation = true;
        try {
            VehiclePartHealth.refresh(vehicle, wok$partMaxima, true);
        } finally {
            wok$readingOrientation = false;
        }
    }

    @Override
    public void wok$refreshPartHealth() {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (vehicle.m_9236_().f_46443_ || wok$readingOrientation || wok$partMaxima == null) return;
        VehiclePartHealth.refresh(vehicle, wok$partMaxima, false);
    }

    @Inject(method = "m_7380_(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("RETURN"))
    private void wok$savePartMaxima(CompoundTag saved, CallbackInfo callback) {
        if (wok$partMaxima != null) VehiclePartHealth.save(saved, wok$partMaxima);
    }

    @Inject(method = "getTurretMaxHealth()F", at = @At("RETURN"), cancellable = true)
    private void wok$turretMaximum(CallbackInfoReturnable<Float> callback) { wok$partMaximum(Part.TURRET, callback); }

    @Inject(method = "getLeftWheelMaxHealth()F", at = @At("RETURN"), cancellable = true)
    private void wok$leftMaximum(CallbackInfoReturnable<Float> callback) { wok$partMaximum(Part.LEFT_WHEEL, callback); }

    @Inject(method = "getRightWheelMaxHealth()F", at = @At("RETURN"), cancellable = true)
    private void wok$rightMaximum(CallbackInfoReturnable<Float> callback) { wok$partMaximum(Part.RIGHT_WHEEL, callback); }

    @Inject(method = "getMainEngineMaxHealth()F", at = @At("RETURN"), cancellable = true)
    private void wok$mainMaximum(CallbackInfoReturnable<Float> callback) { wok$partMaximum(Part.MAIN_ENGINE, callback); }

    @Inject(method = "getSubEngineMaxHealth()F", at = @At("RETURN"), cancellable = true)
    private void wok$subMaximum(CallbackInfoReturnable<Float> callback) { wok$partMaximum(Part.SUB_ENGINE, callback); }

    @Unique
    private void wok$partMaximum(Part part, CallbackInfoReturnable<Float> callback) {
        if (wok$definingHealth) return;
        float original = callback.getReturnValueF();
        float maximum = VehiclePartHealth.maximum((VehicleEntity) (Object) this, part, original);
        if (maximum != original) callback.setReturnValue(maximum);
    }

    @Inject(method = "setTurretHealth(F)V", at = @At("RETURN"))
    private void wok$checkTurretHealth(float health, CallbackInfo callback) {
        wok$updateTurretLock();
    }

    @Unique
    private void wok$updateTurretLock() {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (wok$readingOrientation || vehicle.m_9236_().f_46443_) return;
        boolean locked = VehicleComponents.turretDisabled(vehicle);
        if (locked == wok$sentTurretLock) return;
        wok$sentTurretLock = locked;
        if (locked) {
            // SBW's turret and barrel matrices already inherit the hull transform.
            vehicle.setTurretYRotO(vehicle.getTurretYRot());
            vehicle.setTurretXRotO(vehicle.getTurretXRot());
        }
        VehicleStateNetwork.updateTurret(vehicle, locked);
    }

    @Override
    public void wok$applyTurretLock(boolean locked, float yaw, float pitch) {
        if (locked && (!Float.isFinite(yaw) || !Float.isFinite(pitch))) return;
        wok$receivedTurretLock = locked;
        if (!locked) return;
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        wok$readingOrientation = true;
        try {
            vehicle.setTurretYRot(yaw);
            vehicle.setTurretXRot(pitch);
            vehicle.setTurretYRotO(yaw);
            vehicle.setTurretXRotO(pitch);
        } finally {
            wok$readingOrientation = false;
        }
    }

    @Unique
    private boolean wok$turretLocked(VehicleEntity vehicle) {
        return wok$receivedTurretLock || VehicleComponents.turretDisabled(vehicle);
    }

    @Redirect(method = "m_6075_()V", at = @At(value = "INVOKE",
        target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;travel()V"))
    private void wok$stopDrive(VehicleEntity vehicle) {
        if (!VehicleComponents.immobilized(vehicle)) {
            vehicle.travel();
            return;
        }
        // Intercept the virtual call to cover subclasses with their own travel logic.
        vehicle.setPower(0);
        vehicle.setDeltaRot(0);
        vehicle.m_20256_(VehicleComponents.stationaryMotion(vehicle, vehicle.m_20184_()));
    }

    @ModifyVariable(method = "m_6478_(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
        at = @At("HEAD"), argsOnly = true)
    private Vec3 wok$stopDisplacement(Vec3 requested) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        return VehicleComponents.immobilized(vehicle) ? VehicleComponents.stationaryMotion(vehicle, requested) : requested;
    }

    @ModifyVariable(method = {"setLeftWheelHealth(F)V", "setRightWheelHealth(F)V", "setMainEngineHealth(F)V",
        "setSubEngineHealth(F)V", "setTurretHealth(F)V"}, at = @At("HEAD"), argsOnly = true, require = 5, expect = 5)
    private float wok$clampPartHealth(float health) {
        return VehicleComponents.enabled((VehicleEntity) (Object) this) ? Math.max(0f, health) : health;
    }

    @Inject(method = "towedTick()V", at = @At("HEAD"), cancellable = true)
    private void wok$stopTowedMotion(CallbackInfo callback) {
        if (VehicleComponents.immobilized((VehicleEntity) (Object) this)) callback.cancel();
    }

    @Inject(method = {"adjustTurretAngle()V", "turretAutoAimFromVector(Lnet/minecraft/world/phys/Vec3;)V",
        "turretAutoAimFromUuid(Ljava/lang/String;Lnet/minecraft/world/entity/LivingEntity;)V"}, at = @At("HEAD"), cancellable = true)
    private void wok$stopTurretAim(CallbackInfo callback) {
        if (wok$turretLocked((VehicleEntity) (Object) this)) callback.cancel();
    }

    @Inject(method = {"m_7378_(Lnet/minecraft/nbt/CompoundTag;)V", "readSpawnData(Lnet/minecraft/network/FriendlyByteBuf;)V"},
        at = @At("HEAD"))
    private void wok$beginReadingOrientation(CallbackInfo callback) {
        wok$readingOrientation = true;
    }

    @Inject(method = "m_7378_(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("RETURN"))
    private void wok$restorePartMaxima(CompoundTag saved, CallbackInfo callback) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (!vehicle.m_9236_().f_46443_) wok$partMaxima = VehiclePartHealth.restore(vehicle, saved);
        wok$readingOrientation = false;
    }

    @Inject(method = "readSpawnData(Lnet/minecraft/network/FriendlyByteBuf;)V", at = @At("RETURN"))
    private void wok$endReadingOrientation(CallbackInfo callback) {
        wok$readingOrientation = false;
    }

    @Inject(method = "setTurretYRot(F)V", at = @At("HEAD"), cancellable = true)
    private void wok$lockTurretYaw(float yaw, CallbackInfo callback) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        // A full-turn normalization represents the same direction; SBW uses it inside tick loops.
        float current = vehicle.getTurretYRot();
        boolean normalized = yaw == current - 720f || yaw == current + 720f || (yaw - current) % 360f == 0f;
        if (!wok$readingOrientation && !normalized && wok$turretLocked(vehicle)) callback.cancel();
    }

    @Inject(method = "setTurretXRot(F)V", at = @At("HEAD"), cancellable = true)
    private void wok$lockTurretPitch(float pitch, CallbackInfo callback) {
        if (!wok$readingOrientation && wok$turretLocked((VehicleEntity) (Object) this)) callback.cancel();
    }
}
