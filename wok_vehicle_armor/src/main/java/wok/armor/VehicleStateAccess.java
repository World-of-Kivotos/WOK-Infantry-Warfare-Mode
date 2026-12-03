package wok.armor;

public interface VehicleStateAccess {
    void wok$refreshPartHealth();
    void wok$applyTurretLock(boolean locked, float yaw, float pitch);
}
