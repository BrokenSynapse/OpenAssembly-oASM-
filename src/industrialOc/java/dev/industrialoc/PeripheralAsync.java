package dev.industrialoc;

import java.util.*;
import net.minecraft.nbt.NBTTagCompound;

/** Private per-case completions. Only encoded results and deadlines cross a checkpoint. */
final class PeripheralAsync {
    interface Endpoint extends PeripheralCalls.Endpoint {
        void begin(String method,Object[] args,String event,Ticket ticket) throws Exception;
    }
    static final class Ticket {
        private boolean closed;
        private byte[] reply;
        private Runnable cleanup;
        synchronized void complete(Object... values){
            if(!closed && reply==null)reply=PeripheralCalls.pack(values);
        }
        synchronized void encoded(byte[] result){if(!closed && reply==null)reply=result;}
        synchronized byte[] result(){return reply;}
        void onClose(Runnable action){cleanup=action;}
        void close(){
            synchronized(this){closed=true;}
            if(cleanup!=null){try{cleanup.run();}catch(RuntimeException e){
                org.apache.logging.log4j.LogManager.getLogger("industrialoc").warn("Peripheral detach failed",e);
            }finally{cleanup=null;}}
        }
    }
    private final Map<String,Ticket> live=new HashMap<>();
    private NBTTagCompound records=new NBTTagCompound();
    private long epoch,sequence;
    void startEpoch(NBTTagCompound previous){
        records=previous.getCompoundTag("Tokens").copy();
        epoch=previous.getLong("Epoch")+1;
        sequence=previous.getLong("Sequence");
        for(String key:records.getKeySet()){
            NBTTagCompound r=records.getCompoundTag(key);
            if(r.hasKey("State"))continue;
            Ticket t=live.get(key);
            byte[] answer=t==null?null:t.result();
            if(answer!=null){r.setString("State","completed");r.setByteArray("Reply",answer);}
            else if(t==null || epoch>=r.getLong("Deadline"))
                r.setString("State",t==null?"interrupted, outcome unknown":"timeout, outcome unknown");
            else continue;
            if(t!=null){live.remove(key);t.close();}
        }
    }
    long accept(Endpoint e,String method,Object[] args,String event,int timeout)throws Exception {
        if(records.getSize()>=8)throw new IllegalStateException("Eight outstanding tokens; collect completed results");
        if(timeout<1 || timeout>4096 || event.isEmpty() || event.length()>64)throw new IllegalArgumentException("Invalid event or epoch timeout");
        long id=++sequence;
        String key=Long.toString(id);
        Ticket ticket=new Ticket();
        NBTTagCompound r=new NBTTagCompound();r.setLong("Deadline",epoch+timeout);
        records.setTag(key,r);live.put(key,ticket);
        try{e.begin(method,args,event,ticket);}
        catch(Exception failure){
            // A provider may already have issued its effect before throwing.
            r.setString("State","interrupted, outcome unknown");
            live.remove(key);ticket.close();
        }
        return id;
    }
    Object[] poll(long id){
        String key=Long.toString(id);
        if(!records.hasKey(key))throw new IllegalArgumentException("Unknown or collected token");
        NBTTagCompound r=records.getCompoundTag(key);
        if(!r.hasKey("State"))return new Object[]{"pending"};
        records.removeTag(key);
        return r.hasKey("Reply")?new Object[]{r.getString("State"),r.getByteArray("Reply")}:new Object[]{r.getString("State")};
    }
    NBTTagCompound checkpoint(){
        // Include completions already received at the cut, even for newly accepted calls.
        for(Map.Entry<String,Ticket> entry:new ArrayList<>(live.entrySet())){
            byte[] answer=entry.getValue().result();
            if(answer!=null){
                NBTTagCompound r=records.getCompoundTag(entry.getKey());
                r.setString("State","completed");r.setByteArray("Reply",answer);
                live.remove(entry.getKey()).close();
            }
        }
        NBTTagCompound n=new NBTTagCompound();n.setTag("Tokens",records.copy());n.setLong("Epoch",epoch);n.setLong("Sequence",sequence);return n;
    }
    void detach(){for(Ticket t:live.values())t.close();live.clear();}
}
