package dev.industrialoc;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.nbt.NBTTagCompound;

/** Independently roll back the case checkpoint and an external target at commit boundaries. */
public final class PeripheralFaultTest {
    static final byte[] CALL={2,0,1,97,0,1,109,0};
    static class Loss extends Error {}
    static class Target implements WasmHost,PeripheralCalls.Endpoint {
        int value, calls;
        boolean server=true,loss;
        String policy;
        Target(String policy){this.policy=policy;}
        public String type(){return "fixture";}
        public Collection<String> methods(){return Collections.singleton("m");}
        public Map<String,PeripheralCalls.Endpoint> discover(){return Collections.singletonMap("a",this);}
        public Object[] call(String m,Object[] args){
            calls++;
            if(policy.equals("idempotent-set"))value=7;
            if(policy.equals("at-least-once"))value++;
            if(loss)throw new Loss();
            return new Object[]{value};
        }
        public boolean onSimulationThread(){return server;}
        public void markChanged(){}
        public IocClock clock(long ticks){return null;}
    }
    static void stage(CaseWasm vm) throws Exception {
        NBTTagCompound barrier=new NBTTagCompound();
        barrier.setByteArray("PeripheralCall0",CALL);
        Field f=CaseWasm.class.getDeclaredField("flight");f.setAccessible(true);
        f.set(vm,CompletableFuture.completedFuture(barrier));
    }
    static CaseWasm restore(NBTTagCompound tag,Target t){
        CaseWasm vm=new CaseWasm();vm.hardware=t;vm.load(tag.copy());return vm;
    }
    static NBTTagCompound save(CaseWasm vm){NBTTagCompound tag=new NBTTagCompound();vm.save(tag);return tag;}
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception {
        NBTTagCompound before=new NBTTagCompound();before.setInteger("DiskCores",1);before.setBoolean("WasmSelected",true);
        for(String policy:new String[]{"read","idempotent-set","at-least-once"}){
            for(int phase=0;phase<5;phase++){
                Target target=new Target(policy);CaseWasm vm=restore(before,target);
                stage(vm);target.server=false;vm.tick();check(target.calls==0);target.server=true;
                NBTTagCompound durable=before;
                if(phase==1){target.loss=true;try{vm.tick();throw new AssertionError();}catch(Loss expected){}target.loss=false;}
                if(phase>=2){vm.tick();check(target.calls==1);}
                if(phase>=3)durable=save(vm);
                if(phase==3)target.value=0; // Case saved first. Target chunk still has old contents.
                vm=restore(durable,target);
                if(phase<3){stage(vm);vm.tick();}
                int calls=phase==1 || phase==2?2:1;
                check(target.calls==calls);
                check(target.value==(phase==3 || policy.equals("read")?0:policy.equals("idempotent-set")?7:calls));
                byte[] reply=save(vm).getCompoundTag("DiskCheckpoint").getByteArray("PeripheralResult0");
                check(reply.length==11 && reply[0]==1);
                if(phase==3 && !policy.equals("read"))check(reply[10]!=target.value);
            }
        }
        PeripheralBudget.Window machine=new PeripheralBudget.Window(),server=new PeripheralBudget.Window();
        check(PeripheralBudget.reserve(machine,server,1,32));check(!PeripheralBudget.reserve(machine,server,1,1));
        check(PeripheralBudget.reserve(machine,server,2,1));
        System.out.println("Five recovery cuts x three replay classes, thread guard, saved replies and tick budget passed.");
    }
}
