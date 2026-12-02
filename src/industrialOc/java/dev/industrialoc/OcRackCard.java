package dev.industrialoc;
import li.cil.oc.api.Driver;
import li.cil.oc.api.Items;
import li.cil.oc.api.driver.DriverItem;
import li.cil.oc.api.driver.item.Slot;
import net.minecraft.item.ItemStack;
final class OcRackCard {
    private final IndustrialCase host=new IndustrialCase();
    private final java.util.Map<Integer,li.cil.oc.api.network.ManagedEnvironment> mounted=new java.util.HashMap<>();
    private final RackBlade blade;
    OcRackCard(RackBlade blade){
        this.blade=blade;
        host.setWorld(blade.rack.getWorld());
        host.setPos(blade.rack.getPos());
        li.cil.oc.api.Network.joinNewNetwork(host.node());
        for(int i=RackBlade.GPU;i<RackBlade.COUNT;i++){
            int group=blade.group(i);
            if(group!=RackBlade.GPU && group!=RackBlade.CARD)continue;
            ItemStack stack=blade.parts.getStackInSlot(i);
            if(stack.isEmpty() || stack.getItem() instanceof GraphicsCard || isInternetCard(stack))continue;
            DriverItem driver=Driver.driverFor(stack);
            if(driver==null)continue;
            li.cil.oc.api.network.ManagedEnvironment env=driver.createEnvironment(stack,host);
            if(env==null || env.node()==null)continue;
            env.load(driver.dataTag(stack));
            host.node().connect(env.node());mounted.put(i,env);
        }
    }
    void tick(){for(li.cil.oc.api.network.ManagedEnvironment env:mounted.values())if(env.canUpdate())env.update();}
    void discover(java.util.Map<String,PeripheralCalls.Endpoint> devices){CasePeripherals.addNetwork(devices,host.node(),host.machine());}
    void save(){mounted.forEach((slot,env)->{ItemStack stack=blade.parts.getStackInSlot(slot);env.save(Driver.driverFor(stack).dataTag(stack));});}
    void close(){save();for(li.cil.oc.api.network.ManagedEnvironment env:mounted.values())env.node().remove();host.node().remove();}
    static boolean isInternetCard(ItemStack stack){
        li.cil.oc.api.detail.ItemInfo info=Items.get(stack);
        return info!=null && "internetcard".equalsIgnoreCase(info.name());
    }
    static boolean accepts(ItemStack stack,boolean graphicsSlot){
        if(isInternetCard(stack))return false;
        DriverItem driver=Driver.driverFor(stack);
        if(driver==null || !Slot.Card.equals(driver.slot(stack))) return false;
        li.cil.oc.api.detail.ItemInfo info=Items.get(stack);
        return graphicsSlot || info==null || !info.name().toLowerCase(java.util.Locale.ROOT).startsWith("graphicscard");
    }
}
