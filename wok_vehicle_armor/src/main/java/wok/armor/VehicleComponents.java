package wok.armor;

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.OBB;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import wok.armor.hud.RepairHudServer;

public final class VehicleComponents {
    static final int TRACK_REPAIR_TICKS = 20 * 20;
    static final int ENGINE_REPAIR_TICKS = 60 * 20;
    static final int TURRET_REPAIR_TICKS = 30 * 20;
    private static final String LOW_HULL_FAILURE = "wok_armor_low_hull_failure";
    private static final int LEFT_TRACK = 1;
    private static final int RIGHT_TRACK = 1 << 1;
    private static final int TURRET = 1 << 2;
    private static final int MAIN_ENGINE = 1 << 3;
    private static final int SUB_ENGINE = 1 << 4;

    private record RepairPulse(UUID target, OBB.Part part, long tick) {}
    private static final Map<Entity, RepairPulse> LAST_PULSE = new WeakHashMap<>();

    public static boolean enabled(VehicleEntity vehicle) {
        if (vehicle.m_9236_().f_46443_) return ArmorSettingsNetwork.clientEnabled();
        Profiles profiles = WokArmor.profiles(vehicle.m_20194_());
        return profiles != null && profiles.enabled;
    }

    public static boolean immobilized(VehicleEntity vehicle) {
        return enabled(vehicle) && !vehicle.isWreck() && (
            failed(vehicle.getLeftWheelHealth(), vehicle.getLeftWheelMaxHealth(), vehicle.getLeftWheelDamaged())
                || failed(vehicle.getRightWheelHealth(), vehicle.getRightWheelMaxHealth(), vehicle.getRightWheelDamaged())
                || failed(vehicle.getMainEngineHealth(), vehicle.getMainEngineMaxHealth(), vehicle.getMainEngineDamaged())
                || failed(vehicle.getSubEngineHealth(), vehicle.getSubEngineMaxHealth(), vehicle.getSubEngineDamaged()));
    }

    public static boolean turretDisabled(VehicleEntity vehicle) {
        return enabled(vehicle) && failed(vehicle.getTurretHealth(), vehicle.getTurretMaxHealth(), vehicle.getTurretDamaged());
    }

    static boolean failed(float health, float maximum, boolean destroyed) {
        return maximum > 0 && (health <= 0 || (destroyed && health < maximum));
    }

    public static int workingParts(VehicleEntity vehicle) {
        return workingPart(LEFT_TRACK, vehicle.getLeftWheelHealth(), vehicle.getLeftWheelMaxHealth(), vehicle.getLeftWheelDamaged())
            | workingPart(RIGHT_TRACK, vehicle.getRightWheelHealth(), vehicle.getRightWheelMaxHealth(), vehicle.getRightWheelDamaged())
            | workingPart(TURRET, vehicle.getTurretHealth(), vehicle.getTurretMaxHealth(), vehicle.getTurretDamaged())
            | workingPart(MAIN_ENGINE, vehicle.getMainEngineHealth(), vehicle.getMainEngineMaxHealth(), vehicle.getMainEngineDamaged())
            | workingPart(SUB_ENGINE, vehicle.getSubEngineHealth(), vehicle.getSubEngineMaxHealth(), vehicle.getSubEngineDamaged());
    }

    public static boolean lostWorkingPart(VehicleEntity vehicle, int workingBefore) {
        return brokePart(workingBefore, LEFT_TRACK, vehicle.getLeftWheelHealth())
            || brokePart(workingBefore, RIGHT_TRACK, vehicle.getRightWheelHealth())
            || brokePart(workingBefore, TURRET, vehicle.getTurretHealth())
            || brokePart(workingBefore, MAIN_ENGINE, vehicle.getMainEngineHealth())
            || brokePart(workingBefore, SUB_ENGINE, vehicle.getSubEngineHealth());
    }

    static int workingPart(int part, float health, float maximum, boolean destroyed) {
        return maximum > 0 && health > 0 && !failed(health, maximum, destroyed) ? part : 0;
    }

    static boolean brokePart(int workingBefore, int part, float health) {
        return (workingBefore & part) != 0 && health <= 0;
    }

    public static double hullFailureThreshold(CompoundTag state, float health, float maximum, double threshold) {
        if (health >= maximum * threshold) {
            state.m_128473_(LOW_HULL_FAILURE);
        } else if (state.m_128471_(LOW_HULL_FAILURE)) {
            return 0;
        } else {
            state.m_128379_(LOW_HULL_FAILURE, true);
        }
        return threshold;
    }

    public static Vec3 stationaryMotion(VehicleEntity vehicle, Vec3 input) {
        double falling = vehicle.getVehicleType() == VehicleType.BOAT && vehicle.m_20069_()
            ? 0 : Math.min(0, input.f_82480_);
        return new Vec3(0, falling, 0);
    }

