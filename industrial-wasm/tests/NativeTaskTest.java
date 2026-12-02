package dev.industrialoc;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Boot the packaged shells and exercise the host scheduler with their ordinary command input. */
public final class NativeTaskTest {
    static void input(CaseWasm vm,String command,String suffix)throws Exception{
        vm.paste(command+"\n");BurmeseStitchTest.waitFor(vm,suffix);
    }
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        for(String os:args){
            boolean devkit=os.equals("devkit"),lua=os.equals("openos-lts");
            InstallationCD system=new InstallationCD("ioc-"+os);
            CaseWasm vm=new CaseWasm();vm.hardware=new PeripheralConsoleTest.Fixture();
            ItemStack disk=new ItemStack(new BootDrive());
            try{
                byte[] image;
                if(devkit)image=system.system();
                else{
                    byte[] raw=new byte[0];
                    if(lua||os.equals("burmese"))
                        raw=new InstallationCD(lua?"ioc-lua551":"ioc-python").run("install",1,0,raw,false).writes;
                    BootDrive.commit(disk,system.run("install",1,0,raw,raw.length>0).writes);
                    image=BootDrive.read(disk,0);
                }
                vm.coldBootDisk(image,2);vm.bindDrive(disk);vm.power();
                String prompt=devkit?"DEVKIT>":"/home #";
                BurmeseStitchTest.waitFor(vm,prompt);
                if(devkit){
                    input(vm,"bg -j 1 devices","Task 1\nDEVKIT>");
                }else{
                    input(vm,"bg -j 1 sleep 600","Task 1\n/home #");
                    input(vm,"echo terminal-alive","terminal-alive\n/home #");
                    if(!vm.taskControl(131)||vm.terminal().contains("terminal-alive"))throw new AssertionError("Focus isolation failed");
                    vm.taskControl(132);
                    if(!vm.terminal().contains("terminal-alive"))throw new AssertionError("Missing main terminal");
                    NBTTagCompound saved=new NBTTagCompound();
                    vm.save(saved);vm.load(saved);vm.bindDrive(disk);
                    if(saved.getCompoundTag("NativeJobs").getCompoundTag("1").getInteger("TaskLaneIndex")!=1||saved.getCompoundTag("NativeJobs").getSize()!=1)throw new AssertionError("Missing saved task: "+vm.terminal());
                    vm.taskControl(130);
                    if(!vm.taskControl(133))throw new AssertionError("Kill failed");
                    NBTTagCompound after=new NBTTagCompound();vm.save(after);
                    if(after.getCompoundTag("NativeJobs").getSize()!=0||after.getCompoundTag("JobResults").getInteger("1")!=130)
                        throw new AssertionError("Killed task still present");
                    input(vm,"fg echo foreground-finished","Task 2\n/home #");
                    if(os.equals("burmese")){
                        input(vm,"python",">>>");
                        input(vm,"import tasks",">>>");
                        input(vm,"worker = tasks.start(sum, [4, 5, 6], lane=1)",">>>");
                        input(vm,"print(tasks.join(worker))","15\n>>>");
                    }
                }
                System.out.println(os+" native tasks passed");
            }finally{vm.detach();}
        }
    }
}
