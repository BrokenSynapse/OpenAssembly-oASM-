package dev.industrialoc;

import java.util.*;
import net.minecraft.nbt.NBTTagCompound;

/** Exercise cut points with a CC-style event that may arrive after the case disappears. */
public final class PeripheralTokenTest {
    static final class Delayed implements PeripheralAsync.Endpoint {
        PeripheralAsync.Ticket ticket;
        int closes,calls;
        public String type(){return "async_test";}
        public Collection<String> methods(){return Collections.singleton("work");}
        public Object[] call(String m,Object[] a){throw new AssertionError();}
        public void begin(String m,Object[] a,String e,PeripheralAsync.Ticket t){
            calls++;ticket=t;t.onClose(()->closes++);
        }
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static long start(PeripheralAsync state,Delayed d,int ttl)throws Exception {
        return state.accept(d,"work",new Object[0],"done",ttl);
    }
    public static void main(String[] args)throws Exception{
        Delayed d=new Delayed();PeripheralAsync state=new PeripheralAsync();
        state.startEpoch(new NBTTagCompound());long token=start(state,d,3);
        check("pending".equals(state.poll(token)[0]));
        NBTTagCompound saved=state.checkpoint();PeripheralAsync.Ticket stale=d.ticket;
        state.detach();state=new PeripheralAsync();state.startEpoch(saved);
        stale.complete("late");check("interrupted, outcome unknown".equals(state.poll(token)[0]));
        long timeout=start(state,d,2);saved=state.checkpoint();state.startEpoch(saved);
        check("pending".equals(state.poll(timeout)[0]));saved=state.checkpoint();state.startEpoch(saved);
        d.ticket.complete("late");check("timeout, outcome unknown".equals(state.poll(timeout)[0]));
        long done=start(state,d,1);d.ticket.complete("original");d.ticket.complete("duplicate");saved=state.checkpoint();
        state.detach();state=new PeripheralAsync();state.startEpoch(saved);
        Object[] reply=state.poll(done);check("completed".equals(reply[0]) && Arrays.equals((byte[])reply[1],PeripheralCalls.pack(new Object[]{"original"})));
        check(d.calls==3 && d.closes==3);
        try{state.poll(done);throw new AssertionError();}catch(IllegalArgumentException expected){}
        System.out.println("Saved acceptance, unknown restore, epoch timeout, late/duplicate suppression and saved completion passed.");
    }
}
