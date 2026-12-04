package com.wok.fob.client;

import com.wok.infantry.client.screen.SquadScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid="wok_fob",value=Dist.CLIENT)
public final class StationNames {
    private static Map<UUID,Integer> numbers=Map.of();
    public static MutableComponent title(UUID id) {
        Integer n=numbers.get(id);
        return n==null ? null : Component.translatable("wok_fob.name",n);
    }
    public static void update(Map<UUID,Integer> next) {
        if(numbers.equals(next)) return;
        numbers=Map.copyOf(next);
        SurfaceTiles.pointsChanged();
        // The deployment overview caches laid-out strings when the page is opened.
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof SquadScreen screen) screen.resize(mc,screen.width,screen.height);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { numbers=Map.of(); }
}
