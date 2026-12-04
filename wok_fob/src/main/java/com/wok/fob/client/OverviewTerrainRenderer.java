package com.wok.fob.client;

import com.wok.infantry.client.screen.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.client.event.ScreenEvent;
import java.lang.reflect.Method;
import java.util.*;

public final class OverviewTerrainRenderer {
    private static TerrainView layer;
    static {
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Closing e)->{
            if(layer!=null){layer.wokReleaseTerrain();layer=null;}
        });
    }

    // The core's layout records are package-private. Read their stable record accessors
    // once per class, keeping the plotted anchor (including asymmetric label margins).
    private static final ClassValue<Map<String,Method>> ACCESS=new ClassValue<>() {
        protected Map<String,Method> computeValue(Class<?> type) {
            Map<String,Method> methods=new HashMap<>();
            for(var field:type.getRecordComponents()){
                Method m=field.getAccessor();
                m.setAccessible(true);
                methods.put(field.getName(),m);
            }
            return methods;
        }
    };
    private static Object read(Object record,String key) {
        try{return ACCESS.get(record.getClass()).get(key).invoke(record);}
        catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }

    public static void draw(GuiGraphics g,Object plan) {
        List<?> points=(List<?>)read(plan,"points");
        if(points.isEmpty())return;
        UiRect well=(UiRect)read(plan,"well");
        UiRect area=new UiRect(well.left()+1,well.top()+1,well.right()-1,well.bottom()-1);
        if(area.isEmpty())return;
        Object pin=points.get(0),point=read(pin,"point");
        double scale=(double)read(plan,"scale");
        double x=(int)read(point,"x")+0.5+((area.left()+area.right())*0.5-(int)read(pin,"x"))/scale;
        double z=(int)read(point,"z")+0.5+((area.top()+area.bottom())*0.5-(int)read(pin,"y"))/scale;
        if(layer==null)layer=(TerrainView)(Object)new TacticalMapScreen();
        UiScale.enableScissor(g,area);
        try {
            layer.wokDrawTerrain(g,area,(ResourceLocation)read(point,"dimension"),x,z,scale);
            g.fill(area.left(),area.top(),area.right(),area.bottom(),0x85091529);
            for(Object placed:points) {
                UiRect b=(UiRect)read(placed,"label");
                if(!b.isEmpty())g.fill(b.left()-2,b.top()-1,b.right()+2,b.bottom()+1,0xdf0b1b32);
            }
        } finally {UiScale.disableScissor(g);}
    }
}
