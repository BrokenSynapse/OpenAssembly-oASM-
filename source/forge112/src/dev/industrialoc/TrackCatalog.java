package dev.industrialoc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/** Index only small .mdk references. Audio data always stays in the client's resource pack. */
final class TrackCatalog {
    static final int MAX_BYTES=512;
    static boolean accepts(String path){
        return path.length()<=96 && path.endsWith(".mdk") && path.matches("[A-Za-z0-9_.-]+(/[A-Za-z0-9_.-]+)*");
    }
    static String record(byte[] data,int at,int length){
        if(length<=0||length>MAX_BYTES||at<0||at>data.length-length)return null;
        String[] lines=new String(data,at,length,StandardCharsets.US_ASCII).split("\n",-1);
        if(lines.length!=4||!lines[0].startsWith("Music disc  ")||!lines[1].matches("Duration  [0-9]+ s")
                ||!lines[2].equals("Read-only")||!lines[3].isEmpty())return null;
        String id=lines[0].substring(12);
        return id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")?id:null;
    }
    static Map<String,String> disk(byte[] disk,boolean boot) throws IOException {
        var files=new TreeMap<String,String>();
        if(disk.length<512||disk[466]!=(byte)0xdb)return files;
        long start=word(disk,470)*512L,limit=Math.min(disk.length,start+word(disk,474)*512L);
        if(start<512||start>=limit)return files;
        for(int at=(int)start;at+512<=limit&&disk[at]!=0;){
            var entry=StockOsUpgrade.member(disk,at,(int)limit);
            at=entry.end();
            String path=entry.name();
            if(!boot){
                if(!path.startsWith("home/"))continue;
                path=path.substring(5);
            }
            if(!accepts(path))continue;
            files.remove(path);
            if(entry.deleted())continue;
            int size=(int)StockOsUpgrade.octal(disk,entry.start()+124,12);
            String id=record(disk,entry.start()+512,size);
            if(id!=null)files.put(path,id);
        }
        return files;
    }
    private static long word(byte[] b,int at){
        return Integer.toUnsignedLong(java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(at));
    }
    static Map<String,String> optical(DiscFiles disc) throws IOException {
        var files=new TreeMap<String,String>();
        for(var f:disc.children(disc.root).entrySet()){
            var e=f.getValue();
            if(e.dir()||!accepts(f.getKey()))continue;
            String id=record(disc.data,e.start(),e.size());
            if(id!=null)files.put(f.getKey(),id);
        }
        return files;
    }
}
