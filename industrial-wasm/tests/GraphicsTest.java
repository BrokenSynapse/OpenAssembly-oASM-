package dev.industrialoc;

import java.nio.file.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;

public final class GraphicsTest {
    static class Hardware extends PeripheralConsoleTest.Fixture {
        public IocClock clock(long up){IocClock c=super.clock(up);c.videoBytes=PixelGpu.T4_BYTES;return c;}
    }
    static void waitPixel(CaseWasm vm,boolean changed)throws Exception{
        long end=System.nanoTime()+30_000_000_000L;
        while(vm.active()&&System.nanoTime()<end){
            vm.tick();Thread.sleep(2);
            NBTTagCompound n=vm.scanout();
            if(n==null || n.getInteger("Seq")<(changed?3:2))continue;
            PixelGpu gpu=new PixelGpu(n,PixelGpu.T4_BYTES);
            if(gpu.front==null || gpu.front.length!=64000)throw new AssertionError();
            for(int y=0;y<200;y++)for(int x=0;x<320;x++)
                if(gpu.front[y*320+x]!=(byte)(x^y))throw new AssertionError("DMA at "+x+","+y);
            if(changed && gpu.publishedPalette[0]!=0xffffff)throw new AssertionError("palette");
            return;
        }
        throw new AssertionError(vm.status()+" "+vm.terminal());
    }
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        PixelGpu absent=new PixelGpu(new NBTTagCompound(),0);
        if(absent.request(1,(320<<16)|200,1)!=0)throw new AssertionError("Absent GPU");
        PixelGpu gpu=new PixelGpu(new NBTTagCompound(),PixelGpu.T4_BYTES);
        if(gpu.request(1,(4096<<16)|400,4)!=0)throw new AssertionError("VRAM limit");
        for(int installed:new int[]{4<<20,12<<20,24<<20}){
            int budget=installed;
            PixelGpu card=new PixelGpu(new NBTTagCompound(),installed);
            if(card.request(0,0,0)!=budget || card.request(1,(1024<<16)|512,2)!=1)throw new AssertionError("Video capacity");
            card.request(12,0,(1024<<16)|512);
            for(int i=0;i<budget/(1<<20);i++)if(card.request(13,1,0)!=1)throw new AssertionError("Early throttle");
            if(card.request(14,0,0)!=0)throw new AssertionError("Missing shared fill/copy throttle");
            if(new PixelGpu(card.save(),installed).request(14,0,0)!=1)throw new AssertionError("Missing epoch refill");
        }
        PixelGpu small=new PixelGpu(new NBTTagCompound(),8192);
        if(small.request(1,(64<<16)|64,1)!=0)throw new AssertionError("Allocated beyond VRAM");
        for(int f=1;f<=4;f++){
            if(gpu.request(1,(10<<16)|9,f)!=1 || gpu.request(2,0,0)!=10*f)throw new AssertionError("pitch");
            gpu.request(12,0,(4<<16)|4);gpu.request(13,0x42,0);
            if(gpu.request(14,(1<<16)|1,0)!=1 || gpu.back[(2*10+2)*f]!=0x42)throw new AssertionError("Overlapping blit");
            gpu.request(8,5,0x12345678);
            if(gpu.front[5*f]!=0)throw new AssertionError("Premature present");
            gpu.request(5,0,0);
            if(gpu.front[5*f]!=0x78)throw new AssertionError("Pixel encoding");
        }
        Path dir=Paths.get(args[0]);
        byte[] iso=Files.readAllBytes(dir.resolve("devkit.iso"));
        MediaView view=new MediaView(true,false,new MDisc(iso.length,iso.length,MDisc.BD_CAPACITY),iso);
        CaseWasm vm=new CaseWasm();
        Hardware host=new Hardware(){public MediaView mountMedia(){return view;}};
        try{
            vm.hardware=host;vm.coldBootDisk(new InstallationCD(new java.io.ByteArrayInputStream(iso)).system(),1);vm.power();
            PeripheralConsoleTest.await(vm,"DEVKIT>");vm.paste("exec /cd/pixels.was\n");
            waitPixel(vm,false);
            NBTTagCompound save=new NBTTagCompound();vm.save(save);vm.detach();
            vm=new CaseWasm();vm.hardware=host;vm.load(save);vm.input('a');waitPixel(vm,true);
            vm.input('b');PeripheralConsoleTest.await(vm,"DEVKIT>");
            if(vm.scanout().getInteger("W")!=0)throw new AssertionError("Display not released");
            vm.paste("exec /cd/hdpixels.was\n");
            long timeout=System.nanoTime()+90_000_000_000L;
            PixelGpu hd=null;
            while(vm.active() && System.nanoTime()<timeout){
                vm.tick();Thread.sleep(2);
                NBTTagCompound n=vm.scanout();if(n==null || n.getInteger("W")!=1280)continue;
                PixelGpu candidate=new PixelGpu(n,PixelGpu.T4_BYTES);
                if(candidate.front!=null && (candidate.front[0]&255)==255){hd=candidate;break;}
            }
            if(hd==null || hd.height!=720 || hd.format!=2 || hd.request(9,0,0)!=505856)throw new AssertionError(vm.status()+vm.terminal());
            for(int y=0;y<720;y++)for(int x=0;x<1280;x++){
                int i=(y*1280+x)*2,actual=(hd.front[i]&255)|((hd.front[i+1]&255)<<8);
                int want=x==0||y==0||x==1279||y==719?65535:((x*31/1279)<<11)|((y*63/719)<<5)|((x/8^y/8)&31);
                if(actual!=want)throw new AssertionError("HD pixel "+x+","+y);
            }
            vm.input('x');PeripheralConsoleTest.await(vm,"DEVKIT>");
            if(vm.scanout().getInteger("W")!=0)throw new AssertionError("HD mode still active");
            System.out.println("All 921600 RGB565 pixels matched; the DevKit shell resumed.");
            System.out.println("Checked 64000 guest DMA pixels, palette-only presentation after restore and return to the DevKit.");
        }finally{vm.detach();}
    }
}

