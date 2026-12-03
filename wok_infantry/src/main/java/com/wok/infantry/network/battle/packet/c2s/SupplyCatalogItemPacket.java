package com.wok.infantry.network.battle.packet.c2s;

import com.wok.infantry.ammo.AmmoSupplyService;
import com.wok.infantry.ammo.AmmoSupplyView;
import com.wok.infantry.network.ServerRequestLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record SupplyCatalogItemPacket(AmmoSupplyView.Target target, ResourceLocation itemId) {
    public static void encode(SupplyCatalogItemPacket packet, FriendlyByteBuf buffer) {
        buffer.writeByte(packet.target.kind().ordinal());
        buffer.writeLong(packet.target.value());
        buffer.writeResourceLocation(packet.itemId);
    }

    public static SupplyCatalogItemPacket decode(FriendlyByteBuf buffer) {
        int kindOrdinal = buffer.readUnsignedByte();
        AmmoSupplyView.TargetKind[] kinds = AmmoSupplyView.TargetKind.values();
        if (kindOrdinal >= kinds.length) {
            throw new IllegalArgumentException("Invalid ammo supply target kind");
        }
        AmmoSupplyView.Target target = new AmmoSupplyView.Target(kinds[kindOrdinal],
                buffer.readLong());
        ResourceLocation itemId = buffer.readResourceLocation();
        if (buffer.isReadable()) {
            throw new IllegalArgumentException("Unexpected catalog selection data");
        }
        return new SupplyCatalogItemPacket(target, itemId);
    }

    public static void handle(SupplyCatalogItemPacket packet,
                              Supplier<NetworkEvent.Context> contextSupplier) {
        ServerPlayer sender = contextSupplier.get().getSender();
        if (sender == null || sender.getServer() == null
                || !sender.getServer().isSameThread()
                || !ServerRequestLimiter.allow(sender,
                ServerRequestLimiter.Kind.DEPLOYMENT_ACTION)) {
            return;
        }
        AmmoSupplyService.supplyItem(sender, packet.target, packet.itemId);
    }
}
