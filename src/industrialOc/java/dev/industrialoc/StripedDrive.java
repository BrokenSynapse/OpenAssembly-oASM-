package dev.industrialoc;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** A transient logical disk backed by two independently persistent member items. */
final class StripedDrive {
    static final int STRIPE=4096;
    private static final String TAG="OpenAssemblyRaid0";
    private static final Map<ItemStack,StripedDrive> volumes=new WeakHashMap<>();
    final ItemStack first,second;
    private byte[] image;
    private StripedDrive(ItemStack a,ItemStack b){first=a;second=b;}
    static synchronized StripedDrive get(ItemStack disk){return volumes.get(disk);}
    static NBTTagCompound member(ItemStack disk){return disk.getSubCompound(TAG);}
    static boolean matches(ItemStack a,ItemStack b){
        NBTTagCompound x=member(a),y=member(b);
        return x!=null && y!=null && x.getInteger("Index")==0 && y.getInteger("Index")==1
            && x.hasUniqueId("Array") && x.getUniqueId("Array").equals(y.getUniqueId("Array"));
    }
    static void create(ItemStack a,ItemStack b){
        if(a==b || !(a.getItem() instanceof BootDrive) || a.getItem()!=b.getItem()
            || member(a)!=null || member(b)!=null || BootDrive.occupied(a)||BootDrive.occupied(b))
            throw new IllegalArgumentException("Select two blank drives of the same model and size.");
        UUID id=UUID.randomUUID();
        for(int i=0;i<2;i++){
            NBTTagCompound n=new NBTTagCompound();n.setUniqueId("Array",id);n.setInteger("Index",i);
            (i==0?a:b).setTagInfo(TAG,n);
        }
    }
    static synchronized ItemStack mount(ItemStack a,ItemStack b){
        if(!matches(a,b))return ItemStack.EMPTY;
        ItemStack disk=new ItemStack(a.getItem());
        disk.getOrCreateSubCompound("ArrayVolume");
        disk.getTagCompound().setUniqueId("IocBootId",member(a).getUniqueId("Array"));
        volumes.put(disk,new StripedDrive(a,b));return disk;
    }
    static final class Controller {
        private final Map<Integer,ItemStack> cache=new java.util.HashMap<>();
    ItemStack resolve(int bay,int count,java.util.function.IntFunction<ItemStack> physical){
        ItemStack a=physical.apply(bay);
        if(StripedDrive.member(a)==null)return a;
        if(StripedDrive.member(a).getInteger("Index")!=0)return ItemStack.EMPTY;
        for(int i=0;i<count;i++){
            ItemStack b=physical.apply(i);
            if(!StripedDrive.matches(a,b))continue;
            StripedDrive old=StripedDrive.get(cache.get(bay));
            if(old==null || old.first!=a || old.second!=b)cache.put(bay,StripedDrive.mount(a,b));
            return cache.get(bay);
        }
        return ItemStack.EMPTY;
    }
    }
    byte[] read(){
        if(image!=null)return image;
        byte[][] halves={member(first).getByteArray("Stripes"),member(second).getByteArray("Stripes")};
        byte[] result=new byte[halves[0].length+halves[1].length];
        for(int offset=0;offset<result.length;offset+=STRIPE){
            int stripe=offset/STRIPE;
            System.arraycopy(halves[stripe%2],stripe/2*STRIPE,result,offset,Math.min(STRIPE,result.length-offset));
        }
        return image=result;
    }
    void write(byte[] data){
        int pairs=data.length/(2*STRIPE),tail=data.length%(2*STRIPE);
        byte[][] halves={new byte[pairs*STRIPE+Math.min(tail,STRIPE)],new byte[pairs*STRIPE+Math.max(0,tail-STRIPE)]};
        for(int offset=0;offset<data.length;offset+=STRIPE){
            int stripe=offset/STRIPE;
            System.arraycopy(data,offset,halves[stripe%2],stripe/2*STRIPE,Math.min(STRIPE,data.length-offset));
        }
        member(first).setByteArray("Stripes",halves[0]);member(second).setByteArray("Stripes",halves[1]);image=data;
    }
}
