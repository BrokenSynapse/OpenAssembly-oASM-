package dev.industrialoc;

import java.util.regex.Pattern;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;

/** Compare one- and four-lane totals in installed guests and observe actual forks. */
public final class OsUsageTest {
    static String run(byte[] image, int lanes, String command, String prompt, String expression) throws Exception {
        ItemStack disk=new ItemStack(new BootDrive());
        BootDrive.commit(disk,image);
        CaseWasm vm=new CaseWasm();
        vm.hardware=new PeripheralConsoleTest.Fixture(){
            public IocClock clock(long t){
                IocClock clock=super.clock(t);
                clock.logicalThreads=clock.physicalCores=lanes;
                return clock;
            }
        };
        try {
            vm.coldBootDisk(BootDrive.read(disk,0),lanes);
            vm.bindDrive(disk);vm.power();
            BurmeseStitchTest.waitFor(vm,prompt);
            java.lang.reflect.Field field=CaseWasm.class.getDeclaredField("jobs");
            field.setAccessible(true);
            java.util.Map<?,?> jobs=(java.util.Map<?,?>)field.get(vm);
            vm.paste(command+"\n");
            long end=System.nanoTime()+90_000_000_000L;
            Pattern output=Pattern.compile(expression);
            int maxJobs=0;
            while(vm.active() && System.nanoTime()<end){
                vm.tick();
                maxJobs=Math.max(maxJobs,jobs.size());
                String terminal=vm.terminal().trim();
                java.util.regex.Matcher match=output.matcher(terminal);
                if(terminal.endsWith(prompt) && match.find()){
                    if((lanes>1)!=(maxJobs>0))throw new AssertionError("Unexpected worker count "+maxJobs);
                    System.out.println(command+" lanes="+lanes+" workers="+maxJobs+" bytes="+match.group(1));
                    return match.group(1);
                }
                Thread.sleep(3);
            }
            throw new AssertionError(vm.status()+" "+vm.terminal());
        }finally{vm.detach();}
    }
    static void compare(byte[] disk,String command,String expression)throws Exception{
        if(!run(disk,1,command,"/home #",expression).equals(run(disk,4,command,"/home #",expression)))
            throw new AssertionError("Disk usage differs across CPU counts");
    }
    public static void main(String[] args)throws Exception{
        Bootstrap.register();
        String dir="src/industrialOc/resources/assets/industrialoc/wasm";
        byte[] python=StitchTest.disc(dir,"python").run("install",1,0,new byte[0],false).writes;
        compare(StitchTest.change(StitchTest.disc(dir,"burmese"),"install",python),"du /lib/python3.15","(?m)^([0-9]+) /lib/python3.15$");
        byte[] lua=StitchTest.disc(dir,"lua551").run("install",1,0,new byte[0],false).writes;
        compare(StitchTest.change(StitchTest.disc(dir,"openos-lts"),"install",lua),"du -s /bin","(?m)^([0-9]+) +/bin$");
    }
}
