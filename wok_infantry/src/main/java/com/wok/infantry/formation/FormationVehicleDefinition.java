package com.wok.infantry.formation;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import com.wok.infantry.configtransfer.CatalogArchive;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Logical vehicle option resolved by a later optional vehicle-mod adapter. */
public final class FormationVehicleDefinition {
    private String id = "vehicle";
    private String displayName = "Vehicle";
    private String entityId = "minecraft:pig";
    /** Absent in legacy catalogs. Gson omits the null so v1 archives still round-trip. */
    private String spawnEvent;
    /** Null follows the entity's default deployment type, including in pre-classification archives. */
    private String deploymentType;
    public static final String FORMATION_DEPLOY = "formation_deploy";
    public static final String COMMANDER_CALL = "commander_call";
    private double offsetX;
    private double offsetY;
    private double offsetZ;
    private float yaw;
    /** -1 disables automatic replenishment; non-negative values are server seconds. */
    private int replenishmentCooldownSeconds = -1;

    public FormationVehicleDefinition() {
    }

    public FormationVehicleDefinition(String id, String displayName, String entityId,
                                      double offsetX, double offsetY, double offsetZ, float yaw) {
        this(id, displayName, entityId, offsetX, offsetY, offsetZ, yaw, -1);
    }

    public FormationVehicleDefinition(String id, String displayName, String entityId,
                                      double offsetX, double offsetY, double offsetZ, float yaw,
                                      int replenishmentCooldownSeconds) {
        this.id = id;
        this.displayName = displayName;
        this.entityId = entityId;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
        this.yaw = yaw;
        this.replenishmentCooldownSeconds = replenishmentCooldownSeconds;
    }

    public String id() {
        return Objects.requireNonNullElse(id, "");
    }

    public String displayName() {
        return Objects.requireNonNullElse(displayName, id());
    }

    public String entityId() {
        return Objects.requireNonNullElse(entityId, "");
    }

    public double offsetX() {
        return offsetX;
    }

    public double offsetY() {
        return offsetY;
    }

    public double offsetZ() {
        return offsetZ;
    }

    public float yaw() {
        return yaw;
    }

    public int replenishmentCooldownSeconds() {
        return replenishmentCooldownSeconds;
    }

    public boolean automaticReplenishmentEnabled() {
        return !commanderCall() && replenishmentCooldownSeconds >= 0;
    }

    public static String revision(FormationVehicleDefinition vehicle) {
        if (vehicle == null) return "";
        return UUID.nameUUIDFromBytes(CatalogArchive.GSON
                .toJson(vehicle).getBytes(StandardCharsets.UTF_8)).toString();
    }

    public String spawnEvent() {
        return spawnEvent == null ? FORMATION_DEPLOY : spawnEvent;
    }

    public boolean commanderCall() {
        return COMMANDER_CALL.equals(spawnEvent);
    }

    public Optional<VehicleDeploymentType> configuredDeploymentType() {
        if (deploymentType == null) return Optional.empty();
        return VehicleDeploymentType.byId(deploymentType)
                .filter(type -> type != VehicleDeploymentType.LEGACY && type.id().equals(deploymentType));
    }

    public VehicleDeploymentType deploymentType() {
        return configuredDeploymentType().orElseGet(() -> VehicleDeploymentType.forEntity(entityId()));
    }

    /** LEGACY restores automatic classification and is omitted from the serialized catalog. */
    public FormationVehicleDefinition withDeploymentType(VehicleDeploymentType type) {
        var result = copy();
        result.deploymentType = type == VehicleDeploymentType.LEGACY ? null : Objects.requireNonNull(type).id();
        return result;
    }

    public FormationVehicleDefinition withEditorSettings(String name, String entity, int cooldown, boolean manual) {
        var result = copy();
        result.displayName = name;
        result.entityId = entity;
        result.replenishmentCooldownSeconds = cooldown;
        if (manual != commanderCall()) {
            result.spawnEvent = manual ? COMMANDER_CALL : FORMATION_DEPLOY;
        }
        return result;
    }

    public FormationVehicleDefinition withSpawnEvent(String event) {
        var result = copy();
        result.spawnEvent = event;
        return result;
    }

    public FormationVehicleDefinition copy() {
        var result = new FormationVehicleDefinition(id(), displayName(),
                entityId(), offsetX, offsetY, offsetZ, yaw, replenishmentCooldownSeconds);
        result.spawnEvent = spawnEvent;
        result.deploymentType = deploymentType;
        return result;
    }

    boolean normalize(String path, List<FormationConfigDiagnostic> diagnostics) {
        if (deploymentType != null && configuredDeploymentType().isEmpty()) {
            FormationValidation.add(diagnostics, FormationConfigDiagnostic.Kind.NORMALIZED,
                    path + ".deploymentType", "unknown deployment type cleared; using entity default");
            deploymentType = null;
        }
        if (!FORMATION_DEPLOY.equals(spawnEvent()) && !commanderCall()) {
            FormationValidation.add(diagnostics, FormationConfigDiagnostic.Kind.REMOVED_INVALID,
                    path + ".spawnEvent", "unknown vehicle spawn event");
            return false;
        }
        String normalizedId = FormationValidation.id(id, FormationValidation.MAX_ID_LENGTH);
        String normalizedEntityId = FormationValidation.entityId(entityId);
        double normalizedX = FormationValidation.offset(offsetX);
        double normalizedY = FormationValidation.offset(offsetY);
        double normalizedZ = FormationValidation.offset(offsetZ);
        float normalizedYaw = FormationValidation.yaw(yaw);
        if (normalizedId == null || normalizedEntityId == null
                || !Double.isFinite(normalizedX) || !Double.isFinite(normalizedY)
                || !Double.isFinite(normalizedZ) || !Float.isFinite(normalizedYaw)) {
            FormationValidation.add(diagnostics,
                    FormationConfigDiagnostic.Kind.REMOVED_INVALID, path,
                    "vehicle has an invalid id, entityId, offset, or yaw");
            return false;
        }
        if (!normalizedId.equals(id)) {
            FormationValidation.add(diagnostics, FormationConfigDiagnostic.Kind.NORMALIZED,
                    path + ".id", "vehicle id normalized to " + normalizedId);
        }
        if (!normalizedEntityId.equals(entityId)) {
            FormationValidation.add(diagnostics, FormationConfigDiagnostic.Kind.NORMALIZED,
                    path + ".entityId", "entityId normalized to " + normalizedEntityId);
        }
        if (Float.compare(normalizedYaw, yaw) != 0) {
            FormationValidation.add(diagnostics, FormationConfigDiagnostic.Kind.NORMALIZED,
                    path + ".yaw", "yaw normalized to [0, 360)");
        }
        id = normalizedId;
        entityId = normalizedEntityId;
        displayName = FormationValidation.displayName(displayName, id,
                path + ".displayName", diagnostics);
        offsetX = normalizedX;
        offsetY = normalizedY;
        offsetZ = normalizedZ;
        yaw = normalizedYaw;
        replenishmentCooldownSeconds = FormationValidation.clamp(
                replenishmentCooldownSeconds, -1,
                FormationDeployablePolicy.MAX_COOLDOWN_SECONDS,
                path + ".replenishmentCooldownSeconds", diagnostics);
        return true;
    }
}
