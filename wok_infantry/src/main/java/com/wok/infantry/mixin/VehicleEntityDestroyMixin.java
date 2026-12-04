package com.wok.infantry.mixin;

import com.wok.infantry.ammo.AmmoSupplyService;
import com.wok.infantry.ammo.LargeSupplyStationDetonation;
import com.wok.infantry.WokInfantryMod;
import com.wok.infantry.formation.vehicle.FormationVehicleProvider;
import com.wok.infantry.formation.vehicle.VehiclePersistentData;
import com.wok.infantry.server.FormationService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks Superb Warfare's actual vehicle-destruction boundary. The pseudo target keeps the core
 * independently installable when Superb Warfare is absent, while the runtime entity-id check
 * limits the cinematic detonation to DragonRise's large ammunition station.
 */
@Pseudo
@Mixin(targets = "com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity",
        remap = false)
public abstract class VehicleEntityDestroyMixin implements FormationVehicleProvider.WreckState {
    // SBW can discard immediately or leave the wreck in the world. Both lose the slot now.
    @Inject(method = "destroy", at = @At("HEAD"), remap = false)
    private void wokInfantry$recordDestruction(CallbackInfo callback) {
        Entity vehicle = (Entity) (Object) this;
        if (vehicle.level() instanceof ServerLevel level && VehiclePersistentData.hasVehicleMarker(vehicle)) {
            FormationService.get(level.getServer()).ifPresent(service -> {
                var result = service.observeDestroyedVehicle(vehicle);
                if (!result.success()) {
                    WokInfantryMod.LOGGER.warn("Could not record vehicle loss {}: {}",
                            vehicle.getUUID(), result.message());
                }
            });
        }
    }

    @Inject(method = "destroy", at = @At("HEAD"), cancellable = true, remap = false)
    private void wokInfantry$igniteDestroyedAmmoStation(CallbackInfo callback) {
        Entity station = (Entity) (Object) this;
        if (!station.level().isClientSide() && AmmoSupplyService.isLargeStation(station)) {
            LargeSupplyStationDetonation.begin(station);
            // SBW would otherwise queue its own explosion immediately. Keep the zero-health
            // station visible during the warning burn; the staged effect removes it on the
            // authored primary-blast frame.
            callback.cancel();
        }
    }
}
