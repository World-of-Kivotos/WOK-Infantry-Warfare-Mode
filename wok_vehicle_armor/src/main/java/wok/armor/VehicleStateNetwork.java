package wok.armor;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import wok.armor.VehiclePartHealth.Part;

public final class VehicleStateNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(WokArmor.ID, "vehicle_state"), () -> VERSION,
        NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));
    private static volatile Map<String, Map<Part, Float>> clientLimits = Map.of();
    private static volatile Consumer<TurretLock> clientTurret = lock -> {};

    record Limits(Map<String, Map<Part, Float>> vehicles) {
        void encode(FriendlyByteBuf buffer) {
            buffer.m_236831_(vehicles, (out, id) -> out.m_130070_(id), (out, limits) -> {
                for (Part part : VehiclePartHealth.PARTS) out.writeFloat(limits.getOrDefault(part, 0f));
            });
        }

        static Limits decode(FriendlyByteBuf buffer) {
            return new Limits(Map.copyOf(buffer.m_236847_(FriendlyByteBuf::m_130277_, in -> {
                Map<Part, Float> limits = new EnumMap<>(Part.class);
                for (Part part : VehiclePartHealth.PARTS) {
                    float value = in.readFloat();
                    if (value != 0 && (!Float.isFinite(value) || value < 0)) throw new IllegalArgumentException("Invalid part maximum");
                    if (value > 0) limits.put(part, value);
                }
                return Map.copyOf(limits);
            })));
        }
    }

    record TurretLock(int id, UUID uuid, boolean locked, float yaw, float pitch) {
        void encode(FriendlyByteBuf buffer) {
            buffer.m_130130_(id);
            buffer.m_130077_(uuid);
            buffer.writeBoolean(locked);
            buffer.writeFloat(yaw);
            buffer.writeFloat(pitch);
        }

        static TurretLock decode(FriendlyByteBuf buffer) {
            return new TurretLock(buffer.m_130242_(), buffer.m_130259_(), buffer.readBoolean(), buffer.readFloat(), buffer.readFloat());
        }
    }

    static void register() {
        CHANNEL.messageBuilder(Limits.class, 0, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(Limits::encode).decoder(Limits::decode)
            .consumerMainThread((limits, context) -> clientLimits = limits.vehicles()).add();
        CHANNEL.messageBuilder(TurretLock.class, 1, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(TurretLock::encode).decoder(TurretLock::decode)
            .consumerMainThread((lock, context) -> clientTurret.accept(lock)).add();
    }

    static float clientMaximum(String vehicle, Part part, float original) {
        return clientLimits.getOrDefault(vehicle, Map.of()).getOrDefault(part, original);
    }

    static void sync(OnDatapackSyncEvent event) {
        Profiles profiles = WokArmor.profiles(event.getPlayerList().m_7873_());
        Map<String, Map<Part, Float>> limits = new HashMap<>();
        if (profiles != null && profiles.enabled) profiles.vehicles.forEach((id, profile) -> {
            if (!profile.partHealth().isEmpty()) limits.put(id, profile.partHealth());
        });
        Limits message = new Limits(Map.copyOf(limits));
        for (ServerPlayer player : event.getPlayers()) send(player, message);
    }

    public static void updateTurret(VehicleEntity vehicle, boolean locked) {
        if (!(vehicle.m_9236_() instanceof ServerLevel level)) return;
        TurretLock message = new TurretLock(vehicle.m_19879_(), vehicle.m_20148_(), locked, vehicle.getTurretYRot(), vehicle.getTurretXRot());
        for (ServerPlayer player : level.m_7726_().f_8325_.m_183262_(vehicle.m_146902_(), false)) send(player, message);
    }

    private static void send(ServerPlayer player, Object message) {
        if (player.f_8906_ != null && CHANNEL.isRemotePresent(player.f_8906_.f_9742_)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
        }
    }

    @Mod.EventBusSubscriber(modid = WokArmor.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientSetup {
        @SubscribeEvent
        public static void setup(FMLClientSetupEvent event) {
            clientTurret = lock -> {
                var level = Minecraft.m_91087_().f_91073_;
                if (level == null || !(level.m_6815_(lock.id()) instanceof VehicleEntity vehicle)
                        || !vehicle.m_20148_().equals(lock.uuid())) return;
                ((VehicleStateAccess) vehicle).wok$applyTurretLock(lock.locked(), lock.yaw(), lock.pitch());
            };
        }
    }

    @Mod.EventBusSubscriber(modid = WokArmor.ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        @SubscribeEvent
        public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
            clientLimits = Map.of();
        }
    }

    private VehicleStateNetwork() {}
}
