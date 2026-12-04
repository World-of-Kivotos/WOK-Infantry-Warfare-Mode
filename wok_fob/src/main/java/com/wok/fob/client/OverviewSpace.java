package com.wok.fob.client;

import java.util.List;

public final class OverviewSpace {
    private OverviewSpace() {}

    // A main base draws a circle, not a filled square. Keep its central glyph and circumference clear.
    public static boolean overlaps(int[] box,List<int[]> occupied) {
        for(int[] other:occupied) {
            if(box[0]>=other[2] || box[2]<=other[0] || box[1]>=other[3] || box[3]<=other[1])continue;
            int size=other[2]-other[0];
            if(size<23 || size!=other[3]-other[1])return true;
            int cx=other[0]+size/2, cy=other[1]+size/2;
            if(box[0]<cx+10 && box[2]>cx-10 && box[1]<cy+10 && box[3]>cy-10)return true;
            int nearX=Math.max(0,Math.max(box[0]-cx,cx-box[2]));
            int nearY=Math.max(0,Math.max(box[1]-cy,cy-box[3]));
            int farX=Math.max(Math.abs(box[0]-cx),Math.abs(box[2]-cx));
            int farY=Math.max(Math.abs(box[1]-cy),Math.abs(box[3]-cy));
            int radius=size/2-1;
            if(Math.hypot(nearX,nearY)<=radius+2 && Math.hypot(farX,farY)>=radius-2)return true;
        }
        return false;
    }
}
