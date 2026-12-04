package com.wok.fob.mixin;

import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Pseudo
@Mixin(targets="com.wok.infantry.client.screen.SquadBoardText",remap=false)
abstract class DeploymentHints {
    // Keep the core's compact text selection, regardless of the order of mod language packs.
    @ModifyVariable(method="all",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private static String[] wokFobHints(String[] keys) {
        if(keys.length==0)return keys;
        String prefix="screen.wok_infantry.squad_board.";
        if(!keys[0].equals(prefix+"points.note_waiting") && !keys[0].equals(prefix+"rules.point_beacon"))return keys;
        String[] result=keys.clone();
        for(int i=0;i<result.length;i++) {
            if(!result[i].endsWith("_tiny2"))result[i]="wok_fob."+result[i].substring(prefix.length());
        }
        return result;
    }
}
