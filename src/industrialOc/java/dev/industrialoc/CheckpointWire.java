package dev.industrialoc;

import java.io.*;
import java.util.zip.CRC32;
import net.minecraft.nbt.NBTTagCompound;

/** One buffered reader owns both the ASCII control stream and binary checkpoint frames. */
final class CheckpointWire implements Closeable {
    private final DataInputStream input;
    CheckpointWire(InputStream stream){input=new DataInputStream(new BufferedInputStream(stream,65536));}
    @SuppressWarnings("deprecation")
    String readLine() throws IOException {return input.readLine();}
    static final class InterruptedFrame extends IOException {
        InterruptedFrame(IOException cause){super("Worker interrupted during checkpoint transfer",cause);}
    }
    void readImage(String header,NBTTagCompound previous,NBTTagCompound next) throws IOException {
        try { decode(header,previous,next); }
        catch(EOFException e){throw new InterruptedFrame(e);}
    }
    private void decode(String header,NBTTagCompound previous,NBTTagCompound next) throws IOException {
        if(header==null)throw new EOFException("Missing checkpoint frame");
        String[] fields=header.split(" ",-1);
        boolean pages=fields.length==3 && fields[0].equals("PAGES");
        if(!pages && !(fields.length==2 && fields[0].equals("IMAGE")))throw new IOException("Invalid checkpoint frame");
        int size=Integer.parseInt(fields[1]);
        if(size<=0 || size>(64<<20))throw new IOException("Invalid checkpoint length");
        byte[] metadata=payload(size);
        if(pages){
            int ram=Integer.parseInt(fields[2]);
            if(ram<0 || ram>(32<<20) || ram%4096!=0)throw new IOException("Invalid RAM length");
            NBTTagCompound base=previous.getCompoundTag("RamPages"), result=new NBTTagCompound();
            for(String key:base.getKeySet()){
                int i=Integer.parseInt(key);
                if(i>=0 && i<ram/4096)result.setTag(key,base.getTag(key));
            }
            int last=-1;
            for(;;){
                int record=Integer.reverseBytes(input.readInt());
                if(record==-1)break;
                int index=record&Integer.MAX_VALUE;
                if(index<=last || index>=ram/4096)throw new IOException("Invalid checkpoint page index");
                String key=Integer.toString(index);
                if(record<0)result.removeTag(key);else result.setByteArray(key,payload(4096));
                last=index;
            }
            next.setInteger("RamBytes",ram);next.setTag("RamPages",result);
        }
        next.setByteArray("Image",metadata);
    }
    private byte[] payload(int size)throws IOException{
        byte[] bytes=new byte[size];input.readFully(bytes);
        CRC32 crc=new CRC32();crc.update(bytes);
        if((int)crc.getValue()!=Integer.reverseBytes(input.readInt()))throw new IOException("Checkpoint checksum mismatch");
        return bytes;
    }
    static void writeRam(NBTTagCompound state,OutputStream destination)throws IOException{
        int size=state.getInteger("RamBytes");
        if(size<0 || size>(32<<20) || size%4096!=0)throw new IOException("Invalid saved RAM size");
        NBTTagCompound pages=state.getCompoundTag("RamPages");
        byte[] zero=new byte[4096];
        for(int at=0;at<size;at+=4096){
            String key=Integer.toString(at/4096);
            byte[] page=pages.hasKey(key)?pages.getByteArray(key):zero;
            if(page.length!=4096)throw new IOException("Invalid saved RAM page");
            destination.write(page);
        }
    }
    static void writeGroup(NBTTagCompound state,java.nio.file.Path path)throws IOException{
        byte[] image=state.getByteArray("Image");
        try(OutputStream out=new BufferedOutputStream(java.nio.file.Files.newOutputStream(path))){
            if(!state.hasKey("RamPages")){out.write(image);return;}
            if(image.length<16)throw new IOException("Incomplete group metadata");
            int prefix;
            if(image[6]=='3'){
                prefix=16;
                if(BootDrive.word(image,12)!=state.getInteger("RamBytes"))throw new IOException("Group RAM size mismatch");
            }else if(image[6]=='1' && state.getInteger("RamBytes")==65536)prefix=12;
            else throw new IOException("Unknown paged group format");
            out.write(image,0,prefix);writeRam(state,out);out.write(image,prefix,image.length-prefix);
        }
    }
    public void close()throws IOException{input.close();}
}
