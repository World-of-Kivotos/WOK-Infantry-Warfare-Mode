package wok.armor.hud;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import wok.armor.WokArmor;
import java.util.function.Consumer;

public final class RepairHudNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(WokArmor.ID, "repair_hud"), () -> VERSION,
        NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));
    private static volatile Consumer<RepairHudUpdate> clientReceiver = update -> {};

    public static void register() {
        CHANNEL.messageBuilder(RepairHudUpdate.class, 0, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(RepairHudUpdate::encode)
            .decoder(RepairHudUpdate::decode)
            .consumerMainThread((update, context) -> clientReceiver.accept(update))
            .add();
    }

    public static void bindClient(Consumer<RepairHudUpdate> receiver) {
        clientReceiver = receiver;
    }

    static void send(ServerPlayer player, RepairHudUpdate update) {
        if (player.f_8906_ != null && CHANNEL.isRemotePresent(player.f_8906_.f_9742_)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), update);
        }
    }

    private RepairHudNetwork() {}
}
