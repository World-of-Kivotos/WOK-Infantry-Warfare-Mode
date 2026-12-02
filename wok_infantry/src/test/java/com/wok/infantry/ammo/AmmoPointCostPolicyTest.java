package com.wok.infantry.ammo;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

final class AmmoPointCostPolicyTest {
    @Test
    void intermediateRoundsCostOnePoint() {
        assertEquals(1, AmmoPointCostPolicy.pointsPerRound("pack:556x45"));
        assertEquals(1, AmmoPointCostPolicy.pointsPerRound("pack:545x39"));
        assertEquals(1, AmmoPointCostPolicy.pointsPerRound("pack:762x39"));
    }

    @Test
    void fullPowerRoundsCostThreePoints() {
        assertEquals(3, AmmoPointCostPolicy.pointsPerRound("pack:762x54r"));
        assertEquals(3, AmmoPointCostPolicy.pointsPerRound("pack:308_winchester"));
        assertEquals(3, AmmoPointCostPolicy.pointsPerRound("pack:762x51"));
        assertEquals(3, AmmoPointCostPolicy.pointsPerRound("vvp:item_12_7mm:@HeavyAmmo"));
    }

    @Test
    void explosiveRoundsCostFiftyPoints() {
        assertEquals(50, AmmoPointCostPolicy.pointsPerRound("pack:rpg_rocket"));
        assertEquals(50, AmmoPointCostPolicy.pointsPerRound("pack:40mm_grenade"));
        assertEquals(50, AmmoPointCostPolicy.pointsPerRound("superbwarfare:large_shell_he"));
        assertEquals(50, AmmoPointCostPolicy.pointsPerRound("vvp:shell_122mm"));
    }

    @Test
    void explosiveClassificationTakesPrecedence() {
        assertEquals(50, AmmoPointCostPolicy.pointsPerRound("pack:762x51_launcher_grenade"));
    }
    @Test
    void exactIdsOverrideBothGunAndVehiclePrices() {
        var prices = AmmoPointCostPolicy.fromEntries(List.of(
                " pack:556x45 = 7 ", "sbw:shell_he=18", "pack:556x45=9"));
        assertEquals(9, prices.cost(ResourceLocation.parse("pack:556x45")));
        assertEquals(1, prices.cost(ResourceLocation.parse("other:556x45")));
        assertEquals(18, prices.cost(ResourceLocation.parse("sbw:shell_he"), "shell:cannon"));
        assertEquals(50, prices.cost(ResourceLocation.parse("other:box"), "shell:cannon"));
    }

    @Test
    void invalidEntriesCannotDisplaceAValidPrice() {
        for (Object value : List.of("missing_namespace=9", "pack:=9", ":slug=9", "pack:slug=0",
                "pack:slug=-2", "pack:slug=1.5", "pack:slug=2147483648", "pack:slug=2=3", 7)) {
            assertFalse(AmmoPointCostPolicy.isValidEntry(value), value.toString());
        }
        var id = ResourceLocation.parse("pack:slug");
        assertEquals(8, AmmoPointCostPolicy.fromEntries(List.of("pack:slug=8", "pack:slug=0")).cost(id));
        assertEquals(1, AmmoPointCostPolicy.fromEntries(List.of()).cost(id));
        var high = AmmoPointCostPolicy.fromEntries(List.of("pack:slug=2147483647"));
        assertEquals(0, VehicleAmmoSupplyMath.plan(40, 20, high.cost(id), 1500, 64).packages());
    }
}
