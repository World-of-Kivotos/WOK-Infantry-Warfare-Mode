package wok.armor.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import wok.armor.WokArmor;

@Mod.EventBusSubscriber(modid = WokArmor.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ComponentBreakSound {
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        ComponentBreakNetwork.bindClient(ComponentBreakSound::play);
    }

    private static void play() {
        Minecraft game = Minecraft.m_91087_();
        if (game.f_91074_ == null) return;
        game.m_91106_().m_120367_(new SimpleSoundInstance(ComponentBreakNetwork.SOUND, SoundSource.MASTER,
            1f, 1f, SoundInstance.m_235150_(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    private ComponentBreakSound() {}
}