    public static void repair(VehicleEntity vehicle, Entity user, Vec3 origin, Vec3 hit, long tick) {
        if (vehicle.isWreck()) return;
        ((VehicleStateAccess) vehicle).wok$refreshPartHealth();
        OBB.Part target = repairPart(vehicle.getOBBs(), origin, hit, vehicle.enableAABB());
        if (target == null) return;
        if (target != OBB.Part.WHEEL_LEFT && target != OBB.Part.WHEEL_RIGHT) target = OBB.Part.BODY;
        int activeTicks = countPulse(user, vehicle.m_20148_(), target, tick);
        if (activeTicks == 0) return;
        int damagedBefore = user instanceof ServerPlayer ? RepairHudServer.damagedParts(vehicle, target) : 0;
        if (target == OBB.Part.WHEEL_LEFT) {
            float current = vehicle.getLeftWheelHealth();
            float maximum = vehicle.getLeftWheelMaxHealth();
            float next = repairedHealth(current, maximum, activeTicks, TRACK_REPAIR_TICKS);
            vehicle.setLeftWheelDamaged(next < maximum && failed(current, maximum, vehicle.getLeftWheelDamaged()));
            vehicle.setLeftWheelHealth(next);
        } else if (target == OBB.Part.WHEEL_RIGHT) {
            float current = vehicle.getRightWheelHealth();
            float maximum = vehicle.getRightWheelMaxHealth();
            float next = repairedHealth(current, maximum, activeTicks, TRACK_REPAIR_TICKS);
            vehicle.setRightWheelDamaged(next < maximum && failed(current, maximum, vehicle.getRightWheelDamaged()));
            vehicle.setRightWheelHealth(next);
        } else {
            repairBody(vehicle, activeTicks);
        }
        if (user instanceof ServerPlayer player) RepairHudServer.note(player, vehicle, target, damagedBefore, tick);
    }

    private static void repairBody(VehicleEntity vehicle, int activeTicks) {
        float turret = vehicle.getTurretHealth(), turretMax = vehicle.getTurretMaxHealth();
        float main = vehicle.getMainEngineHealth(), mainMax = vehicle.getMainEngineMaxHealth();
        float sub = vehicle.getSubEngineHealth(), subMax = vehicle.getSubEngineMaxHealth();
        float nextTurret = repairedHealth(turret, turretMax, activeTicks, TURRET_REPAIR_TICKS);
        float nextMain = repairedHealth(main, mainMax, activeTicks, ENGINE_REPAIR_TICKS);
        float nextSub = repairedHealth(sub, subMax, activeTicks, ENGINE_REPAIR_TICKS);

        vehicle.setTurretDamaged(nextTurret < turretMax && failed(turret, turretMax, vehicle.getTurretDamaged()));
        vehicle.setMainEngineDamaged(nextMain < mainMax && failed(main, mainMax, vehicle.getMainEngineDamaged()));
        vehicle.setSubEngineDamaged(nextSub < subMax && failed(sub, subMax, vehicle.getSubEngineDamaged()));
        vehicle.setTurretHealth(nextTurret);
        vehicle.setMainEngineHealth(nextMain);
        vehicle.setSubEngineHealth(nextSub);
    }

    private static synchronized int countPulse(Entity user, UUID target, OBB.Part part, long now) {
        RepairPulse previous = LAST_PULSE.get(user);
        if (previous != null && previous.tick == now) return 0;
        boolean sameSpot = previous != null && previous.target.equals(target) && previous.part == part;
        int ticks = previous == null ? 1 : repairTicksBetween(previous.tick, now, sameSpot);
        LAST_PULSE.put(user, new RepairPulse(target, part, now));
        return ticks;
    }

    static int repairTicksBetween(long previous, long now, boolean sameSpot) {
        long elapsed = now - previous;
        if (elapsed == 0) return 0;
        // The 1200 RPM torch normally hits once per tick. Allow one tick of packet jitter on the same target.
        return sameSpot && elapsed == 2 ? 2 : 1;
    }

    static float repairedHealth(float current, float maximum, int activeTicks, int fullTicks) {
        if (maximum <= 0) return 0;
        double next = Math.max(0, current) + (double) maximum * activeTicks / fullTicks;
        // Native component health uses floats. Absorb rounding noise without rounding up a whole repair tick.
        double rounding = Math.ulp(maximum) * (fullTicks / 2.0 + 1);
        return next >= maximum - rounding ? maximum : (float) next;
    }

    static OBB.Part repairPart(List<OBB> boxes, Vec3 origin, Vec3 hit, boolean allowAabb) {
        Vector3d start = OBB.vec3ToVector3d(origin);
        Vector3d end = OBB.vec3ToVector3d(hit);
        Vector3d direction = new Vector3d(end).sub(start);
        if (direction.lengthSquared() <= 1e-10) return null;
        end.fma(1e-3, direction.normalize());

        OBB.Part closest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (OBB box : boxes) {
            if (box.part == OBB.Part.COLLISION || box.part == OBB.Part.INTERACTIVE || box.part == OBB.Part.EMPTY) continue;
            // AABB-only hits still need an actual OBB intersection to repair a track.
            var entry = box.clip(start, end);
            if (entry.isEmpty()) continue;
            double candidate = start.distanceSquared(entry.get());
            if (candidate < distance) {
                distance = candidate;
                closest = box.part;
            }
        }
        return closest == null && allowAabb ? OBB.Part.BODY : closest;
    }

    private VehicleComponents() {}
}
