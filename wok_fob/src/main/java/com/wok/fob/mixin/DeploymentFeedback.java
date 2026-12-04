package com.wok.fob.mixin;

import com.wok.fob.StationSync;
import com.wok.infantry.battle.ActionResult;
import com.wok.infantry.deployment.DeploymentService;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.UUID;

@Pseudo
@Mixin(targets="com.wok.infantry.deployment.DeploymentService",remap=false)
abstract class DeploymentFeedback {
    @Inject(method="selectPoint",at=@At("RETURN"),cancellable=true)
    private void wokFobSelected(ServerPlayer player,UUID id,CallbackInfoReturnable<ActionResult> result) {
        if(!result.getReturnValue().success())return;
        int number=StationSync.number(player,id);
        if(number>0)result.setReturnValue(ActionResult.ok("已选择"+number+"号兵站"));
    }

    @Inject(method="deploy",at=@At("RETURN"),cancellable=true)
    private void wokFobDeployed(ServerPlayer player,CallbackInfoReturnable<ActionResult> result) {
        if(!result.getReturnValue().success())return;
        var service=(DeploymentService)(Object)this;
        int number=StationSync.number(player,service.viewFor(player).selectedPointId());
        if(number>0)result.setReturnValue(ActionResult.ok("已从"+number+"号兵站部署"));
    }
}
