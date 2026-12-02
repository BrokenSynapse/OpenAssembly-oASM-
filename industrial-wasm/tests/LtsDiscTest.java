package dev.industrialoc;

import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.minecraft.item.ItemStack;
import net.minecraft.init.Bootstrap;

public final class LtsDiscTest {
    static byte[] add(byte[] raw,String path,String source) {
        int tail=BootDrive.word(raw,470)*512;
        while(tail+4<=raw.length && BootDrive.word(raw,tail)!=0) tail+=4+((BootDrive.word(raw,tail)+3)&~3);
        byte[] name=path.getBytes(StandardCharsets.UTF_8),data=source.getBytes(StandardCharsets.UTF_8);
        int size=6+name.length+data.length;
        byte[] result=Arrays.copyOf(raw,Math.max(raw.length,tail+8+((size+3)&~3)));
        ByteBuffer b=ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN);
        b.position(tail); b.putInt(size).putShort((short)name.length).put(name).putInt(data.length).put(data);
        return result;
    }
    static void check(boolean passed,String why) { if(!passed)throw new AssertionError(why); }
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        InstallationCD lua=new InstallationCD(new FileInputStream(args[0])),lts=new InstallationCD(new FileInputStream(args[1]));
        String test="assert(_OSVERSION=='OpenOS LTS 1.9.0'); local m=require('counter64'); local n=assert(m.parse('9007199254740993')); assert(n-9007199254740992==1 and m.unpack(m.pack(n))==n); assert(not m.parse('9223372036854775808')); assert(bit32.bnot(0)==0xffffffff and bit32.arshift(0x80000000,31)==0xffffffff); assert(require('uuid').next():match('^%x+%-%x+%-4')); local closed=false; local co=coroutine.create(function() local x <close> = setmetatable({}, {__close=function() closed=true end});coroutine.yield() end);assert(coroutine.resume(co));assert(coroutine.close(co) and closed); assert(table.concat(require('text').split('a/b/c',{'/'},true),',')=='a,b,c'); local c=require('component');local disk=require('computer').getBootAddress(); assert(c.type(disk)=='filesystem' and c.invoke(disk,'exists','/init.lua')); local fs=require('filesystem');local original=fs.open;local cleaned=false;fs.open=function() return {read=function() error('test read failure') end,close=function() cleaned=true end} end;local ok=pcall(loadfile,'/test.lua');fs.open=original;assert(not ok and cleaned);assert(assert(load('global math; return math.abs(-2)'))()==2);print('LTS_OK')";
        for(boolean stock:new boolean[]{false,true}) {
            byte[] raw=stock?lua.run("upgrade",1,0,Files.readAllBytes(Paths.get(args[2])),true).writes:lua.run("install",1,0,new byte[0],false).writes;
            raw=add(raw,"/home/ltscheck.lua",test);
            InstallationCD.Reply reply=lts.run("install",1,0,raw,true);
            check(reply.code==0 && reply.writes!=null,reply.output);
            byte[] result=reply.writes;
            check(Arrays.equals(BootDrive.read(disk(raw),0),BootDrive.read(disk(result),0)),"LTS changed runtime");
            InstallationCD.Reply retry=lts.run("install",1,0,result,true);
            check(retry.writes==null && retry.output.contains("already"),retry.output);
            FloppyInstallTest.execute(disk(result),FloppyVolume.EMPTY,"/home #","/home/ltscheck.lua\n","\nLTS_OK\n");
            if(stock) {
                InstallationCD.Reply conflict=lts.run("install",1,0,add(raw,"/lib/process.lua","-- user version"),true);
                check(conflict.writes==null && conflict.output.contains("/lib/process.lua"),conflict.output);
            }
        }
        System.out.println("Fresh and stock HDD installs, repeat install, conflict handling and OpenOS LTS guest probes passed.");
    }
    static ItemStack disk(byte[] raw) throws Exception {ItemStack disk=new ItemStack(new BootDrive());BootDrive.commit(disk,raw);return disk;}
}
