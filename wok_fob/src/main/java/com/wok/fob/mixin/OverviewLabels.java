package com.wok.fob.mixin;

import com.wok.fob.client.OverviewSpace;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;

@Pseudo
@Mixin(targets="com.wok.infantry.client.screen.DeploymentPointMap",remap=false)
abstract class OverviewLabels {
    @Inject(method="hits",at=@At("RETURN"),cancellable=true)
    private static void wokFobRingSpace(int[] box,List<int[]> occupied,CallbackInfoReturnable<Boolean> result) {
        if(result.getReturnValue() && !OverviewSpace.overlaps(box,occupied))result.setReturnValue(false);
    }
}
