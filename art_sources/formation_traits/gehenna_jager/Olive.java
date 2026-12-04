import java.io.File;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Build the game material at native UV resolution. Compare alternate finishes to mask painted panels. */
class Olive {
 static int channel(int value,double light){return Math.max(0,Math.min(255,(int)Math.round(value*light)));}
 public static void main(String[] args)throws Exception{
  var base=ImageIO.read(new File(args[0]));
  var alt=ImageIO.read(new File(args[1]));
  int type=Integer.parseInt(args[2]);
  var out=new BufferedImage(base.getWidth(),base.getHeight(),BufferedImage.TYPE_INT_ARGB);
  for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++){
   int c=base.getRGB(x,y),d=alt.getRGB(x,y);
   int r=c>>16&255,g=c>>8&255,b=c&255;
   boolean paint=c!=d && (c>>>24)>0;
   double light=1;
   if(type==0){paint &= r==g && g==b && r>=24;light=g/78.;}
   if(type==1){
    paint &= g>=25 && r<135 && b<95;
    // Remove the four original pattern colors while keeping local highlights and panel shadows.
    light=g/(r>g+8?67.:g-b<11?49.:g-r>=6?73.:84.);
   }
   if(type==2){paint &= r>g && g>b && r-g<48 && g>43;light=Math.pow(g/135.,1.4);}
   // HX58 uses the neutral paint variant as the shading map and Desert as a panel mask.
   if(type==3){light=Math.pow(g/76.,.76);}
   // Dominant FCP Green paint swatch, RGB 50,55,47.
   if(paint)c=(c&0xff000000)|(channel(50,light)<<16)|(channel(55,light)<<8)|channel(47,light);
   out.setRGB(x,y,c);
  }
  ImageIO.write(out,"png",new File(args[3]));
 }
}