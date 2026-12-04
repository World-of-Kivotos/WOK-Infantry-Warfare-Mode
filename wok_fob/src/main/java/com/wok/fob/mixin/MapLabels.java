package com.wok.fob.mixin;

import com.wok.fob.client.LabelBox;
import com.wok.fob.client.StationNames;
import com.wok.infantry.battle.BattleSnapshot;
import com.wok.infantry.client.map.TacticalMapPinPlanner.Plan;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import java.util.*;

@Pseudo
@Mixin(targets="com.wok.infantry.client.screen.TacticalMapScreen",remap=false)
abstract class MapLabels {
    @Shadow private int mapLeft,mapTop,mapRight,mapBottom;
    @Shadow private double screenX(double x){throw new AssertionError();}
    @Shadow private double screenY(double z){throw new AssertionError();}
    @Shadow private boolean insideMap(double x,double y){throw new AssertionError();}
    @Shadow private double mapGuiScale(){throw new AssertionError();}
    @Shadow private int mapPhysicalToLogical(int pixels){throw new AssertionError();}
    @Shadow private int mapTextLogicalWidth(String text){throw new AssertionError();}
    @Shadow private int mapStatusTagHeight(){throw new AssertionError();}
    @Shadow private void renderMapStatusTag(GuiGraphics g,String text,int x,int y,int accent){throw new AssertionError();}
    @Unique private final List<String> wokFobLabels=new ArrayList<>();

    // The planner retains input order, even when it moves a pin to clear another symbol.
    @Inject(method="planDeploymentPins",at=@At("RETURN"))
    private void wokFobCollect(BattleSnapshot snapshot,ResourceLocation dimension,List<?> markers,
                               UUID hovered,int artPx,CallbackInfoReturnable<List<Plan>> result) {
        wokFobLabels.clear();
        for(var point:snapshot.deployment().points()) {
            if(!dimension.equals(point.dimension()) || !insideMap(screenX(point.position().getX()+0.5),
                    screenY(point.position().getZ()+0.5)))continue;
            var name=StationNames.title(point.id());
            wokFobLabels.add(name==null ? null : name.getString());
        }
    }

    @Inject(method="renderDeploymentPins",at=@At("TAIL"))
    private void wokFobDraw(GuiGraphics g,List<Plan> pins,boolean over,int artPx,CallbackInfo ci) {
        if(!over || pins.isEmpty() || pins.size()!=wokFobLabels.size())return;
        double scale=mapGuiScale();
        int r=mapPhysicalToLogical(10*artPx), h=mapPhysicalToLogical(23*artPx);
        var bounds=new LabelBox(mapLeft+2,mapTop+2,mapRight-mapLeft-4,mapBottom-mapTop-4);
        List<LabelBox> occupied=new ArrayList<>();
        for(Plan pin:pins) {
            int x=(int)Math.round(pin.tipX()/scale), y=(int)Math.round(pin.tipY()/scale);
            int left=x-r, right=x+r;
            if(pin.badge()!=null) {
                var badge=pin.badge();
                left=Math.min(left,(int)Math.floor((badge.x()-badge.half()-2)/scale));
                right=Math.max(right,(int)Math.ceil((badge.x()+badge.half()+2)/scale));
            }
            occupied.add(new LabelBox(left,y-h,right-left,h+2));
        }
        for(int i=0;i<pins.size();i++) {
            String name=wokFobLabels.get(i);
            if(name==null)continue;
            int width=mapTextLogicalWidth(name)+2*mapPhysicalToLogical(6)+mapPhysicalToLogical(3);
            var tag=occupied.get(i).beside(width,mapStatusTagHeight(),bounds,occupied);
            occupied.add(tag);
            renderMapStatusTag(g,name,tag.cx(),tag.cy(),0xff72c5ff);
        }
    }
}
