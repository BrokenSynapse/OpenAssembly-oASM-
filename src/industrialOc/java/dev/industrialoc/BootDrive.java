package dev.industrialoc;

import net.minecraft.item.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** BIOS convention: MBR type DA, ustar volume, boot.wasm at archive root. */
final class BootDrive extends Item {
    static final int CAPACITY = 16 << 20;
    enum Model { BROWN, VELOCIREX, SSD }
    final int capacity;
    final BootDrive.Model driveModel;
    BootDrive(){this(16,Model.BROWN);}
    BootDrive(int mib,BootDrive.Model driveModel){this.capacity=mib<<20;this.driveModel=driveModel;}
    static int capacity(ItemStack drive){StripedDrive raid=StripedDrive.get(drive);if(raid!=null)return 2*capacity(raid.first);
        return drive.getItem() instanceof BootDrive ? ((BootDrive)drive.getItem()).capacity : 0;}
    private static final String RAW = "IndustrialBlockData";
    private static final String LEGACY = "IndustrialSystemPartition";
    static java.util.UUID identity(ItemStack drive) {
        if(!(drive.getItem() instanceof BootDrive)) return null;
        if(!drive.hasTagCompound()) drive.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        net.minecraft.nbt.NBTTagCompound tag=drive.getTagCompound();
        if(!tag.hasUniqueId("IocBootId")) tag.setUniqueId("IocBootId",java.util.UUID.randomUUID());
        return tag.getUniqueId("IocBootId");
    }
    static byte[] blocks(ItemStack drive) {
        StripedDrive raid=StripedDrive.get(drive);if(raid!=null)return raid.read();
        return drive.hasTagCompound() ? drive.getTagCompound().getByteArray(RAW) : new byte[0];
    }
    static boolean occupied(ItemStack drive) {
        return StripedDrive.member(drive)!=null || blocks(drive).length > 0 || drive.hasTagCompound() && drive.getTagCompound().hasKey(LEGACY+"0");
    }
    static void commit(ItemStack drive, byte[] data) throws IOException {
        if (!(drive.getItem() instanceof BootDrive) || data.length > capacity(drive)) throw new IOException("Invalid HDD write");
        if(StripedDrive.member(drive)!=null)throw new IOException("RAID member requires its partner");
        StripedDrive raid=StripedDrive.get(drive);if(raid!=null){raid.write(data);return;}
        drive.setTagInfo(RAW,new net.minecraft.nbt.NBTTagByteArray(data));
    }
    static int word(byte[] b,int at) {
        return (b[at]&255)|(b[at+1]&255)<<8|(b[at+2]&255)<<16|b[at+3]<<24;
    }
    private static String ascii(byte[] b,int at,int size) {
        int n=0;
        while(n<size && b[at+n]!=0)n++;
        return new String(b,at,n,StandardCharsets.US_ASCII);
    }
    private static long octal(byte[] b,int at,int length) throws IOException {
        try { return Long.parseLong(ascii(b,at,length).trim(),8); }
        catch(NumberFormatException invalid) { throw new IOException("Invalid archive number"); }
    }
    private static int header(byte[] raw,int entry,int capacity) throws IOException {
        if(entry<0 || entry>=4 || raw.length<512 || raw[510]!=0x55 || raw[511]!=(byte)0xaa)
            throw new IOException("No MBR on selected drive");
        int record=446+16*entry;
        long start=Integer.toUnsignedLong(word(raw,record+8))*512;
        long end=start+Integer.toUnsignedLong(word(raw,record+12))*512;
        if(raw[record+4]!=(byte)0xda || start<512 || end>capacity || end<=start) throw new IOException("No boot volume");
        for(long pos=start;pos+512<=Math.min(raw.length,end);) {
            int p=(int)pos;
            if(!ascii(raw,p+257,6).equals("ustar")) break;
            int sum=0;
            for(int i=0;i<512;i++)sum+=i>=148 && i<156 ? 32 : raw[p+i]&255;
            if(sum!=octal(raw,p+148,8))throw new IOException("Invalid boot archive checksum");
            long size=octal(raw,p+124,12);
            if(size<0 || pos+512+size>end)throw new IOException("Invalid boot archive extent");
            if(ascii(raw,p,100).equals("boot.wasm") && (raw[p+156]=='0'||raw[p+156]==0)){
                if(size<8 || size>(8 << 20) || pos+512+size>raw.length)throw new IOException("Invalid boot file");
                return p;
            }
            pos+=512+((size+511)/512)*512;
        }
        throw new IOException("boot.wasm missing");
    }
    static boolean present(ItemStack drive,int entry) {
        if(!(drive.getItem() instanceof BootDrive)) return false;
        if(drive.hasTagCompound() && drive.getTagCompound().hasKey(LEGACY+entry,7))return true;
        try {header(blocks(drive),entry,capacity(drive));return true;} catch(IOException absent){return false;}
    }
    static String label(ItemStack drive,int entry) {
        byte[] raw=blocks(drive);
        try {String label=ascii(raw,header(raw,entry,capacity(drive))+265,32);if(!label.isEmpty())return label;}
        catch(IOException ignored) {}
        return "Partition "+(entry+1);
    }
    static byte[] read(ItemStack drive,int entry) throws IOException {
        if(!(drive.getItem() instanceof BootDrive))throw new IOException("No HDD installed");
        byte[] raw=blocks(drive);
        if(raw.length==0 && drive.hasTagCompound() && drive.getTagCompound().hasKey(LEGACY+entry,7))
            return drive.getTagCompound().getByteArray(LEGACY+entry).clone();
        return readImage(raw,entry,capacity(drive));
    }
    static byte[] readImage(byte[] raw,int entry,int capacity) throws IOException {
        int p=header(raw,entry,capacity), length=(int)octal(raw,p+124,12);
        return Arrays.copyOfRange(raw,p+512,p+512+length);
    }
}
