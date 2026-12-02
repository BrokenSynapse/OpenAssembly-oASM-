package dev.industrialoc;
import java.io.FileInputStream;
import java.nio.file.*;
import java.util.Arrays;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

public final class RuntimeUpgradeTest {
    private static void check(boolean ok,String message) { if(!ok) throw new AssertionError(message); }
    private static byte[] upgrade(InstallationCD cd,byte[] base) throws Exception {
        InstallationCD.Reply r=cd.run("upgrade",1,0,base,true);
        check(r.code==0 && r.writes!=null,r.output); return r.writes;
    }
    private static void label(byte[] raw,String release) throws Exception {
        byte[] value=release.getBytes("US-ASCII");
        Arrays.fill(raw,777,809,(byte)0); System.arraycopy(value,0,raw,777,value.length);
        int sum=0;
        for(int i=512;i<1024;i++) sum+=i>=660 && i<668?32:raw[i]&255;
        System.arraycopy(String.format("%06o",sum).getBytes("US-ASCII"),0,raw,660,6);
    }
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        InstallationCD cd=new InstallationCD(new FileInputStream(args[0]));
        byte[] old=Files.readAllBytes(Paths.get(args[1]));
        int start=BootDrive.word(old,470)*512;
        // Add a player-owned executable to the same append-only volume as OpenOS.
        int tail=start;
        while(tail+4<=old.length && BootDrive.word(old,tail)!=0)
            tail+=4+((BootDrive.word(old,tail)+3)&~3);
        byte[] name="/home/upgradecheck.lua".getBytes("UTF-8"), body="print('KEEP_OK')".getBytes("UTF-8");
        int size=6+name.length+body.length;
        old=Arrays.copyOf(old,Math.max(old.length,tail+8+((size+3)&~3)));
        java.nio.ByteBuffer record=java.nio.ByteBuffer.wrap(old).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        record.position(tail);record.putInt(size).putShort((short)name.length).put(name).putInt(body.length).put(body);
        byte[] updated=upgrade(cd,old);
        check(Arrays.equals(cd.run("install",1,0,old,true).writes,updated),"Install on existing Lua HDD must preserve data");
        int dest=BootDrive.word(updated,470)*512;
        check(dest>start,"Expected runtime growth fixture");
        for(int i=start;i<old.length;i++)check(old[i]==updated[dest+i-start],"Data partition changed");
        byte[] retry=upgrade(cd,updated);
        check(Arrays.equals(updated,retry),"Repeated upgrade changed image");
        ItemStack disk=new ItemStack(new BootDrive()); BootDrive.commit(disk,retry);
        check(Arrays.equals(BootDrive.read(disk,0),Files.readAllBytes(Paths.get(args[2]))),"Wrong runtime");
        FloppyInstallTest.execute(disk,FloppyVolume.EMPTY,"/home #","/home/upgradecheck.lua\n","\nKEEP_OK\n");
        byte[] newer=old.clone();label(newer,"Lua 5.6.0");
        check(cd.run("upgrade",1,0,newer,true).writes==null,"Downgrade accepted");
        byte[] older=old.clone();label(older,"Lua 5.4.8");
        check(Arrays.equals(upgrade(cd,older),updated),"Cross-version update failed");
        byte[] other=old.clone();other[482]=(byte)0x83;
        check(cd.run("upgrade",1,0,other,true).writes==null,"Extra partition accepted");
        check(cd.run("upgrade",1,0,Arrays.copyOf(old,BootDrive.CAPACITY),true).writes==null,"Full disk accepted");
        System.out.println("Runtime growth, data comparison, OpenOS boot and player program, retry, version checks, full and foreign layouts passed.");
    }
}
