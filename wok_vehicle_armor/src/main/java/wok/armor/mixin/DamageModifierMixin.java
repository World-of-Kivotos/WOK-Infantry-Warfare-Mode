package wok.armor.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.damage.DamageModifier;
import com.atsuishio.superbwarfare.entity.vehicle.damage.DamageModify;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wok.armor.GlobalDamageCapture;

@Mixin(value = DamageModifier.class, remap = false)
public abstract class DamageModifierMixin {
    // SBW can encounter CUSTOM in either loop. The first CUSTOM input follows the global rules.
    @Redirect(method = "compute", at = @At(value = "INVOKE",
        target = "Lcom/atsuishio/superbwarfare/entity/vehicle/damage/DamageModify;compute(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)F"),
        require = 2, expect = 2, allow = 2)
    private float wok$captureBeforeCustom(DamageModify modify, Entity entity, DamageSource source, float damage) {
        if (modify.getType() == DamageModify.ModifyType.CUSTOM && entity instanceof GlobalDamageCapture capture) {
            capture.wok$captureGlobalDamage(source, damage);
        }
        return modify.compute(entity, source, damage);
    }

    @Inject(method = "compute", at = @At("RETURN"))
    private void wok$captureWithoutCustom(Entity entity, DamageSource source, float amount, CallbackInfoReturnable<Float> callback) {
        if (entity instanceof GlobalDamageCapture capture) {
            capture.wok$captureGlobalDamage(source, callback.getReturnValueF());
        }
    }
}
