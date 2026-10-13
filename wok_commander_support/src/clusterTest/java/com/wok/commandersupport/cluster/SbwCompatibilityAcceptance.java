package com.wok.commandersupport.cluster;

import com.wok.infantry.integration.sbw.SbwVehicleAmmoAdapter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.function.Consumer;

/** Runs against real production compatibility JARs; excluded from release artifacts. */
final class SbwCompatibilityAcceptance {
    static void run(ServerPlayer player, Consumer<String> log) {
        try {
            for (String mod : new String[]{"wok_infantry", "wok_body_health", "wok_vehicle_health",
                    "wok_infantry_armor", "wok_trauma", "wok_downed", "wok_capture_points", "wok_commander_support"}) {
                check(ModList.get().isLoaded(mod), "loaded " + mod, log);
            }
            String version = ModList.get().getModContainerById("superbwarfare").orElseThrow()
                    .getModInfo().getVersion().toString();
            boolean modern = version.startsWith("0.8.9.1");
            log.accept("SBW_COMPAT version=" + version);
            Class<?> bulletType = Class.forName("com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity");
            Entity bullet = (Entity) bulletType.getConstructor(Level.class).newInstance(player.level());
            ((Projectile) bullet).setOwner(player);
            if (!modern) bulletType.getMethod("shooter", Entity.class).invoke(bullet, player);
            Class<?> access = Class.forName("com.wok.bodyhealth.compat.sbw.SbwAccess");
            check((boolean) access.getMethod("ready", Entity.class).invoke(null, bullet), "projectile reflection ready", log);
            check(!(boolean) access.getMethod("isBeast", Entity.class).invoke(null, bullet), "normal projectile beast flag", log);
            check(access.getMethod("shooter", Entity.class).invoke(null, bullet) == player, "projectile shooter retained", log);
            check(Arrays.stream(bulletType.getDeclaredMethods()).anyMatch(m -> m.getName().contains("wokBodyHealth$proneHead")),
                    "prone hit detection mixin installed", log);
            if (modern) {
                bulletType.getMethod("setExplosionDamage", float.class).invoke(bullet, 17F);
                check((float) access.getMethod("explosionDamage", Entity.class).invoke(null, bullet) == 17F,
                        "modern explosive property resolved", log);
                // No explosion should be emitted during the early hit-detection stage.
                access.getMethod("explosionBullet", Entity.class, Vec3.class).invoke(null, bullet, new Vec3(200, 200, 200));
            }
            Object hit = access.getMethod("newEntityResult", Entity.class, Vec3.class, boolean.class, boolean.class)
                    .invoke(null, player, player.position(), true, false);
            check(hit != null, "segmented hit result constructed", log);
            Entity vehicle = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("superbwarfare:m_1a_2"))
                    .create(player.level());
            vehicle.setPos(140, 106, 60);
            vehicle.setNoGravity(true);
            player.serverLevel().addFreshEntity(vehicle);
            vehicle.tickCount = 200;
            check(SbwVehicleAmmoAdapter.isVehicle(vehicle), "core SBW vehicle bridge ready", log);
            var ammo = SbwVehicleAmmoAdapter.ammunition(vehicle);
            check(!ammo.isEmpty(), "native vehicle ammunition enumerated", log);
            check(SbwVehicleAmmoAdapter.insertPackages(ammo.get(0), 1) == 1, "core inserts ammunition package", log);
            if (modern) {
                check(number(vehicle,"getLeftWheelMaxHealth") == 100 && number(vehicle,"getRightWheelMaxHealth") == 100,
                        "unregistered vehicle retains native left/right maxima", log);
                check(number(vehicle,"getMainEngineMaxHealth") == 150 && number(vehicle,"getSubEngineMaxHealth") == 150,
                        "unregistered vehicle retains native main/sub engine maxima", log);
                Class<?> maxima = Class.forName("com.wok.vehiclehealth.integration.sbw.SbwPartHealth");
                check((float) maxima.getMethod("leftWheel", Object.class).invoke(null, vehicle) == 100F
                                && (float) maxima.getMethod("mainEngine", Object.class).invoke(null, vehicle) == 150F,
                        "immobilization adapter reads modern individual maxima", log);
            }
            float before = number(vehicle,"getHealth");
            vehicle.hurt(new net.minecraft.world.damagesource.DamageSource(
                    player.damageSources().generic().typeHolder(), bullet, player), 100F);
            log.accept("SBW_COMPAT hull_before=" + before + " after=" + number(vehicle,"getHealth"));
            check(number(vehicle,"getHealth") < before, "actual vehicle hurt invokes compatible damage computation", log);
            vehicle.discard();
            bullet.discard();
            log.accept("PASS SBW compatibility probes");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("SBW compatibility probe failed", e);
        }
    }
    private static float number(Entity entity, String name) throws ReflectiveOperationException {
        return ((Number) entity.getClass().getMethod(name).invoke(entity)).floatValue();
    }
    private static void check(boolean passed, String label, Consumer<String> log) {
        if (!passed) throw new IllegalStateException("SBW_COMPAT " + label);
        log.accept("PASS SBW_COMPAT " + label);
    }
}
