package dev.industrialoc;

import java.util.Arrays;
import net.minecraft.nbt.NBTTagCompound;

/** Native guest timing on a warm synthetic disk. No Minecraft or display transport. */
public final class InputRegression {
    public static void main(String[] args) throws Exception {
        byte[] catalog = new InstallationCD("ioc-cerberus").read("CATALOG.BIN;1");
        // The first tar entry follows the catalog sector and MBR. Read it
        // directly so the test needs no Minecraft item registry.
        int header=1024;
        var ascii=java.nio.charset.StandardCharsets.US_ASCII;
        if(!"boot.wasm".equals(new String(catalog,header,9,ascii)))throw new AssertionError("Missing boot image");
        int bytes=Integer.parseInt(new String(catalog,header+124,11,ascii).trim(),8);
        measure("Cerberus",Arrays.copyOfRange(catalog,header+512,header+512+bytes),false);
        byte[] apc = K9Package.data();
        int start = "APC1\nk9\n1.0\nhome/k9.wasm\n\n\n".length();
        measure("K9",Arrays.copyOfRange(apc,start,apc.length),true);
    }

    private static void measure(String name,byte[] code,boolean desktop) throws Exception {
        byte[] disk=new byte[2048];
        disk[510]=0x55; disk[511]=(byte)0xaa;
        disk[466]=(byte)0xdb; disk[470]=2; disk[474]=2;
        var guest=new DiskGuest(new GuestRamPages.Owner());
        var state=new NBTTagCompound();
        var input=new KeyboardInput();
        long[] times=new long[50];
        int[] turns=new int[times.length];
        int taps=0,steps=0;
        long before=0;
        try {
            for(int epoch=0;epoch<260;epoch++){
                var clock=new IocClock(epoch,epoch,4,4,2,49152);
                clock.a=768_000_000; clock.videoBytes=8<<20; clock.diskCapacity=24<<20;
                clock.graphicsBandwidth=clock.rasterSamples=100_000_000;
                clock.logicalThreads=4; clock.physicalCores=2; clock.linkedCards=clock.linkLimit=1;
                clock.osMode=1+Resolution.tubeMode(MonitorModes.defaultIndex(true));
                if(state.func_74767_n("WaitingForKey") && input.length()==0){
                    if(taps>=4){
                        times[taps-4]=System.nanoTime()-before;
                        turns[taps-4]=steps;
                        if(taps==times.length+3)break;
                    }
                    // F2 opens the terminal. Mix history recall, typing and backspace.
                    int key=taps==0&&desktop?60:taps==1?28:taps%9==0?200:taps%2==0?14:30;
                    char ch=(char)(key==28?13:key==14?8:key==30?'a':0);
                    input.appendEvent(ch,0x40000000 | (key<<16) | ch);
                    input.appendEvent((char)0,0x60000000 | (key<<16) | ch);
                    before=System.nanoTime();
                    steps=0; taps++;
                }
                state=guest.epoch(state,code,disk,1,input,new byte[0],false,MediaView.NONE,clock);
                if(state.func_74764_b("ApcSelect")){
                    // This fixture exposes drive 1 only, with no removable media.
                    int drive=state.func_74762_e("ApcSelect");
                    state.func_74768_a("Reply",state.func_74767_n("ApcProbe")
                        ? (drive==0?0x53544131:drive==1?24:0) : (drive<=1?1:0));
                    state.func_82580_o("ApcSelect");state.func_82580_o("ApcProbe");state.func_82580_o("ApcCreate");
                }
                if(state.func_74764_b("RmOp")){state.func_82580_o("RmOp");state.func_74768_a("Reply",-1);}
                steps++;
                input.consume(state.func_74762_e("Consumed"));
                if(state.func_74767_n("Halted"))throw new AssertionError(name+" stopped");
            }
            Arrays.sort(times);
            Arrays.sort(turns);
            if(times[0]<=0||turns[47]!=1)throw new AssertionError(name+" turns "+Arrays.toString(turns));
            System.out.printf("%s 50 inputs, p95 %d turn, median %.2f ms, p95 %.2f ms%n",
                name,turns[47],times[24]/1e6,times[47]/1e6);
        } finally {
            guest.retire();
        }
    }
}
