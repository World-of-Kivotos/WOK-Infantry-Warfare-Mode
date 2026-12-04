package com.wok.fob.client;

import java.util.List;

/** Logical coordinates after the core has resolved overlapping map pins in physical pixels. */
public record LabelBox(int x,int y,int w,int h) {
    public int cx(){return x+w/2;}
    public int cy(){return y+h/2;}
    private int overlap(LabelBox b) {
        int dx=Math.min(x+w,b.x+b.w)-Math.max(x,b.x);
        int dy=Math.min(y+h,b.y+b.h)-Math.max(y,b.y);
        return Math.max(0,dx)*Math.max(0,dy);
    }
    public LabelBox beside(int width,int height,LabelBox viewport,List<LabelBox> occupied) {
        int best=Integer.MAX_VALUE;
        LabelBox choice=null;
        for(int step=0;step<6;step++) {
            int offset=(step+1)/2*(height+2)*(step%2==1 ? -1 : 1);
            for(int left:new int[]{x+w+2,x-width-2,cx()-width/2}) {
                int top=left==cx()-width/2 ? (step%2==0 ? y-height-2 : y+h+2) : cy()-height/2+offset;
                var b=new LabelBox(Math.max(viewport.x,Math.min(left,viewport.x+viewport.w-width)),
                        Math.max(viewport.y,Math.min(top,viewport.y+viewport.h-height)),width,height);
                int score=0;
                for(var other:occupied) score+=b.overlap(other);
                if(score==0)return b;
                if(score<best){best=score;choice=b;}
            }
        }
        return choice;
    }
}
