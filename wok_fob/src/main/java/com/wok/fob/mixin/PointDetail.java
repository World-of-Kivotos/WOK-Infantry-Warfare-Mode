package com.wok.fob.mixin;

import com.wok.fob.client.StationNames;
import com.wok.infantry.client.screen.SquadBoardModel;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="com.wok.infantry.client.screen.DeploymentPagePainter",remap=false)
abstract class PointDetail {
    @Inject(method="detail",at=@At("HEAD"),cancellable=true)
    private static void wokFobDetail(SquadBoardModel.PointRow row, CallbackInfoReturnable<Component> result) {
        if(StationNames.title(row.point().id())!=null)
            result.setReturnValue(Component.translatable("wok_fob.detail"));
    }
}
