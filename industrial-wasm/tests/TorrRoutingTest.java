package dev.industrialoc;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;

public final class TorrRoutingTest {
    static void check(boolean condition){if(!condition)throw new AssertionError();}
    static IocClock scan(ItemStackHandler slots){
        IocClock c=new IocClock(0,0,4,0,2);
        c.scanGraphics(slots,8);
        check((c.displayRoute!=0)==IocClock.hasDisplayController(slots,8));
        return c;
    }
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        ItemStackHandler slots=new ItemStackHandler(9);
        GraphicsCard torr=new GraphicsCard(24<<20,13369344,3538944,4,80);
        torr.displayOutput=false;
        check(scan(slots).displayRoute==0);
        for(int i=5;i<=8;i++)slots.setStackInSlot(i,new ItemStack(torr));
        IocClock headless=scan(slots);
        check(headless.routed && headless.displayRoute==0 && headless.linkedCards==4);
        GuestBus b=new GuestBus(new NBTTagCompound(),null,1,"",new byte[0],false,MediaView.NONE);
        b.attachGpu(new NBTTagCompound(),headless);
        check(b.request(0,8,18,1,0)==0 && b.request(0,13,27,0,0)==0);
        check(b.gpu.request(0,0,0)==24<<20 && b.gpu.request(26,0,0)==(int)(13369344L*340/100));
        check(b.gpu.request(30,6<<20,0)==1 && b.gpu.request(1,64<<16|64,1)==0);
        check(b.gpu.request(31,7,1)==1 && b.gpu.request(33,7,1)==1 && b.gpu.request(32,7,0)==270369);
        check(new PixelGpu(b.gpu.save(),24<<20).request(32,7,0)==270369);
        slots.setStackInSlot(1,new ItemStack(new Item()));
        check(scan(slots).displayRoute==1);
        CaseWasm vm=new CaseWasm();
        vm.hardware=new PeripheralConsoleTest.Fixture(){public IocClock clock(long tick){return scan(slots);}};
        try{
            vm.coldBootDisk(new InstallationCD("ioc-benchmark").system(),1);vm.bindDrive(ItemStack.EMPTY);vm.power();
            long end=System.nanoTime()+90_000_000_000L;boolean frame=false;
            do{
                vm.tick();
                NBTTagCompound output=vm.scanout();
                if(output!=null && output.getInteger("F")==2 && output.hasKey("Front")){
                    byte[] pixels=output.getByteArray("Front");
                    if(pixels.length==1280*720*2 && pixels[0]==0x4a && pixels[1]==0x11)frame=true;
                }
                if(vm.terminal().contains("Benchmark complete."))break;
                Thread.sleep(3);
            }while(System.nanoTime()<end && vm.active());
            check(frame && vm.terminal().contains("CPU integrated graphics (accelerator frame transfer)") && vm.terminal().contains("Linked GPUs: 4"));
            System.out.println(vm.terminal());
        }finally{vm.detach();}
        slots.setStackInSlot(5,new ItemStack(new GraphicsCard(4<<20,5<<20,1310720,2,50)));
        check(scan(slots).displayRoute==2 && scan(slots).linkedCards==3);
        for(int i=5;i<=8;i++)slots.setStackInSlot(i,ItemStack.EMPTY);
        check(scan(slots).displayRoute==1 && !scan(slots).routed && scan(slots).rasterSamples<1310720);
    }
}
