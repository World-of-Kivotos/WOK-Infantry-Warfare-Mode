package com.wok.fob.mixin;

import com.wok.fob.client.*;
import com.wok.infantry.client.screen.UiRect;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Pseudo
@Mixin(targets="com.wok.infantry.client.screen.TacticalMapScreen",remap=false)
abstract class TerrainLayer implements TerrainView {
    @Shadow private int mapLeft,mapTop,mapRight,mapBottom;
    @Shadow private double centerWorldX,centerWorldZ,zoom;
    @Shadow private boolean terrainScreenActive;
    @Shadow private void tickTerrain(){throw new AssertionError();}
    @Shadow private void renderTerrain(GuiGraphics g){throw new AssertionError();}
    @Shadow private void invalidateTerrainRequests(){throw new AssertionError();}
    @Shadow private void releaseTerrainTextures(){throw new AssertionError();}
    @Shadow private ResourceLocation currentDimension(){throw new AssertionError();}
    @Unique private ResourceLocation wokOverviewDimension;

    @ModifyConstant(method="renderFooter",constant={
        @Constant(stringValue="screen.wok_infantry.map.terrain.initializing"),
        @Constant(stringValue="screen.wok_infantry.map.terrain.initializing_short")})
    private String wokLocalCaption(String key) {
        return key.endsWith("_short")?"wok_fob.surface.short":"wok_fob.surface";
    }
    // The deployment page owns a separate terrain cache. Reuse the core's provider,
    // zoom, tile budget and stale-callback handling without opening a second screen.
    public void wokDrawTerrain(GuiGraphics g,UiRect area,ResourceLocation dim,double x,double z,double scale) {
        mapLeft=area.left();mapRight=area.right();mapTop=area.top();mapBottom=area.bottom();
        centerWorldX=x;centerWorldZ=z;zoom=scale;
        wokOverviewDimension=dim;
        terrainScreenActive=true;
        tickTerrain();
        renderTerrain(g);
    }

    public void wokReleaseTerrain() {
        terrainScreenActive=false;
        invalidateTerrainRequests();
        releaseTerrainTextures();
    }

    @Inject(method="currentDimension",at=@At("HEAD"),cancellable=true)
    private void wokDimension(CallbackInfoReturnable<ResourceLocation> result) {
        if(wokOverviewDimension!=null)result.setReturnValue(wokOverviewDimension);
    }

    @Inject(method="renderTerrain",at=@At("HEAD"))
    private void wokLocalSurface(GuiGraphics g,CallbackInfo ci) {
        SurfaceTiles.draw(g,currentDimension(),mapLeft,mapTop,mapRight,mapBottom,centerWorldX,centerWorldZ,zoom);
    }
}
