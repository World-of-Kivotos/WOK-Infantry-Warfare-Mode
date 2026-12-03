package wok.armor.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wok.armor.NativeDamageGate;

@Pseudo
@Mixin(targets = "frontline.combat.fcp.balance.VehicleArmor", remap = false)
public abstract class FcpVehicleArmorMixin {
    @Inject(method = "damage(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lnet/minecraft/world/damagesource/DamageSource;FF)F",
        at = @At("HEAD"), cancellable = true)
    private static void wok$keepSbwDamage(VehicleEntity vehicle, DamageSource source, float raw, float sbwDamage,
                                        CallbackInfoReturnable<Float> callback) {
        if (vehicle instanceof NativeDamageGate gate && gate.wok$usesNativeDamage(source)) {
            callback.setReturnValue(sbwDamage);
        }
    }
}
