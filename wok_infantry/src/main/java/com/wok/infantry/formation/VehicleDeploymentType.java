package com.wok.infantry.formation;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public enum VehicleDeploymentType {
    LEGACY("legacy", "旧版通用"),
    LIGHT("light", "轻型载具"),
    HEAVY("heavy", "重型载具"),
    AIRCRAFT("aircraft", "飞行器"),
    FIXED_WING("fixed_wing", "固定翼");

    private static final List<VehicleDeploymentType> CONFIGURED = List.of(LIGHT, HEAVY, AIRCRAFT, FIXED_WING);
    private final String id;
    private final String displayName;

    VehicleDeploymentType(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public static List<VehicleDeploymentType> configuredTypes() { return CONFIGURED; }

    public static Optional<VehicleDeploymentType> byId(String id) {
        for (var type : values()) {
            if (type.id.equals(id)) return Optional.of(type);
        }
        return Optional.empty();
    }

    /** Old catalog entries use the bundled model classification until explicitly overridden. */
    public static VehicleDeploymentType forEntity(String entityId) {
        return entityId == null ? LEGACY : Defaults.BY_ENTITY.getOrDefault(entityId, LEGACY);
    }

    private static final class Defaults {
        private static final Map<String, VehicleDeploymentType> BY_ENTITY = readDefaults();

        private static Map<String, VehicleDeploymentType> readDefaults() {
            String path = "/assets/wok_infantry/vehicle_deployment_types.json";
            try (var input = Objects.requireNonNull(VehicleDeploymentType.class.getResourceAsStream(path), path);
                 var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                JsonObject groups = JsonParser.parseReader(reader).getAsJsonObject();
                Map<String, VehicleDeploymentType> result = new HashMap<>();
                for (var type : CONFIGURED) {
                    for (JsonElement member : groups.getAsJsonArray(type.id)) {
                        String id = member.getAsString();
                        if (result.put(id, type) != null) throw new IllegalStateException("Duplicate vehicle " + id);
                    }
                }
                return Map.copyOf(result);
            } catch (IOException e) {
                throw new IllegalStateException(path, e);
            }
        }
    }
}
