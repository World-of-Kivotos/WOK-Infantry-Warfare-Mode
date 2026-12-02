package com.wok.infantry.network.battle;

import com.wok.infantry.battle.ActionResult;
import com.wok.infantry.formation.vehicle.VehicleReinforcements;
import com.wok.infantry.formation.vehicle.VehicleReinforcements.Path;
import com.wok.infantry.formation.vehicle.VehicleReinforcements.Slot;
import com.wok.infantry.formation.vehicle.VehicleReinforcements.View;
import com.wok.infantry.battle.BattleRules;
import com.wok.infantry.server.FormationService;
import com.wok.infantry.server.LoadoutService;
import com.wok.infantry.client.screen.FormationVehicleScreen;
import com.wok.infantry.network.ServerRequestLimiter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import com.wok.infantry.formation.VehicleDeploymentType;

import java.util.UUID;
import java.util.function.Supplier;

public final class VehicleRoutePackets {
    private VehicleRoutePackets() {}

    public static void register(SimpleChannel channel) {
        channel.messageBuilder(EditFailure.class, 27, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((p,b) -> b.writeUtf(p.reason, 512)).decoder(b -> new EditFailure(b.readUtf(512)))
                .consumerMainThread(EditFailure::handle).add();
        channel.messageBuilder(Edit.class, 26, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Edit::encode).decoder(Edit::decode).consumerMainThread(Edit::handle).add();
        channel.messageBuilder(Open.class, 23, NetworkDirection.PLAY_TO_SERVER)
                .encoder((p,b) -> {}).decoder(b -> new Open()).consumerMainThread(Open::handle).add();
        channel.messageBuilder(Call.class, 24, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Call::encode).decoder(Call::decode).consumerMainThread(Call::handle).add();
        channel.messageBuilder(Show.class, 25, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Show::encode).decoder(Show::decode).consumerMainThread(Show::handle).add();
    }

    private static void reply(ServerPlayer player, String message) {
        var view = VehicleReinforcements.view(player);
        if (view != null) BattleNetwork.sendToPlayer(player, new Show(view, message));
        else player.sendSystemMessage(Component.literal(message.isEmpty() ? "当前无法呼叫载具增援" : message));
    }

    public record Edit(String faction, String formation, String slot, String expected, String name,
                       String entity, int cooldown, boolean manual, boolean delete, String deploymentType) {
        public Edit(String faction, String formation, String slot, String expected, String name,
                    String entity, int cooldown, boolean manual, boolean delete) {
            this(faction, formation, slot, expected, name, entity, cooldown, manual, delete, null);
        }

        static void encode(Edit p, FriendlyByteBuf b) {
            b.writeUtf(p.faction, 64); b.writeUtf(p.formation, 64); b.writeUtf(p.slot, 64);
            b.writeUtf(p.expected, 36); b.writeUtf(p.name, 40); b.writeUtf(p.entity, 128);
            b.writeInt(p.cooldown); b.writeBoolean(p.manual); b.writeBoolean(p.delete);
            b.writeNullable(p.deploymentType, (buf, value) -> buf.writeUtf(value, 16));
        }
        static Edit decode(FriendlyByteBuf b) {
            return new Edit(b.readUtf(64), b.readUtf(64), b.readUtf(64), b.readUtf(36),
                    b.readUtf(40), b.readUtf(128), b.readInt(), b.readBoolean(), b.readBoolean(),
                    b.readNullable(buf -> buf.readUtf(16)));
        }
        static void handle(Edit p, Supplier<NetworkEvent.Context> ctx) {
            var player = ctx.get().getSender();
            if (player == null || !player.hasPermissions(BattleRules.ADMIN_PERMISSION_LEVEL)
                    || !ServerRequestLimiter.allow(player, ServerRequestLimiter.Kind.ADMIN_MUTATION)) return;
            FormationService.get(player).ifPresent(service -> {
                var result = service.editVehicle(p.faction, p.formation, p.slot, p.expected, p.name, p.entity,
                        p.cooldown, p.manual, p.delete, p.deploymentType);
                if (result.success()) {
                    player.sendSystemMessage(Component.literal(result.message()));
                    LoadoutService.get(player).ifPresent(loadouts -> loadouts.openAdminScreen(player));
                } else {
                    BattleNetwork.sendToPlayer(player, new EditFailure(result.message()));
                }
            });
        }
    }

    private record EditFailure(String reason) {
        static void handle(EditFailure p, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                if (net.minecraft.client.Minecraft.getInstance().screen instanceof FormationVehicleScreen editor) {
                    editor.feedback(p.reason);
                }
            });
        }
    }

    public record Open() {
        static void handle(Open packet, Supplier<NetworkEvent.Context> ctx) {
            var player = ctx.get().getSender();
            if (ServerRequestLimiter.allow(player, ServerRequestLimiter.Kind.VEHICLE_ROUTE_OPEN)) reply(player, "");
        }
    }

    public record Call(UUID session, long generation, String faction, String formation, String slot, UUID path) {
        public Call(View view, String slot, UUID path) {
            this(view.session(), view.generation(), view.faction(), view.formation(), slot, path);
        }
        static void encode(Call p, FriendlyByteBuf b) {
            b.writeUUID(p.session); b.writeLong(p.generation);
            b.writeUtf(p.faction, 64); b.writeUtf(p.formation, 64); b.writeUtf(p.slot, 64); b.writeUUID(p.path);
        }
        static Call decode(FriendlyByteBuf b) {
            return new Call(b.readUUID(), b.readLong(), b.readUtf(64), b.readUtf(64), b.readUtf(64), b.readUUID());
        }
        static void handle(Call p, Supplier<NetworkEvent.Context> ctx) {
            var player = ctx.get().getSender();
            if (!ServerRequestLimiter.allow(player, ServerRequestLimiter.Kind.SUPPORT_ACTION)) return;
            ActionResult result = VehicleReinforcements.call(player, p.session, p.generation,
                    p.faction, p.formation, p.slot, p.path);
            reply(player, result.message());
        }
    }

    public record Show(View view, String feedback) {
        static void encode(Show p, FriendlyByteBuf b) {
            var v = p.view;
            b.writeUUID(v.session()); b.writeLong(v.generation());
            b.writeUtf(v.faction(), 64); b.writeUtf(v.formation(), 64);
            b.writeCollection(v.slots(), (buf, s) -> {
                buf.writeUtf(s.id(), 64); buf.writeUtf(s.name(), 40); buf.writeUtf(s.status(), 80); buf.writeEnum(s.type());
            });
            b.writeCollection(v.paths(), (buf, r) -> { buf.writeUUID(r.id()); buf.writeUtf(r.name(), 40); buf.writeEnum(r.type()); });
            b.writeUtf(p.feedback, 512);
        }
        static Show decode(FriendlyByteBuf b) {
            var session = b.readUUID(); long generation = b.readLong();
            String faction = b.readUtf(64), formation = b.readUtf(64);
            var slots = b.readCollection(FriendlyByteBuf.limitValue(java.util.ArrayList<Slot>::new, 64),
                    buf -> new Slot(buf.readUtf(64), buf.readUtf(40), buf.readUtf(80), buf.readEnum(VehicleDeploymentType.class)));
            var paths = b.readCollection(FriendlyByteBuf.limitValue(java.util.ArrayList<Path>::new, 64),
                    buf -> new Path(buf.readUUID(), buf.readUtf(40), buf.readEnum(VehicleDeploymentType.class)));
            return new Show(new View(session, generation, faction, formation, slots, paths), b.readUtf(512));
        }
        static void handle(Show p, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.wok.infantry.client.screen.VehicleReinforcementScreen.show(p));
        }
    }
}
