package wok.armor;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

final class ArmorSettingsNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(WokArmor.ID + ":armor_settings"), () -> VERSION,
        NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));
    private static volatile boolean clientEnabled = true;

    private record Settings(boolean enabled) {}

    static void register() {
        CHANNEL.messageBuilder(Settings.class, 0, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((settings, buffer) -> buffer.writeBoolean(settings.enabled()))
            .decoder(buffer -> new Settings(buffer.readBoolean()))
            .consumerMainThread((settings, context) -> clientEnabled = settings.enabled())
            .add();
    }

    static boolean clientEnabled() {
        return clientEnabled;
    }

    static void sync(OnDatapackSyncEvent event) {
        var active = ArmorData.active(event.getPlayerList().m_7873_());
        if (active == null) return;
        Settings settings = new Settings(active.profiles().enabled);
        for (var player : event.getPlayers()) {
            if (player.f_8906_ != null && CHANNEL.isRemotePresent(player.f_8906_.f_9742_)) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), settings);
            }
        }
    }

    @Mod.EventBusSubscriber(modid = WokArmor.ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        @SubscribeEvent
        public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
            clientEnabled = true;
        }
    }

    private ArmorSettingsNetwork() {}
}
