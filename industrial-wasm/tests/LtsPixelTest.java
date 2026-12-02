package dev.industrialoc;
import java.io.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public class LtsPixelTest {
    static int pixel(PixelGpu gpu,int x,int y){
        int i=2*(y*gpu.width+x);return (gpu.front[i]&255)|((gpu.front[i+1]&255)<<8);
    }
    static PixelGpu frame(CaseWasm vm){
        NBTTagCompound state=vm.scanout();if(state==null)throw new AssertionError("Missing scanout "+vm.terminal());
        PixelGpu gpu=new PixelGpu(state,PixelGpu.T4_BYTES);
        if(gpu.width!=1280 || gpu.height!=720 || gpu.format!=2)throw new AssertionError("Wrong mode");
        return gpu;
    }
    public static void main(String[] args)throws Exception{
        for(int size=-1;size<=4;size++)for(int density=1;density<=2;density++){
            int w=TerminalGlyphs.width(size)*density,h=TerminalGlyphs.height(size)*density;
            byte[] bar=TerminalGlyphs.mask((char)0x2550,size,density),side=TerminalGlyphs.mask((char)0x2502,size,density);
            for(boolean left:new boolean[]{true,false}){
                byte[] corner=TerminalGlyphs.mask((char)(left?0x2552:0x2555),size,density);
                for(int y=0;y<h;y++)if(corner[y*w+(left?w-1:0)]!=bar[y*w])throw new AssertionError("Horizontal seam");
                for(int x=0;x<w;x++)if(corner[(h-1)*w+x]!=side[x])throw new AssertionError("Vertical seam");
            }
        }
        Bootstrap.register();String dir=args[0];
        InstallationCD lua=new InstallationCD(new FileInputStream(dir+"/lua551.iso"));
        InstallationCD lts=new InstallationCD(new FileInputStream(dir+"/openos-lts.iso"));
        ItemStack disk=new ItemStack(new BootDrive());
        BootDrive.commit(disk,lts.run("install",1,0,lua.run("install",1,0,new byte[0],false).writes,true).writes);
        final int[] scale={2};GraphicsTest.Hardware hw=new GraphicsTest.Hardware(){public IocClock clock(long up){IocClock c=super.clock(up);c.pixelScale=scale[0];c.pixelHeading="Lua 5.5.1";return c;}};CaseWasm vm=new CaseWasm();
        try{
            vm.hardware=hw;vm.coldBootDisk(BootDrive.read(disk,0),1);vm.bindDrive(disk);vm.power();
            PeripheralConsoleTest.await(vm,"/home #");PixelGpu gpu=frame(vm);
            for(int size:new int[]{2,4,1,0,-1,2}){
                scale[0]=size;
                long deadline=System.nanoTime()+10_000_000_000L;
                String title="Lua 5.5.1 / Ctrl+1 BIOS  Ctrl+2 smaller  Ctrl+3 larger";
                boolean matched=false;
                while(!matched && System.nanoTime()<deadline){
                    vm.tick();Thread.sleep(5);gpu=frame(vm);matched=true;
                    int w=TerminalGlyphs.width(size),h=TerminalGlyphs.height(size);
                    for(int x=0;x<900 && matched;x++)for(int y=0;y<h && matched;y++){
                        int col=x/w;
                        int alpha=col<title.length()?TerminalGlyphs.mask(title.charAt(col),size)[y*w+x%w]&255:0;
                        matched=pixel(gpu,x,4+y)==TerminalGlyphs.blend(0xffffff,0,alpha);
                    }
                }
                if(!matched)throw new AssertionError("Wrong heading at scale "+size);
            }
            int gray=0;for(int i=0;i<gpu.front.length;i+=2){
                int p=(gpu.front[i]&255)|((gpu.front[i+1]&255)<<8);
                if(p!=0 && p!=65535 && (p>>11)==(p&31))gray++;
            }
            if(gray<40)throw new AssertionError("No antialiased edges");
            vm.paste("lua\n");PeripheralConsoleTest.await(vm,"lua>");
            vm.paste("g=require('iocgraphics'); assert(g.begin() and g.pixel(1279,719,0xff00ff) and g.present())\n");
            long end=System.nanoTime()+10000000000L;boolean found=false;
            while(System.nanoTime()<end && vm.active()){vm.tick();Thread.sleep(2);if(pixel(frame(vm),1279,719)==0xf81f){found=true;break;}}
            if(!found)throw new AssertionError(vm.terminal());
            vm.paste("local function box(x,y,w,h,c) assert(console(76,(x<<16)|y,(w<<16)|h)==1 and console(77,c)==1) end;box(0,0,1280,720,0x001F);box(0,0,1280,8,65535);box(0,712,1280,8,65535);box(0,0,8,720,65535);box(1272,0,8,720,65535);box(480,348,320,24,0xFFE0);box(628,200,24,320,0xFFE0);assert(g.present());repeat local _,_,ch,k=require('event').pull('key_down') until ch==13 or k==28 or k==156; assert(g.terminal());print('ENTER_OK')\n");
            end=System.nanoTime()+10000000000L;boolean yellow=false;
            while(System.nanoTime()<end && vm.active()){vm.tick();Thread.sleep(2);if(pixel(frame(vm),640,360)==0xffe0){yellow=true;break;}}
            if(!yellow)throw new AssertionError("No yellow rectangle");
            PeripheralConsoleTest.press(vm,28,13);PeripheralConsoleTest.await(vm,"ENTER_OK\nlua>");
            vm.paste("assert(g.terminal());print('RESTORED')\n");PeripheralConsoleTest.await(vm,"RESTORED\nlua>");
            if(pixel(frame(vm),1279,719)!=0)throw new AssertionError("Graphics page retained");
            System.out.println("OpenOS LTS booted into 720p, rendered grayscale edge coverage, wrote pixel (1279,719) and restored its terminal.");
        }finally{vm.detach();}
    }
}
