package com.wok.infantry.stamina;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

final class BuffSpeed {
    private BuffSpeed() {}

    static void set(ServerPlayer player, UUID id, String name, double amount) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        var old = speed.getModifier(id);
        if (old != null && old.getAmount() == amount && amount != 0) return;
        if (old != null) speed.removeModifier(id);
        if (amount != 0) speed.addTransientModifier(new AttributeModifier(id, name, amount,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
}
