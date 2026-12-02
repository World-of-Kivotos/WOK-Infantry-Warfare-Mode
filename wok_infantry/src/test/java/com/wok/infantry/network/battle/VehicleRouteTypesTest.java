package com.wok.infantry.network.battle;

import com.wok.infantry.formation.VehicleDeploymentType;
import com.wok.infantry.formation.vehicle.VehicleReinforcements.Path;
import com.wok.infantry.formation.vehicle.VehicleReinforcements.Slot;
import com.wok.infantry.formation.vehicle.VehicleReinforcements.View;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;

class VehicleRouteTypesTest {
    @Test
    void exactRoutesTakePrecedenceOverLegacyAfterWireRoundTrip() {
        var heavy = new Slot("tank", "坦克", "", VehicleDeploymentType.HEAVY);
        var aircraft = new Slot("heli", "直升机", "", VehicleDeploymentType.AIRCRAFT);
        var fixed = new Slot("jet", "固定翼", "", VehicleDeploymentType.FIXED_WING);
        var legacy = new Path(UUID.randomUUID(), "旧基地", VehicleDeploymentType.LEGACY);
        var armor = new Path(UUID.randomUUID(), "北场", VehicleDeploymentType.HEAVY);
        var runway = new Path(UUID.randomUUID(), "北场", VehicleDeploymentType.FIXED_WING);
        var view = new View(UUID.randomUUID(), 4, "academy", "mixed", List.of(heavy, aircraft, fixed),
                List.of(legacy, armor, runway));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            VehicleRoutePackets.Show.encode(new VehicleRoutePackets.Show(view, ""), buffer);
            var restored = VehicleRoutePackets.Show.decode(buffer).view();
            assertEquals(view, restored);
            assertEquals(List.of(armor), restored.pathsFor(heavy));
            assertEquals(List.of(runway), restored.pathsFor(fixed));
            assertEquals(List.of(legacy), restored.pathsFor(aircraft));
            var twoTyped = new View(view.session(), 4, "academy", "mixed", view.slots(), List.of(armor, runway));
            assertEquals(List.of(), twoTyped.pathsFor(aircraft));
        } finally {
            buffer.release();
        }
    }
}
