package dev.industrialoc;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;

/** One visible session, with a monotonically increasing physical byte count. */
final class MDisc {
    static final int CAPACITY = 4_700_000;
    static final int BD_CAPACITY=25_000_000;
    final int visible,recorded,capacity;
    MDisc(int visible, int recorded) throws IOException {
        this(visible,recorded,CAPACITY);
    }
    MDisc(int visible,int recorded,int capacity)throws IOException {
        this.capacity=capacity;
        if (visible < 0 || recorded < visible || recorded > capacity) throw new IOException("Invalid M-Disc accounting");
        this.visible=visible;
        this.recorded=recorded;
    }
    int logicalFree() { return capacity-visible; }
    int recordable() { return capacity-recorded; }
    MDisc append(int size) throws IOException {
        if (visible!=0) throw new IOException("Clear the current session first");
        if (size<=0 || size>recordable()) throw new IOException("Insufficient recordable capacity");
        return new MDisc(size,recorded+size,capacity);
    }
    MDisc clear() throws IOException { return new MDisc(0,recorded,capacity); }

    static boolean blankType(ItemStack s){return s.getItem()==IndustrialOC.BLANK_DISC || s.getItem()==IndustrialOC.BD_DISC;}
    static boolean readable(ItemStack disc) {
        return !disc.isEmpty() && !(disc.getItem() instanceof net.minecraft.item.ItemRecord) && (!blankType(disc) ||
                (disc.hasTagCompound() && disc.getTagCompound().getInteger("SessionBytes")>0));
    }
    static int savedUsage(ItemStack stack) {
        return blankType(stack) && stack.hasTagCompound()
                ? stack.getTagCompound().getInteger("RecordedBytes") : -1;
    }
    static MDisc inspect(ItemStack disc) throws IOException {
        if (disc.isEmpty()) throw new IOException("Tray empty");
        int cap=disc.getItem()==IndustrialOC.BD_DISC || (disc.getItem()==IndustrialOC.PYTHON_CD || disc.getItem()==IndustrialOC.BURMESE_CD || disc.getItem()==IndustrialOC.DEVKIT_CD)?BD_CAPACITY:CAPACITY;
        if (blankType(disc)) {
            NBTTagCompound tag=disc.getTagCompound();
            return tag==null ? new MDisc(0,0,cap) : new MDisc(tag.getInteger("SessionBytes"),tag.getInteger("RecordedBytes"),cap);
        }
        int size=InstallationCD.mediaSize(IndustrialOC.media(disc));
        return new MDisc(size,size,cap);
    }
    static ItemStack stack(MDisc state,String media) {
        ItemStack disc=new ItemStack(state.capacity==BD_CAPACITY?IndustrialOC.BD_DISC:IndustrialOC.BLANK_DISC);
        NBTTagCompound tag=new NBTTagCompound();
        tag.setInteger("SessionBytes",state.visible);
        tag.setInteger("RecordedBytes",state.recorded);
        tag.setString("IndustrialMedia",media);
        disc.setTagCompound(tag);
        return disc;
    }
    static ItemStack burn(ItemStack target,ItemStack source) throws IOException {
        if (!readable(source)) throw new IOException("Source has no recorded session");
        byte[] bytes=InstallationCD.imageBytes(IndustrialOC.media(source));
        MDisc result=inspect(target).append(bytes.length);
        String id=archive(bytes,InstallationCD.mediaFolder().resolve("recordings"));
        return stack(result,id);
    }
    static String archive(byte[] bytes,Path folder) throws IOException {
        if (bytes.length==0 || bytes.length>BD_CAPACITY) throw new IOException("Invalid recording size");
        StringBuilder id=new StringBuilder("burn-");
        try {
            for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes)) id.append(String.format("%02x",b&255));
        } catch(NoSuchAlgorithmException e) { throw new AssertionError(e); }
        Files.createDirectories(folder);
        Path destination=folder.resolve(id+".iso");
        if (!Files.exists(destination)) {
            Path temp=Files.createTempFile(folder,"session-",".tmp");
            try {
                Files.write(temp,bytes);
                try { Files.move(temp,destination,StandardCopyOption.ATOMIC_MOVE); }
                catch(FileAlreadyExistsException sameImage) { /* Identical content hash. */ }
            } finally { Files.deleteIfExists(temp); }
        }
        return id.toString();
    }
}
