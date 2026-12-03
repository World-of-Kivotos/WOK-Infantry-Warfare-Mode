package wok.armor.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleEffectUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import wok.armor.VehicleComponents;

@Mixin(value = VehicleEffectUtils.class, remap = false)
public abstract class PartRepairMixin {
    @ModifyConstant(method = "handlePartHealth", constant = @Constant(floatValue = 0.0025f), require = 5, expect = 5)
    private static float wok$repair(float original, VehicleEntity vehicle) {
        return VehicleComponents.enabled(vehicle) ? 0f : original;
    }

    @ModifyConstant(method = "handlePartHealth", constant = @Constant(doubleValue = 0.95d), require = 5, expect = 5)
    private static double wok$keepFailureUntilFull(double original, VehicleEntity vehicle) {
        // SBW clears damage flags when health is strictly greater than maxHealth times this factor.
        return VehicleComponents.enabled(vehicle) ? Math.nextDown(1d) : original;
    }

    @ModifyConstant(method = "handlePartHealth", constant = @Constant(doubleValue = 0.05d), require = 2, expect = 2)
    private static double wok$oneFailurePerLowHullPeriod(double threshold, VehicleEntity vehicle) {
        if (!VehicleComponents.enabled(vehicle)) return threshold;
        if (vehicle.m_9236_().f_46443_) return 0;
        // SBW used to zero these parts every tick below 5%, which would erase every torch stroke.
        return VehicleComponents.hullFailureThreshold(vehicle.getPersistentData(), vehicle.getHealth(),
            vehicle.getMaxHealth(), threshold);
    }
}
