import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

// Bake the print into the paintable UV regions shared by the original game variants.
class Bake {
 static int clamp(double x){return Math.min(255,Math.max(0,(int)Math.round(x)));}
 static int mirror(int n,int size){int k=n%(2*size);return k<size?k:2*size-1-k;}
 public static void main(String[] args)throws Exception{
  var tile=ImageIO.read(new File(args[0]));
  var base=ImageIO.read(new File(args[1]));
  var alt=ImageIO.read(new File(args[2]));
  int type=Integer.parseInt(args[3]),scale=type==1?3:4,period=new int[]{52,70,55}[type]*scale;
  var out=new BufferedImage(base.getWidth()*scale,base.getHeight()*scale,2);
  for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++){
   int u=x/scale,v=y/scale,c=base.getRGB(u,v),d=alt.getRGB(u,v);
   int r=c>>16&255,g=c>>8&255,b=c&255;
   boolean paint=c!=d && (c>>>24)>0;
   double shade=1;
   if(type==0){paint &= r==g && g==b && r>=24;shade=Math.pow(g/78.,.78);}
   if(type==1){paint &= g>=30 && r<135 && b<95;shade=(g+6.)/(r>g+8?72.:g-b<11?54.:g-r>=6?79.:90.);}
   if(type==2){paint &= r>g && g>b && r-g<48 && g>43;shade=Math.pow(g/135.,.9);}
   if(paint){
    int tx=mirror(x+37,period)*tile.getWidth()/period,ty=mirror(y+71,period)*tile.getHeight()/period;
    int t=tile.getRGB(tx,ty),tr=t>>16&255,tg=t>>8&255;
    int color=tg<44&&tr<45?0x212d22:tr>tg?0x604938:tg<87?0x344b37:0x798461;
    // Retain fine rain strokes at game mip levels.
    if((x%13==0)&&Math.floorMod(y+((x*37)%43),81)<10&&Math.floorMod(x/13+y/54,9)<5)shade*=.64;
    c=(c&0xff000000)|(clamp((color>>16)*shade)<<16)|(clamp((color>>8&255)*shade)<<8)|clamp((color&255)*shade);
   }
   out.setRGB(x,y,c);
  }
  ImageIO.write(out,"png",new File(args[4]));
 }
}