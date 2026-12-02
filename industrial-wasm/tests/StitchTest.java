package dev.industrialoc;
import java.io.FileInputStream;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

public final class StitchTest {
    static InstallationCD disc(String root,String name)throws Exception{return new InstallationCD(new FileInputStream(root+"/"+name+".iso"));}
    static byte[] change(InstallationCD cd,String cmd,byte[] base)throws Exception{
        InstallationCD.Reply reply=cd.run(cmd,1,0,base,true);
        if(reply.writes==null)throw new AssertionError(reply.output);
        System.out.println(reply.output);return reply.writes;
    }
    static void devkit(String dir)throws Exception {
        byte[] media=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(dir,"stitch.iso"));
        MediaView view=new MediaView(true,false,new MDisc(media.length,media.length),media);
        CaseWasm vm=new CaseWasm();
        vm.hardware=new PeripheralConsoleTest.Fixture(){public MediaView mountMedia(){return view;}};
        try{
            vm.coldBootDisk(disc(dir,"devkit").system(),1);vm.power();
            PeripheralConsoleTest.await(vm,"DEVKIT>");
            vm.paste("stitch\n");PeripheralConsoleTest.await(vm,"stitch>");
            vm.paste("fastfetch\n");PeripheralConsoleTest.await(vm,"bytes\nstitch>");
            if(!vm.terminal().contains("OS       oASM DevKit"))throw new AssertionError(vm.terminal());
            vm.paste("exit\n");PeripheralConsoleTest.await(vm,"DEVKIT>");
            System.out.println("The same optical module ran the DevKit interpreter and fastfetch.");
        }finally{vm.detach();}
    }
    static byte[] stock(byte[] disk,String jar)throws Exception{
        java.nio.ByteOrder little=java.nio.ByteOrder.LITTLE_ENDIAN;
        java.nio.ByteBuffer out=java.nio.ByteBuffer.allocate(16<<20).order(little);out.put(disk);
        int end=out.getInt(470)*512;
        while(out.getInt(end)!=0)end+=4+((out.getInt(end)+3)&~3);
        out.position(end);
        try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(jar)){
            java.util.Enumeration<? extends java.util.zip.ZipEntry> entries=z.entries();
            String root="assets/opencomputers/loot/openos";
            while(entries.hasMoreElements()){
                java.util.zip.ZipEntry e=entries.nextElement();
                if(e.isDirectory()||!e.getName().startsWith(root+"/"))continue;
                byte[] name=e.getName().substring(root.length()).getBytes("UTF-8"),data=new byte[(int)e.getSize()];
                try(java.io.DataInputStream in=new java.io.DataInputStream(z.getInputStream(e))){in.readFully(data);}
                out.putInt(6+name.length+data.length).putShort((short)name.length).put(name).putInt(data.length).put(data);
                while((out.position()&3)!=0)out.put((byte)0);
            }
        }
        return java.util.Arrays.copyOf(out.array(),out.position()+4);
    }
    public static void main(String[] args)throws Exception{
        Bootstrap.register();String dir=args[0];
        devkit(dir);
        byte[] lua=disc(dir,"lua551").run("install",1,0,new byte[0],false).writes;
        byte[] os=args.length>1?stock(lua,args[1]):change(disc(dir,"openos-lts"),"install",lua);
        String previousOs=System.getenv("IOC_PREVIOUS_LTS_DISC");
        if(previousOs!=null && args.length==1){
            byte[] old=change(new InstallationCD(new FileInputStream(previousOs)),"install",lua);
            os=change(disc(dir,"openos-lts"),"install",old);
        }
        InstallationCD cd=disc(dir,"stitch");
        byte[] installed=change(cd,"install",os);
        ItemStack hdd=new ItemStack(new BootDrive());String previousDisc=System.getenv("IOC_PREVIOUS_STITCH_DISC");
        byte[] base=previousDisc==null?os:change(new InstallationCD(new FileInputStream(previousDisc)),"install",os);
        BootDrive.commit(hdd,base);
        byte[] media=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(dir,"stitch.iso"));
        MediaView view=new MediaView(true,false,new MDisc(media.length,media.length),media);
        CaseWasm vm=new CaseWasm();vm.hardware=new PeripheralConsoleTest.Fixture(){public MediaView mountMedia(){return view;} public IocClock clock(long up){return new IocClock(up,up,4,4,2,2048);}};
        try{
            vm.coldBootDisk(BootDrive.read(hdd,0),1);vm.bindDrive(hdd);vm.power();
            PeripheralConsoleTest.await(vm,"/home #");
            if(args.length>1){
                vm.paste("lua\n");PeripheralConsoleTest.await(vm,"lua>");
                vm.paste("local t={} for i=0,4092,4 do t[#t+1]=string.pack('<I4',ioc.mdisc.read(i)&0xffffffff) end assert(load(table.concat(t)))()\n");
                PeripheralConsoleTest.await(vm,"Installed. Ready to use.\nlua>");
                vm.key((char)0,29,true);PeripheralConsoleTest.press(vm,32,4);vm.key((char)0,29,false);
                PeripheralConsoleTest.await(vm,"/home #");
            }else{
                vm.paste("install d: missing\n");PeripheralConsoleTest.await(vm,"Program not on disc: missing\n/home #");
                vm.paste("install d Stitch\n");PeripheralConsoleTest.await(vm,"Installed. Ready to use.\n/home #");
                vm.paste("install D: stitch\n");PeripheralConsoleTest.await(vm,"Already installed.\n/home #");
            }
            vm.paste("stitch\n");PeripheralConsoleTest.await(vm,"/home #");
            vm.paste("lua");PeripheralConsoleTest.press(vm,28,13);PeripheralConsoleTest.await(vm,"lua>");
            vm.paste("local");PeripheralConsoleTest.await(vm,"lua> local");
            net.minecraft.nbt.NBTTagCompound repl=new net.minecraft.nbt.NBTTagCompound();vm.save(repl);
            int keyword=repl.getCompoundTag("DiskCheckpoint").getString("TextCells").lastIndexOf("lua> local")+5;
            if(keyword<5 || vm.cellColors(true)[keyword]!=0xbb91e1)throw new AssertionError("Lua keyword color");
            vm.paste(" x=1");PeripheralConsoleTest.press(vm,28,13);PeripheralConsoleTest.await(vm,"lua>");
            vm.paste("=6*7");PeripheralConsoleTest.press(vm,28,13);PeripheralConsoleTest.await(vm,"42\nlua>");
            vm.key((char)0,29,true);PeripheralConsoleTest.press(vm,32,4);vm.key((char)0,29,false);
            PeripheralConsoleTest.await(vm,"/home #");
            vm.paste("cd /");PeripheralConsoleTest.press(vm,28,13);PeripheralConsoleTest.await(vm,"/ #");
            vm.paste("cd /home");PeripheralConsoleTest.press(vm,28,13);PeripheralConsoleTest.await(vm,"/home #");
            vm.paste("ec");PeripheralConsoleTest.await(vm,"/home # echo");
            net.minecraft.nbt.NBTTagCompound preview=new net.minecraft.nbt.NBTTagCompound();vm.save(preview);
            int previewAt=preview.getCompoundTag("DiskCheckpoint").getString("TextCells").lastIndexOf("/home # echo")+8;
            if(previewAt<8 || vm.cellColors(true)[previewAt]!=0x60cf79 || vm.cellColors(true)[previewAt+3]!=0x707780
                    || vm.cellColors(false)[previewAt+2]!=0xd0d0d0)throw new AssertionError("Typed prefix, prediction or caret color");
            
            PeripheralConsoleTest.press(vm,15,9);PeripheralConsoleTest.await(vm,"/home # echo");
            for(int i=0;i<100 && vm.cellColors(false)[previewAt+2]==0xd0d0d0;i++){vm.tick();Thread.sleep(4);}
            net.minecraft.nbt.NBTTagCompound snapshot=new net.minecraft.nbt.NBTTagCompound();vm.save(snapshot);
            String cells=snapshot.getCompoundTag("DiskCheckpoint").getString("TextCells");
            int offset=cells.lastIndexOf("/home # echo")+8;
            if(offset<8 || vm.cellColors(true)[offset-8]!=0xf0ab59 || vm.cellColors(true)[offset-2]!=0xf0ab59 || vm.cellColors(true)[offset]!=0x60cf79)throw new AssertionError("Missing live command color");
            if(vm.cellColors(false)[offset+4]!=0xd0d0d0 && vm.cellColors(false)[offset+5]!=0xd0d0d0)throw new AssertionError("Missing caret");
            vm.detach();vm=new CaseWasm();vm.hardware=new PeripheralConsoleTest.Fixture();vm.load(snapshot);vm.bindDrive(hdd);
            vm.paste(" STITCH_OK");PeripheralConsoleTest.press(vm,28,13);
            PeripheralConsoleTest.await(vm,"STITCH_OK\n/home #");
            long before=System.nanoTime();
            vm.paste("echo STITCH_42");PeripheralConsoleTest.press(vm,203,0);
            PeripheralConsoleTest.press(vm,14,8);PeripheralConsoleTest.press(vm,28,13);
            PeripheralConsoleTest.await(vm,"STITCH_2\n/home #");
            System.out.println("Edit and echo elapsed ms: "+(System.nanoTime()-before)/1_000_000);
            vm.paste("fastfetch");PeripheralConsoleTest.press(vm,28,13);
            for(int i=0;i<3000 && !vm.terminal().contains("Uptime");i++){vm.tick();Thread.sleep(2);}
            if(!vm.terminal().contains(args.length>1?"OpenOS 1.8.9":"OpenOS LTS 1.9.0")||!vm.terminal().contains("Uptime"))throw new AssertionError(vm.terminal());
            if(vm.terminal().contains("Devices  "))throw new AssertionError("Unexpected component list");
            System.out.println(vm.terminal());
            PeripheralConsoleTest.await(vm,"/home #");
            vm.paste("stitch-edit lua sample.lua");PeripheralConsoleTest.press(vm,28,13);
            PeripheralConsoleTest.await(vm,"lua>");
            for(String row:new String[]{"local x = [=[hello","world]=]",".save"}){
                vm.paste(row);PeripheralConsoleTest.press(vm,28,13);
                PeripheralConsoleTest.await(vm,row.equals(".save")?"/home #":"lua>");
            }
            vm.paste("cat sample.lua");PeripheralConsoleTest.press(vm,28,13);
            PeripheralConsoleTest.await(vm,"world]=]\n/home #");
            System.out.println("Live color, Mnemosyne input restore and separate multiline editor passed.");
        }finally{vm.detach();}
        byte[] removed=change(cd,"remove",installed);
        if(!java.util.Arrays.equals(java.util.Arrays.copyOf(removed,os.length),os))throw new AssertionError("Original HDD bytes changed");
    }
}
