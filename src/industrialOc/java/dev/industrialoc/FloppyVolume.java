package dev.industrialoc;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import li.cil.oc.api.fs.*;
import li.cil.oc.api.network.Node;
import li.cil.oc.common.tileentity.DiskDrive;

/** Server-thread snapshot of a mounted, read-only OC floppy. */
final class FloppyVolume {
    static final byte[] EMPTY = new byte[0];
    static final int MAX = 1024*1024;
    private Node mounted;
    private byte[] bytes=EMPTY;
    byte[] refresh(IndustrialCase computer) {
        Node host=computer.node();
        for(net.minecraft.util.math.BlockPos pos:FireWire.devices(computer.getWorld(),computer.getPos())) {
            Object tray=computer.getWorld().getTileEntity(pos);
            if(tray instanceof OcFloppyTray) {
                scala.Option<Node> fs=((OcFloppyTray)tray).filesystemNode();
                if(fs.isDefined()) return snapshot(fs.get());
            }
        }
        Node media=null;
        if(host!=null && host.network()!=null) for(Node n:host.reachableNodes()) {
            if(!(n.host() instanceof DiskDrive)) continue;
            scala.Option<Node> fs=((DiskDrive)n.host()).filesystemNode();
            if(fs.isDefined() && fs.get().host() instanceof li.cil.oc.server.component.FileSystem &&
                    (media==null || fs.get().address().compareTo(media.address())<0)) media=fs.get();
        }
        return snapshot(media);
    }
    byte[] snapshot(Node media){
        if(media!=mounted) {
            mounted=media;
            bytes=EMPTY;
            if(media!=null) try {
                FileSystem fs=((li.cil.oc.server.component.FileSystem)media.host()).fileSystem();
                bytes=image(fs);
            } catch(IOException | RuntimeException e) {
                org.apache.logging.log4j.LogManager.getLogger(IndustrialOC.ID).warn("Cannot read OC floppy",e);
            }
        }
        return bytes;
    }
    void invalidate() { mounted=null; bytes=EMPTY; }
    Node identity() { return mounted; }
    boolean writable() { return mounted!=null && !filesystem().isReadOnly(); }
    private FileSystem filesystem() { return ((li.cil.oc.server.component.FileSystem)mounted.host()).fileSystem(); }
    int put(IndustrialCase host,Node expected,byte[] packet) {
        refresh(host);
        if(expected==null || mounted!=expected || !writable()) return -1;
        try {
            writeFile(filesystem(),packet);
            bytes=image(filesystem());
            return 1;
        } catch(IOException | RuntimeException failure) { mounted=null; bytes=EMPTY; return -2; }
    }
    static void writeFile(FileSystem fs,byte[] packet) throws IOException {
        if(fs.isReadOnly() || packet.length<3) throw new IOException("Read-only or invalid floppy write");
        int n=(packet[0]&255)|((packet[1]&255)<<8);
        if(n<1 || n>255 || n+2>packet.length) throw new IOException("Invalid floppy path");
        String path=new String(packet,2,n,StandardCharsets.UTF_8);
        if(!path.matches("[a-zA-Z0-9_. -]+(/[a-zA-Z0-9_. -]+)*")) throw new IOException("Invalid floppy path");
        for(String part:path.split("/")) if(part.equals(".") || part.equals("..")) throw new IOException("Invalid path component");
        int slash=path.lastIndexOf('/');
        String parent=slash<0?"":path.substring(0,slash+1);
        String temp=parent+"ioc-"+UUID.randomUUID()+".tmp";
        byte[] data=Arrays.copyOfRange(packet,n+2,packet.length);
        if(fs.isDirectory(path)) throw new IOException("Destination is a directory");
        Handle h=fs.getHandle(fs.open(temp,Mode.Write));
        try {
            try { h.write(data); } finally { h.close(); }
            if(!fs.rename(temp,path)) throw new IOException("Destination rename refused");
        } finally { if(fs.exists(temp)) fs.delete(temp); }
    }
    static byte[] image(FileSystem fs) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        list(fs,"",out,0,new int[1]);
        return out.toByteArray();
    }
    private static void le(ByteArrayOutputStream out,int n,int bytes) {
        for(int i=0;i<bytes;i++) out.write(n>>>(8*i));
    }
    private static void list(FileSystem fs,String dir,ByteArrayOutputStream out,int depth,int[] entries) throws IOException {
        if(depth>32) throw new IOException("Floppy directory depth exceeded");
        String[] names=fs.list(dir);
        if(names==null) throw new IOException("Unreadable floppy directory");
        Arrays.sort(names);
        for(String entry:names) {
            String name=entry.endsWith("/")?entry.substring(0,entry.length()-1):entry;
            if(++entries[0]>4096 || name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/"))
                throw new IOException("Invalid floppy directory");
            String path=dir+"/"+name;
            if(fs.isDirectory(path)) {list(fs,path,out,depth+1,entries);continue;}
            byte[] key=path.getBytes(StandardCharsets.UTF_8);
            long size=fs.size(path);
            if(size<0 || key.length>65535 || size+out.size()+key.length+16>MAX) throw new IOException("Oversized floppy");
            int len=6+key.length+(int)size;
            le(out,len,4); le(out,key.length,2); out.write(key); le(out,(int)size,4);
            Handle h=fs.getHandle(fs.open(path,Mode.Read));
            try {
                byte[] buf=new byte[4096]; long left=size;
                while(left>0) {
                    int n=h.read(buf);
                    if(n<=0 || n>left) throw new IOException("Floppy changed");
                    out.write(buf,0,n);left-=n;
                }
            } finally { h.close(); }
            while(out.size()%4!=0) out.write(0);
        }
    }
}
