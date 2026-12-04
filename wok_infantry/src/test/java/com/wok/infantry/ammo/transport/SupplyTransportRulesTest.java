package com.wok.infantry.ammo.transport;

import com.wok.infantry.config.InfantryServerConfig;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SupplyTransportRulesTest {
    @Test
    void largeCargoUsesTheNativeDragonRiseStationDeployer() {
        assertEquals(ResourceLocation.fromNamespaceAndPath(
                        "dragonrise_reforge", "ammo_supply_station"),
                SupplyCargoType.LARGE.itemId());
    }

    @Test
    void defaultVehicleListKeepsConfirmedCargoTypesAndCapacities() {
        assertEquals(Map.of(
                        ResourceLocation.fromNamespaceAndPath(
                                "superbwarfare", "truck"),
                        new SupplyTransportProfile(SupplyCargoType.LARGE, 3),
                        ResourceLocation.fromNamespaceAndPath(
                                "fcp", "man_hx58"),
                        new SupplyTransportProfile(SupplyCargoType.LARGE, 3),
                        ResourceLocation.fromNamespaceAndPath(
                                "fcp", "ural"),
                        new SupplyTransportProfile(SupplyCargoType.LARGE, 3),
                        ResourceLocation.fromNamespaceAndPath(
                                "fcp", "hmmwv_unarmored_unarmed"),
                        new SupplyTransportProfile(SupplyCargoType.MEDIUM, 2),
                        ResourceLocation.fromNamespaceAndPath(
                                "fcp", "hmmwv_armored_unarmed"),
                        new SupplyTransportProfile(SupplyCargoType.MEDIUM, 1),
                        ResourceLocation.fromNamespaceAndPath(
                                "dragonrise_reforge", "m1296"),
                        new SupplyTransportProfile(SupplyCargoType.MEDIUM, 1),
                        ResourceLocation.fromNamespaceAndPath("wok_vehicles", "marder_1a3"),
                        new SupplyTransportProfile(SupplyCargoType.MEDIUM, 1)),
                SupplyTransportRules.parse(
                        InfantryServerConfig.DEFAULT_SUPPLY_TRANSPORT_VEHICLES));
    }

    @Test
    void armedVariantsDoNotIssueCargo() {
        var profiles = SupplyTransportRules.parse(InfantryServerConfig.DEFAULT_SUPPLY_TRANSPORT_VEHICLES);
        assertFalse(profiles.containsKey(ResourceLocation.parse("fcp:man_hx58_mg3")));
        assertFalse(profiles.containsKey(ResourceLocation.parse("fcp:man_hx60")));
        assertFalse(profiles.keySet().stream().anyMatch(id ->
                id.getNamespace().equals("fcp") && id.getPath().startsWith("hmmwv_")
                        && id.getPath().contains("_m2")));
    }

    @Test
    void parsesVehicleProfilesAndUsesTheLastDuplicateEntry() {
        Map<ResourceLocation, SupplyTransportProfile> profiles =
                SupplyTransportRules.parse(List.of(
                        "superbwarfare:truck=large=3",
                        " addon:light_truck = medium = 2 ",
                        "superbwarfare:truck=medium=6"));

        assertEquals(2, profiles.size());
        assertEquals(new SupplyTransportProfile(SupplyCargoType.MEDIUM, 6),
                profiles.get(ResourceLocation.fromNamespaceAndPath(
                        "superbwarfare", "truck")));
        assertEquals(new SupplyTransportProfile(SupplyCargoType.MEDIUM, 2),
                profiles.get(ResourceLocation.fromNamespaceAndPath(
                        "addon", "light_truck")));
    }

    @Test
    void acceptsLegacyTwoPartEntriesAsLargeCargo() {
        assertEquals(Map.of(
                        ResourceLocation.fromNamespaceAndPath(
                                "legacy", "supply_truck"),
                        new SupplyTransportProfile(SupplyCargoType.LARGE, 4)),
                SupplyTransportRules.parse(List.of("legacy:supply_truck=4")));
    }

    @Test
    void rejectsMalformedIdsAndUnsafeCapacities() {
        assertFalse(SupplyTransportRules.isValidEntry("not an id=4"));
        assertFalse(SupplyTransportRules.isValidEntry(
                "superbwarfare:truck=medium=0"));
        assertFalse(SupplyTransportRules.isValidEntry(
                "superbwarfare:truck=medium=65"));
        assertFalse(SupplyTransportRules.isValidEntry(
                "superbwarfare:truck=small=2"));
        assertFalse(SupplyTransportRules.isValidEntry(
                "superbwarfare:truck=medium=many"));
        assertTrue(SupplyTransportRules.isValidEntry(
                "superbwarfare:truck=large=64"));

        assertEquals(Map.of(), SupplyTransportRules.parse(List.of(
                "not an id=4", "superbwarfare:truck=medium=0")));
    }
}
