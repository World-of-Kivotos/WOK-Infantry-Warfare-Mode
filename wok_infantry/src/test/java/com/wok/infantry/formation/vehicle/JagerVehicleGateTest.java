package com.wok.infantry.formation.vehicle;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JagerVehicleGateTest {
    @Test void acceptsRegisteredFleetAndRejectsMissingVehicles() {
        var fleet = List.of("dragonrise_reforge:leopard2a4", "wok_vehicles:marder_1a3",
                "fcp:hmmwv_unarmored_unarmed", "fcp:hmmwv_armored_m2", "fcp:man_hx58")
                .stream().map(ResourceLocation::parse).toList();
        assertTrue(SuperbWarfareVehicleGate.resolve(true, fleet, id -> id).result().success());
        assertFalse(SuperbWarfareVehicleGate.resolve(true, fleet,
                id -> id.getNamespace().equals("wok_vehicles") ? null : id).result().success());
        assertFalse(SuperbWarfareVehicleGate.resolve(false, fleet, id -> id).result().success());
        assertFalse(SuperbWarfareVehicleGate.supportsEntity(ResourceLocation.parse("minecraft:pig")));
    }
}