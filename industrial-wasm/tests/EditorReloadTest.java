package dev.industrialoc;

import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Exercise actual guest line editors on both sides of a case checkpoint. */
public final class EditorReloadTest {
    private static void waitFor(CaseWasm vm,String tail) throws Exception {
        long stop=System.nanoTime()+15_000_000_000L;
        while(vm.active() && System.nanoTime()<stop) {
            vm.tick();
            if(vm.terminal().trim().endsWith(tail.trim())) return;
            Thread.sleep(3);
        }
        throw new AssertionError("Expected "+tail+" in "+vm.terminal());
    }
    private static void keys(CaseWasm vm,String text) {
        for(char c:text.toCharArray()) vm.input(c);
    }
    private static void run(ItemStack disk,byte[] image,boolean os) throws Exception {
        CaseWasm vm=new CaseWasm();
        String prompt=os?"/home #":"lua>";
        String command=os?"echo 123":"123";
        String previous=os?"echo 13":"13";
        try {
            vm.coldBootDisk(image,2); vm.bindDrive(disk); vm.power();
            waitFor(vm,prompt);
            keys(vm,previous+"\n");waitFor(vm,"13\n"+prompt);
            keys(vm,"7\020");waitFor(vm,prompt+" "+previous);
            keys(vm,"\016");waitFor(vm,prompt+" 7");
            keys(vm,"\020\002");waitFor(vm,prompt+" "+previous);
            for(int i=0;i<25;i++){vm.tick();Thread.sleep(4);}
            String shown=vm.displayTerminal();
            if(shown.indexOf('\u258f')<0) throw new AssertionError("Missing caret: "+shown);
            NBTTagCompound nbt=new NBTTagCompound(); vm.save(nbt);vm.detach();
            vm=new CaseWasm();vm.load(nbt);vm.bindDrive(disk);
            keys(vm,"2\006\n");waitFor(vm,"123\n"+prompt);
            keys(vm,"\020");waitFor(vm,prompt+" "+command);
            if(!os) {
                keys(vm,"\n");
                waitFor(vm,"123\n"+prompt);
                keys(vm,"for i=1,12 do print('step',i); for j=1,20000 do local x=j*j end end\n");
                long limit=System.nanoTime()+10_000_000_000L;
                while(!vm.terminal().contains("step  2\n") && System.nanoTime()<limit){vm.tick();Thread.sleep(5);}
                if(!vm.terminal().contains("step  2\n") || vm.terminal().contains("step  12\n"))
                    throw new AssertionError("Missed middle of job");
                NBTTagCompound mid=new NBTTagCompound();vm.save(mid);vm.detach();
                vm=new CaseWasm();vm.load(mid);vm.bindDrive(disk);
                waitFor(vm,"step  12\n"+prompt);
                String output=vm.terminal();
                for(int i=1;i<=12;i++) {
                    String token="step  "+i+"\n";
                    if(output.indexOf(token)<0 || output.indexOf(token)!=output.lastIndexOf(token))
                        throw new AssertionError(token);
                }
                ItemStack replacement=new ItemStack(new BootDrive());
                byte[] before=BootDrive.blocks(disk).clone();
                BootDrive.commit(replacement,before.clone());
                vm.input('7'); vm.tick();
                if(!vm.bindDrive(replacement,0) || !vm.terminal().isEmpty()) throw new AssertionError("Swap retained checkpoint");
                waitFor(vm,prompt);
                if(!java.util.Arrays.equals(before,BootDrive.blocks(replacement))) throw new AssertionError("Replacement modified");
            }
            System.out.println(prompt+" history, draft, caret, insert and checkpoint resume passed");
        } finally {vm.detach();}
    }
    public static void main(String[] args) throws Exception {
        Bootstrap.register();
        InstallationCD cd=new InstallationCD(new FileInputStream(args[0]));
        ItemStack disk=new ItemStack(new BootDrive());
        BootDrive.commit(disk,cd.run("install",1,0,new byte[0],false).writes);
        byte[] image=BootDrive.read(disk,0);
        run(disk,image,false);
        BootDrive.commit(disk,Files.readAllBytes(Paths.get(args[1])));
        run(disk,image,true);
    }
}
