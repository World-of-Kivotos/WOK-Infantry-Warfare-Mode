package com.wok.fob;

import com.wok.fob.client.LabelBox;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StationDisplayTest {
    @Test void baseRingKeepsItsOutlineAndCenterButAllowsInteriorLabels() {
        var ring=List.of(new int[]{9,9,192,192});
        assertFalse(com.wok.fob.client.OverviewSpace.overlaps(new int[]{73,154,127,163},ring));
        assertTrue(com.wok.fob.client.OverviewSpace.overlaps(new int[]{73,98,127,107},ring));
        assertTrue(com.wok.fob.client.OverviewSpace.overlaps(new int[]{73,183,127,192},ring));
    }
    @Test void numbersReuseOnlyVacancies() {
        Set<Integer> active=new HashSet<>();
        for(int n=1;n<=4;n++)assertTrue(active.add(Rules.firstFree(active)));
        active.remove(2);
        assertEquals(2,Rules.firstFree(active));
        assertEquals(Set.of(1,3,4),active);
        assertEquals(1,Rules.firstFree(Set.of()));
    }

    @Test void labelsStayInsideBothMapSizesAndClearTheirPins() {
        for(int w:new int[]{182,720}){
            var viewport=new LabelBox(0,0,w,152);
            for(int x:new int[]{0,w/2,w-16})for(int y:new int[]{0,68,130}){
                var pin=new LabelBox(x,y,16,22);
                var label=pin.beside(42,16,viewport,List.of(pin));
                assertTrue(label.x()>=0 && label.x()+label.w()<=w);
                assertTrue(label.y()>=0 && label.y()+label.h()<=152);
                assertTrue(label.x()>=x+16 || label.x()+42<=x || label.y()>=y+22 || label.y()+16<=y);
            }
        }
    }
    @Test void nearbyStationsUseDifferentLabelSlots() {
        var a=new LabelBox(60,40,18,24);
        var b=new LabelBox(60,65,18,24);
        var view=new LabelBox(0,0,200,150);
        var first=a.beside(52,26,view,List.of(a,b));
        var next=b.beside(52,26,view,List.of(a,b,first));
        assertTrue(Math.abs(first.cx()-next.cx())>=52 || Math.abs(first.cy()-next.cy())>=26);
    }
}
