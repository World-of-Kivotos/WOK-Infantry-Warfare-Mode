package com.wok.infantry.network.battle;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VehicleEditPacketTest {
    @Test void codecDistinguishesPreservedAutomaticAndExplicitClassifications() {
        for (String selection : new String[]{null, "", "light", "heavy", "aircraft", "fixed_wing"}) {
            var edit = new VehicleRoutePackets.Edit("red", "armor", "vehicle_1", "", "载具",
                    "fcp:new_model", 720, true, false, selection);
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                VehicleRoutePackets.Edit.encode(edit, buffer);
                assertEquals(edit, VehicleRoutePackets.Edit.decode(buffer));
                assertEquals(0, buffer.readableBytes());
            } finally {
                buffer.release();
            }
        }
    }
}
