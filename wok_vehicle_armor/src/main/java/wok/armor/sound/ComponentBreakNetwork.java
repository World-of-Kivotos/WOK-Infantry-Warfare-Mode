package wok.armor.sound;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import wok.armor.WokArmor;

public final class ComponentBreakNetwork {
    public static final ResourceLocation SOUND = new ResourceLocation(WokArmor.ID, "component_break");
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(SOUND, () -> VERSION,
        NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));
    private static volatile Runnable clientReceiver = () -> {};

    private enum Trigger { PLAY }

    public static void register() {
        CHANNEL.messageBuilder(Trigger.class, 0, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((trigger, buffer) -> {})
            .decoder(buffer -> Trigger.PLAY)
            .consumerMainThread((trigger, context) -> clientReceiver.run())
            .add();
    }

    static void bindClient(Runnable receiver) {
        clientReceiver = receiver;
    }

    public static void send(ServerPlayer attacker) {
        if (attacker.f_8906_ != null && CHANNEL.isRemotePresent(attacker.f_8906_.f_9742_)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> attacker), Trigger.PLAY);
        }
    }

    private ComponentBreakNetwork() {}
}
