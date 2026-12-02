package dev.industrialoc;

import java.util.*;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/** Device 12 optical_drive transport. Time is measured in simulation ticks. */
final class RecordDeck {
    interface Port extends DiscMenu.Tray,dev.industrialoc.api.NativePeripheral {
        RecordDeck deck();
        boolean doorOpen();
        void setDoorOpen(boolean value);
        default String type(){return "optical_drive";}
        default Collection<String> methods(){return Arrays.asList("play","pause","resume","stop","getTitle","getDuration","getPosition","setVolume","getVolume","getState","setOutput","listOutputs");}
        default Object[] call(String method,Object[] args){return deck().call(this,method,args);}
    }
    private static final Map<String,Double> lengths=new HashMap<>();
    static {
        String[] names={"11","13","blocks","cat","chirp","far","mall","mellohi","stal","strad","wait","ward"};
        double[] seconds={71.111,178.085,345.913,185.343,185.583,174.462,197.218,96.198,150.857,188.167,237.885,251.393};
        for(int i=0;i<names.length;i++)lengths.put("minecraft:record_"+names[i],seconds[i]);
    }
    java.util.UUID chassis;
    net.minecraft.util.math.BlockPos sink=net.minecraft.util.math.BlockPos.ORIGIN,host=sink;
    boolean notes;String output="";
    String record="",state="stopped";
    long offset,start;
    float volume=1;
    int serial;
    static String record(ItemStack s){return s.getItem() instanceof ItemRecord?s.getItem().getRegistryName().toString():"";}
    long position(long now){return offset+("playing".equals(state)?Math.max(0,now-start):0);}
    void reset(){record="";state="stopped";offset=0;serial++;}
    void sync(TileEntity t){
        t.markDirty();
        AudioWire.send(t,this);
        if(t.getWorld()!=null && !t.getWorld().isRemote)t.getWorld().notifyBlockUpdate(t.getPos(),t.getWorld().getBlockState(t.getPos()),t.getWorld().getBlockState(t.getPos()),2);
    }
    void tick(Port p){
        TileEntity t=(TileEntity)p;
        if(t.getWorld().isRemote)return;
        if(state.equals("stopped"))return;
        long now=t.getWorld().getTotalWorldTime();
        Double length=lengths.get(record);
        if(p.doorOpen() || !record.equals(record(p.medium())) ||
                length!=null && position(now)>=Math.ceil(length*20)){
            reset();sync(t);return;
        }
        if(now%20==0){
            if(!AudioBus.valid(t.getWorld(),this,p)){reset();sync(t);return;}
            AudioWire.send(t,this);
        }
    }
    Object[] call(Port p,String method,Object[] args){
        TileEntity t=(TileEntity)p;long now=t.getWorld().getTotalWorldTime();
        String id=record(p.medium());
        if(!method.equals("setVolume") && args.length!=0)throw new IllegalArgumentException("Unexpected arguments");
        switch(method){
            case "getTitle":return new Object[]{id.isEmpty()?null:p.medium().hasDisplayName()?p.medium().getDisplayName():id.substring(id.indexOf(':')+1).replaceFirst("^record_","")};
            case "getDuration":return new Object[]{lengths.get(id)};
            case "getPosition":return new Object[]{position(now)/20.0};
            case "getState":return new Object[]{state};
            case "getVolume":return new Object[]{(double)volume};
            case "setVolume":
                if(args.length!=1 || !(args[0] instanceof Number))throw new IllegalArgumentException("Expected volume from 0 to 1");
                double v=((Number)args[0]).doubleValue();
                if(!Double.isFinite(v)||v<0||v>1)throw new IllegalArgumentException("Volume outside 0 to 1");
                volume=(float)v;break;
            case "play":
                if(id.isEmpty()||p.doorOpen())return new Object[]{false,"Insert a music record and close the tray"};
                record=id;state="playing";offset=0;start=now;serial++;break;
            case "pause":
                if(!state.equals("playing"))return new Object[]{false};
                offset=position(now);state="paused";serial++;break;
            case "resume":
                if(!state.equals("paused") || !id.equals(record) || p.doorOpen())return new Object[]{false};
                start=now;state="playing";serial++;break;
            case "stop":reset();break;
            default:throw new IllegalArgumentException("Unknown playback method");
        }
        sync(t);return new Object[]{true};
    }
    NBTTagCompound save(){NBTTagCompound n=new NBTTagCompound();if(chassis!=null)n.setUniqueId("RackOwner",chassis);n.setString("record",record);WorldPosition.save(n,"Sink",sink);WorldPosition.save(n,"Host",host);n.setString("Output",output);n.setBoolean("Notes",notes);n.setString("state",state);
        n.setLong("offset",offset);n.setLong("start",start);n.setFloat("volume",volume);n.setInteger("serial",serial);return n;}
    void load(NBTTagCompound n){chassis=n.hasUniqueId("RackOwner")?n.getUniqueId("RackOwner"):null;sink=WorldPosition.load(n,"Sink");host=WorldPosition.load(n,"Host");output=n.getString("Output");notes=n.getBoolean("Notes");record=n.getString("record");state=n.hasKey("state")?n.getString("state"):"stopped";
        offset=n.getLong("offset");start=n.getLong("start");volume=n.hasKey("volume")?n.getFloat("volume"):1;serial=n.getInteger("serial");}
}
