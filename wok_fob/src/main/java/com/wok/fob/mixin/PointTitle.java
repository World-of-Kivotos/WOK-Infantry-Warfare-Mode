package com.wok.fob.mixin;

import com.wok.fob.client.StationNames;
import com.wok.infantry.deployment.DeploymentPoint;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="com.wok.infantry.client.screen.SquadBoardModel$PointRow",remap=false)
abstract class PointTitle {
    @Shadow public abstract DeploymentPoint point();

    @Inject(method="title",at=@At("HEAD"),cancellable=true)
    private void wokFobTitle(CallbackInfoReturnable<MutableComponent> result) {
        var title=StationNames.title(point().id());
        if(title!=null) result.setReturnValue(title);
    }
}
