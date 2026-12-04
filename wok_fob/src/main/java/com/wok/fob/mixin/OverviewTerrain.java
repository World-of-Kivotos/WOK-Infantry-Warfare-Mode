package com.wok.fob.mixin;

import com.wok.fob.client.OverviewTerrainRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.wok.infantry.client.screen.DeploymentPointMap",remap=false)
abstract class OverviewTerrain {
    @Inject(method="render",at=@At(value="INVOKE",target="Lcom/wok/infantry/client/screen/TacticalDraw;well(Lnet/minecraft/client/gui/GuiGraphics;Lcom/wok/infantry/client/screen/UiRect;)V",shift=At.Shift.AFTER))
    private static void wokTerrain(GuiGraphics g,Font font,@Coerce Object plan,boolean locked,CallbackInfo ci) {
        OverviewTerrainRenderer.draw(g,plan);
    }
}
