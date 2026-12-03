package wok.armor.mixin;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.item.gun.special.RepairToolItem;
import com.atsuishio.superbwarfare.world.phys.EntityResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import wok.armor.VehicleComponents;

@Mixin(value = RepairToolItem.class, remap = false)
public abstract class RepairToolMixin {
    @Redirect(method = "onRayHitEntity", at = @At(value = "INVOKE",
        target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;heal(F)V"))
    private void wok$repairComponents(VehicleEntity vehicle, float amount, Entity shooter, ServerLevel level,
                                     GunData gun, EntityResult hit, Vec3 shootPosition, Vec3 shootDirection) {
        if (VehicleComponents.enabled(vehicle)) {
            VehicleComponents.repair(vehicle, shooter, shootPosition, hit.getHitPos(), level.m_46467_());
        } else {
            vehicle.heal(amount);
        }
    }
}
