package dev.industrialoc;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Private desktop decorations. Only the local texture is changed, never the
 * VGA memory, the save or a packet. The guest supplies its own fallback art. */
final class K9Icons {
   private static final int[] SIZES = {22,16,32,48};
   private static final int[] STEP = {0,52,74,86};
   private static final String[] NAMES = {"","doom","doom2","quake","plutonia","tnt"};
   private final int[][][] art = new int[6][4][];

   K9Icons(Path dir) {
      for (int id=1; id<=5; id++) {
         try {
            Path file=dir.resolve(NAMES[id]+".png");
            if (!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)
                  || !Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || Files.size(file)>2097152) continue;
            try (var input=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS);
                 var stream=new MemoryCacheImageInputStream(input)) {
               var reader=ImageIO.getImageReadersByFormatName("png").next();
               try {
                  reader.setInput(stream,true,true);
                  if (reader.getWidth(0)>1024 || reader.getHeight(0)>1024) continue;
                  BufferedImage src=reader.read(0);
                  for (int z=0;z<4;z++) {
                     int size=SIZES[z];
                     BufferedImage tile=new BufferedImage(size,size,BufferedImage.TYPE_INT_RGB);
                     var g=tile.createGraphics();
                     try {
                        g.drawImage(src.getScaledInstance(size,size,java.awt.Image.SCALE_AREA_AVERAGING),0,0,null);
                     } finally { g.dispose(); }
                     art[id][z]=tile.getRGB(0,0,size,size,null,0,size);
                  }
               } finally { reader.dispose(); }
            }
         } catch (IOException | RuntimeException ignored) { /* Optional local skin. */ }
      }
   }

   static int height(int h) { return Math.max(480,h); }
   static int width(int w,int h) { return Math.max(640,w*height(h)/Math.max(1,h)); }

   // Older guests use fixed columns. K9 publishes the logical canvas for
   // scaled output separately from the monitor's physical resolution.
   private static int canvas(PixelDisplay p) {
      if(p.palette.length!=256 || (p.palette[239]&0xffffff)!=0x4b3901)return 0;
      int size=p.palette[238]&0xffffff,w=size>>>12,h=size&4095;
      return w>=640 && w<=2160 && h>=480 && h<=1440 ? size : 0;
   }
   static int logicalWidth(PixelDisplay p) {
      int size=canvas(p);
      return size==0?width(p.w,p.h):size>>>12;
   }
   static int logicalHeight(PixelDisplay p) {
      int size=canvas(p);
      return size==0?height(p.h):size&4095;
   }

   // Built-ins and host applications share the same bottom-up rail.
   static int guestRail(PixelDisplay p){
      if(p.palette.length!=256||(p.palette[206]&0xffff00)!=0x4b3000)return 0;
      return p.palette[206]&255;
   }
   static int spacing(PixelDisplay p,int mask){
      int count=Integer.bitCount(mask&255)+p.guiText.func_74759_k("K9Apps").length;
      int available=logicalHeight(p)-75-33*(guestRail(p)&15);
      return Math.max(1,Math.min(33,available/Math.max(1,count)));
   }
   static int buttonY(PixelDisplay p,int mask,int index){
      return logicalHeight(p)-37-33*(guestRail(p)&15)-spacing(p,mask)*(index+1);
   }
   // Match only guest pixels belonging to this sprite. A covering window,
   // dropdown or dialog may hide part of the tile, even on a scaled desktop.
   private void tile(PixelDisplay p,int[] pixels,int first,int end,int left,int top,int id,int z) {
      int[] src=art[id==0?1:id][z];
      if(src==null)return;
      int size=SIZES[z],w=logicalWidth(p),h=logicalHeight(p),base=240+3*id;
      for(int row=Math.max(first,top*p.h/h);row<end;row++) {
         int y=row*h/p.h-top;
         if(y>=size)break;
         if(y<0)continue;
         for(int col=Math.max(0,left*p.w/w);col<p.w;col++){
            int x=col*w/p.w-left;
            if(x>=size)break;
            int i=row*p.w+col,color=p.pixels[i]&255;
            if(x>=0 && color>=base && color<base+3)pixels[i]=src[y*size+x];
         }
      }
   }

   void composite(PixelDisplay p,int[] rgba,int first,int limit,int mask) {
      if (p.f!=1 || p.w<=0 || p.h<=0) return;
      int w=logicalWidth(p),h=logicalHeight(p);
      int layout=p.palette.length==256 ? p.palette[255]&0xffffff : 0;
      int z=layout>>22;
      if(z>0) {
         if(canvas(p)!=0) {
            for(int i=211;i<238;i++){
               int pos=p.palette[i]&0xffffff;
               if(pos!=0)tile(p,rgba,first,limit,(pos>>>11)&4095,pos&2047,(pos>>>23)*3,z);
            }
         } else {
            int left=w-56-SIZES[z]/2;
            for(int y=15;y<h;y+=STEP[z]) {
               tile(p,rgba,first,limit,left,y,0,z);
               tile(p,rgba,first,limit,left,y,3,z);
            }
         }
         int x=layout>>11&2047,y=layout&2047;
         if(x>=34 && x+460<=w && y+326<=h) {
            tile(p,rgba,first,limit,x+24,y+84,1,3);
            tile(p,rgba,first,limit,x+244,y+84,2,3);
            tile(p,rgba,first,limit,x+24,y+169,4,3);
         }
      }
      for(int id=1;id<=6;id++)if((mask&(1<<id))!=0){
         int top=buttonY(p,mask,Integer.bitCount(mask&((1<<id)-1)));
         int extent=Math.min(30,spacing(p,mask));
         boolean on=(mask>>8)==id;
         int[] icon=id==6?null:art[id][0];
         for(int row=Math.max(first,top*p.h/h);row<limit;row++){
            int y=row*h/p.h-top;
            if(y<0)continue;
            if(y>=extent)break;
            y=y*30/extent;
            for(int col=0;col<p.w;col++){
               int x=col*w/p.w-2;
               if(x<0)continue;
               if(x>=30)break;
               int color=on?0xff18181c:0xff424248;
               if(x==0||y==0)color=on?0xff101014:0xff888890;
               else if(x==29||y==29)color=on?0xff888890:0xff101014;
               else if(on && x<3)color=0xffe7341a;
               else if(x>=4&&x<26&&y>=4&&y<26) {
                  if(icon!=null)color=icon[(y-4)*22+x-4];
                  else if(id==5){
                     color=(y>=10&&y<20)?0xffffc34c:(x%5==0?0xff460c19:0xff961427);
                     int letter=(x-7)/6;
                     if(x>=7&&x<24&&y>=12&&y<=17){
                        int u=(x-7)%6;
                        if(letter==1 ? u==0||u==4||u==(y-12)*4/5 : y==12&&u<5||u==2)color=0xff18181c;
                     }
                  }
                  else if(y>6 && y<23 && x>6 && x<23) {
                     color=id==3?0xff94542e:0xffa42514;
                     if(y>9 && y<20 && (x==14 || id==2 && x==17))color=0xffffe4b0;
                  }
               }
               if(!on && y==27 && x>=8 && x<22)color=0xffdfdfdf;
               rgba[row*p.w+col]=color;
            }
         }
      }
   }
}
