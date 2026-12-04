package com.wok.fob;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

@Mod("wok_fob")
public final class FobMod {
    public FobMod() {
        if (ModList.get().isLoaded("wok_infantry")) {
            MinecraftForge.EVENT_BUS.register(new Construction());
            MinecraftForge.EVENT_BUS.register(new StationSync());
            MinecraftForge.EVENT_BUS.register(new SurfaceSync());
        }
    }
}
