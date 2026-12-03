package wok.armor;

import com.atsuishio.superbwarfare.data.vehicle.subdata.PartHealth;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public final class VehiclePartHealth {
    private static final String SAVED_LIMITS = "wok_armor_part_maxima";

    public enum Part {
        TURRET("turret", "TurretHealth"),
        LEFT_WHEEL("leftWheel", "LeftWheelHealth"),
        RIGHT_WHEEL("rightWheel", "RightWheelHealth"),
        MAIN_ENGINE("mainEngine", "MainEngineHealth"),
        SUB_ENGINE("subEngine", "SubEngineHealth");

        private final String key;
        private final String savedHealth;
        Part(String key, String savedHealth) {
            this.key = key;
            this.savedHealth = savedHealth;
        }

        public String key() { return key; }

        private float maximum(VehicleEntity vehicle) {
            return switch (this) {
                case TURRET -> vehicle.getTurretMaxHealth();
                case LEFT_WHEEL -> vehicle.getLeftWheelMaxHealth();
                case RIGHT_WHEEL -> vehicle.getRightWheelMaxHealth();
                case MAIN_ENGINE -> vehicle.getMainEngineMaxHealth();
                case SUB_ENGINE -> vehicle.getSubEngineMaxHealth();
            };
        }

        private float health(VehicleEntity vehicle) {
            return switch (this) {
                case TURRET -> vehicle.getTurretHealth();
                case LEFT_WHEEL -> vehicle.getLeftWheelHealth();
                case RIGHT_WHEEL -> vehicle.getRightWheelHealth();
                case MAIN_ENGINE -> vehicle.getMainEngineHealth();
                case SUB_ENGINE -> vehicle.getSubEngineHealth();
            };
        }

        private void setHealth(VehicleEntity vehicle, float health) {
            switch (this) {
                case TURRET -> vehicle.setTurretHealth(health);
                case LEFT_WHEEL -> vehicle.setLeftWheelHealth(health);
                case RIGHT_WHEEL -> vehicle.setRightWheelHealth(health);
                case MAIN_ENGINE -> vehicle.setMainEngineHealth(health);
                case SUB_ENGINE -> vehicle.setSubEngineHealth(health);
            }
        }

        private float nativeMaximum(PartHealth partHealth) {
            return switch (this) {
                case TURRET -> partHealth.getTurret();
                case LEFT_WHEEL -> partHealth.getLeftWheel();
                case RIGHT_WHEEL -> partHealth.getRightWheel();
                case MAIN_ENGINE -> partHealth.getMainEngine();
                case SUB_ENGINE -> partHealth.getSubEngine();
            };
        }
    }

    public static final List<Part> PARTS = List.of(Part.values());

    public static float maximum(VehicleEntity vehicle, Part part, float original) {
        if (vehicle.m_9236_().f_46443_) {
            return VehicleStateNetwork.clientMaximum(DamageEngine.id(vehicle), part, original);
        }
        Profiles profiles = WokArmor.profiles(vehicle.m_20194_());
        if (profiles == null || !profiles.enabled) return original;
        Profiles.Vehicle profile = profiles.vehicles.get(DamageEngine.id(vehicle));
        return profile == null ? original : profile.partHealth().getOrDefault(part, original);
    }

    public static float[] currentMaxima(VehicleEntity vehicle) {
        float[] result = new float[PARTS.size()];
        for (Part part : PARTS) result[part.ordinal()] = part.maximum(vehicle);
        return result;
    }

    public static void refresh(VehicleEntity vehicle, float[] previous, boolean initializing) {
        for (Part part : PARTS) {
            int index = part.ordinal();
            float next = part.maximum(vehicle);
            float old = previous[index];
            if (Float.compare(next, old) == 0) continue;
            previous[index] = next;
            part.setHealth(vehicle, initializing ? next : rescale(part.health(vehicle), old, next));
        }
    }

    public static float[] restore(VehicleEntity vehicle, CompoundTag saved) {
        float[] current = currentMaxima(vehicle);
        CompoundTag limits = saved.m_128469_(SAVED_LIMITS);
        for (Part part : PARTS) {
            if (!saved.m_128425_(part.savedHealth, Tag.f_178206_)) continue;
            float next = current[part.ordinal()];
            float old = limits.m_128425_(part.key, Tag.f_178206_) ? limits.m_128457_(part.key) : Float.NaN;
            if (!Float.isFinite(old) || old < 0) old = part.nativeMaximum(vehicle.computed().getPartHealth());
            if (Float.compare(old, next) != 0) {
                // Use the serialized HP before any native normalization of the saved value.
                part.setHealth(vehicle, rescale(saved.m_128457_(part.savedHealth), old, next));
            }
        }
        return current;
    }

    public static void save(CompoundTag destination, float[] maxima) {
        CompoundTag limits = new CompoundTag();
        for (Part part : PARTS) limits.m_128350_(part.key, maxima[part.ordinal()]);
        destination.m_128365_(SAVED_LIMITS, limits);
    }

    static float rescale(float health, float before, float after) {
        if (!(health > 0) || !(after > 0)) return 0;
        double fraction = before > 0 ? Math.min(1d, (double) health / before) : 0;
        float value = (float) (fraction * after);
        return fraction < 1 && value == after ? Math.nextDown(after) : value;
    }

    private VehiclePartHealth() {}
}
