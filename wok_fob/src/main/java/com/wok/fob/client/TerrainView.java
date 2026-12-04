package com.wok.fob.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import com.wok.infantry.client.screen.UiRect;

public interface TerrainView {
    void wokDrawTerrain(GuiGraphics graphics, UiRect area, ResourceLocation dimension,
                        double centerX, double centerZ, double scale);
    void wokReleaseTerrain();
}
