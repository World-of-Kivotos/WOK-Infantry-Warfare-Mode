package wok.armor.mixin;

import com.atsuishio.superbwarfare.entity.mixin.OBBHitter;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModTags;
import com.atsuishio.superbwarfare.tools.OBB;
import com.tacz.guns.entity.EntityKineticBullet;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wok.armor.DamageEngine;
import wok.armor.GlobalDamageCapture;
import wok.armor.NativeDamageGate;
import wok.armor.VehicleComponents;
import wok.armor.VehicleStateAccess;
import wok.armor.sound.ComponentBreakNetwork;

@Mixin(value = VehicleEntity.class, remap = false)
public abstract class VehicleDamageMixin implements NativeDamageGate, GlobalDamageCapture {
    @Unique private static final String HURT = "m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z";
    @Unique private DamageSource wok$penetratedSource;
    @Unique private OBB.Part wok$taczPart;
    @Unique private int wok$workingPartsBeforeHit;
    @Unique private boolean wok$trackOnly;
    @Unique private boolean wok$suppressHullWrite;
    @Unique private DamageSource wok$globalDamageSource;
    @Unique private float wok$globalDamage = Float.NaN;

    @Inject(method = HURT, at = @At("HEAD"))
    private void wok$begin(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
        ((VehicleStateAccess) this).wok$refreshPartHealth();
        wok$penetratedSource = null;
        wok$taczPart = null;
        wok$workingPartsBeforeHit = 0;
        wok$trackOnly = false;
        wok$globalDamageSource = null;
        wok$globalDamage = Float.NaN;
    }

    // SBW has already checked immunity and friendly fire at this point.
    @Inject(method = HURT, at = @At(value = "INVOKE",
        target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;getDamageModifier()Lcom/atsuishio/superbwarfare/entity/vehicle/damage/DamageModifier;"), cancellable = true)
    private void wok$armor(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
        var decision = DamageEngine.evaluate((VehicleEntity) (Object) this, source, amount);
        if (decision != null && !decision.penetrated()) {
            callback.setReturnValue(false);
            return;
        }
        if (decision != null) {
            wok$penetratedSource = source;
            wok$taczPart = decision.taczPart();
        }
        wok$globalDamageSource = source;
    }

    @Override
    public void wok$captureGlobalDamage(DamageSource source, float damage) {
        if (wok$globalDamageSource == source && Float.isNaN(wok$globalDamage)) {
            wok$globalDamage = damage;
        }
    }

    @Override
    public boolean wok$usesNativeDamage(DamageSource source) {
        return wok$penetratedSource != null && wok$penetratedSource == source;
    }

    @Redirect(method = HURT, at = @At(value = "INVOKE",
        target = "Lcom/atsuishio/superbwarfare/entity/mixin/OBBHitter;sbw$getCurrentHitPart()Lcom/atsuishio/superbwarfare/tools/OBB$Part;"))
    private OBB.Part wok$resolvePart(OBBHitter hitter, DamageSource source, float amount) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        boolean enabled = !vehicle.m_9236_().f_46443_ && VehicleComponents.enabled(vehicle);
        if (enabled && source.m_7639_() instanceof ServerPlayer && !vehicle.isWreck()) {
            wok$workingPartsBeforeHit = VehicleComponents.workingParts(vehicle);
        }
        boolean direct = enabled && !DamageEngine.isBlast(source);
        if (source.m_7640_() instanceof EntityKineticBullet bullet) {
            OBB.Part traced = wok$taczPart;
            if (traced == null && direct && amount > 0 && Float.isFinite(amount)) {
                traced = DamageEngine.unconfiguredTaczTrack(vehicle, bullet);
            }
            wok$trackOnly = direct && DamageEngine.wheel(traced);
            return traced == null ? hitter.sbw$getCurrentHitPart() : traced;
        }
        OBB.Part part = hitter.sbw$getCurrentHitPart();
        wok$trackOnly = direct && DamageEngine.wheel(part);
        return part;
    }

    // SBW has applied component damage here, before the separate hull damage callback.
    @Redirect(method = HURT, at = @At(value = "INVOKE",
        target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;onHurt(FLnet/minecraft/world/entity/Entity;Z)V"))
    private void wok$handleHullDamage(VehicleEntity vehicle, float damage, Entity attacker, boolean feedback,
                                      DamageSource source, float rawDamage) {
        int workingBefore = wok$workingPartsBeforeHit;
        wok$workingPartsBeforeHit = 0;
        boolean trackOnly = wok$trackOnly;
        wok$trackOnly = false;
        float globalDamage = wok$globalDamageSource == source ? wok$globalDamage : Float.NaN;
        wok$globalDamageSource = null;
        if (source.m_269533_(ModTags.DamageTypes.BYPASSES_VEHICLE)) globalDamage = rawDamage;
        if (workingBefore != 0 && attacker instanceof ServerPlayer player
                && VehicleComponents.lostWorkingPart(vehicle, workingBefore)) {
            ComponentBreakNetwork.send(player);
        }
        var direction = trackOnly || !Float.isFinite(globalDamage) ? null : DamageEngine.hullDirection(vehicle, source);
        Player debugReceiver = null;
        if (direction != null) {
            damage = DamageEngine.scaleHullDamage(globalDamage, vehicle.getMaxHealth() + 1f, direction.multiplier());
            debugReceiver = vehicle.getDamageDebugResultReceiver();
        }
        float before = debugReceiver == null ? 0 : vehicle.getHealth();
        boolean previous = wok$suppressHullWrite;
        try {
            wok$suppressHullWrite = trackOnly;
            vehicle.onHurt(damage, attacker, feedback);
        } finally {
            wok$suppressHullWrite = previous;
        }
        if (debugReceiver != null) {
            debugReceiver.m_213846_(Component.m_237110_("debug.wok_vehicle_armor.hull_damage",
                String.format(Locale.ROOT, "%.2f", globalDamage), direction.face(), Double.toString(direction.multiplier()),
                String.format(Locale.ROOT, "%.2f", before - vehicle.getHealth())));
        }
    }

    @Redirect(method = "onHurt(FLnet/minecraft/world/entity/Entity;Z)V", at = @At(value = "INVOKE",
        target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;setHealth(F)V"))
    private void wok$writeHullHealth(VehicleEntity vehicle, float health) {
        if (!wok$suppressHullWrite) vehicle.setHealth(health);
    }

    @Inject(method = HURT, at = @At("RETURN"))
    private void wok$end(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
        wok$penetratedSource = null;
        wok$taczPart = null;
        wok$globalDamageSource = null;
    }
}
