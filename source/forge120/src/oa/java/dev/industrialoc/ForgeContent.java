package dev.industrialoc;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.*;
import net.minecraft.network.chat.Component;

final class ForgeContent {
    static final Map<Object,ResourceLocation> ids=new IdentityHashMap<>();
    static final Map<ResourceLocation,Item> items=new LinkedHashMap<>();
    static final Map<ResourceLocation,Block> blocks=new LinkedHashMap<>();
    static final Map<Class<?>,BlockEntityType<?>> types=new HashMap<>();
    static EntityType<OfficeChair.Seat> seat;
    static ResourceLocation id(String id){return new ResourceLocation("industrialoc",id);}
    static <T>T name(T obj,String key){return name(obj,id(key));}
    static <T>T name(T obj,ResourceLocation key){ids.put(obj,Objects.requireNonNull(key));return obj;}
    static ResourceLocation key(Object obj){
        if(ids.containsKey(obj))return ids.get(obj);
        return obj instanceof Block b?ForgeRegistries.BLOCKS.getKey(b):ForgeRegistries.ITEMS.getKey((Item)obj);
    }
    static Item blockItem(Block block){return name(new BlockItem(block,new Item.Properties()),key(block));}
    static final class Entries<T> implements Iterable<T>{
        private final Map<ResourceLocation,T> objects;
        private final RegisterEvent.RegisterHelper<T> helper;
        Entries(Map<ResourceLocation,T> objects,RegisterEvent.RegisterHelper<T> helper){this.objects=objects;this.helper=helper;}
        Entries<T> getRegistry(){return this;}
        public Iterator<T> iterator(){return objects.values().iterator();}
        void registerAll(T... array){for(T t:array)register(t);}
        void register(T value){
            var id=Objects.requireNonNull(key(value),String.valueOf(value.getClass()));
            if(objects.putIfAbsent(id,value)==null)helper.register(id,value);
            else if(objects.get(id)!=value)throw new IllegalStateException("Duplicate "+id);
        }
        T getValue(ResourceLocation key){return objects.get(key);}
        boolean containsKey(ResourceLocation key){return objects.containsKey(key);}
    }
    static void register(RegisterEvent event){
        event.register(Registries.RECIPE_SERIALIZER,h->h.register(id("silicon"),SiliconRecipe.SERIALIZER));
        event.register(Registries.MENU,h->h.register(id("computer"),ComputerMenus.TYPE));
        event.register(Registries.BLOCK,h->IndustrialOC.blocks(new Entries<>(blocks,h)));
        event.register(Registries.ITEM,h->IndustrialOC.items(new Entries<>(items,h)));
        event.register(Registries.CREATIVE_MODE_TAB,h->h.register(id("assembly"),CreativeModeTab.builder()
          .title(Component.literal("OpenAssembly")).icon(()->new ItemStack(IndustrialOC.APOLLYON))
          .displayItems((p,out)->{NonNullList<ItemStack> list=NonNullList.create();new Catalogue().displayAllRelevantItems(list);list.forEach(out::accept);}).build()));
        event.register(Registries.ENTITY_TYPE,h->{
            seat=EntityType.Builder.<OfficeChair.Seat>of((t,l)->new OfficeChair.Seat(l),MobCategory.MISC)
                .noSave().noSummon().sized(.01f,.01f).clientTrackingRange(4).updateInterval(20).build("industrialoc:chair_seat");
            h.register(id("chair_seat"),seat);
        });
        event.register(Registries.BLOCK_ENTITY_TYPE,h->{
            tile(h,"server_rack",RackTile.class,RackTile::new);
            tile(h,"rack_power_tap",RackPowerTap.class,RackPowerTap::new);
            tile(h,"satellite_relay",SatelliteRelay.Port.class,SatelliteRelay.Port::new);
            tile(h,"redstone_io",RedstoneIO.Port.class,RedstoneIO.Port::new);
            tile(h,"panel_io",PanelIO.Port.class,PanelIO.Port::new);
            tile(h,"gauge_display",GaugeDisplay.Port.class,GaugeDisplay.Port::new);
            tile(h,"wall_plate",Outlet.Through.class,Outlet.Through::new);
            tile(h,"wall_outlet",Outlet.Socket.class,Outlet.Socket::new);
            if(IndustrialOC.HAS_OC){
               tile(h,"bus_cable",OcBusCable.class,OcBusCable::new);
               tile(h,"drive_stack",PairedDrive.class,PairedDrive::new);
               tile(h,"floppy_drive",OcFloppyTray.class,OcFloppyTray::new);
               tile(h,"cdrom",OpticalTray.class,OpticalTray::new);
               tile(h,"case",IndustrialCase.class,IndustrialCase::new);
               tile(h,"gpu_server",GpuServer.class,GpuServer::new);
               tile(h,"monitor",IndustrialMonitor.class,IndustrialMonitor::new);
            }else{
               tile(h,"case",NativeCase.class,NativeCase::new);
               tile(h,"monitor",NativePanel.class,NativePanel::new);
               tile(h,"cdrom",NativeTray.class,NativeTray::new);
            }
        });
    }
    static Class<?> part(BlockState s) {
        Block b=s.getBlock();
        if(b==IndustrialOC.RACK)return s.getValue(ServerRack.TOP)?RackPowerTap.class:RackTile.class;
        if(b instanceof DesktopCaseBlock)return RackTile.class;
        if(b instanceof SatelliteRelay)return SatelliteRelay.Port.class;
        if(b instanceof RedstoneIO)return RedstoneIO.Port.class;
        if(b instanceof PanelIO)return PanelIO.Port.class;
        if(b instanceof GaugeDisplay)return GaugeDisplay.Port.class;
        if(b instanceof Outlet)return b==Outlet.INSTANCE?Outlet.Socket.class:Outlet.Through.class;
        if(b==IndustrialOC.CDROM)return IndustrialOC.HAS_OC?OpticalTray.class:NativeTray.class;
        if(b==IndustrialOC.CASE)return IndustrialOC.HAS_OC?IndustrialCase.class:NativeCase.class;
        if(b==IndustrialOC.CRT||b==IndustrialOC.MONITOR)return IndustrialOC.HAS_OC?IndustrialMonitor.class:NativePanel.class;
        if(b==IndustrialOC.GPU_SERVER)return GpuServer.class;
        if(b==IndustrialOC.CABLE&&IndustrialOC.HAS_OC)return OcBusCable.class;
        if(b instanceof WideDrive w)return (w.mask&2)==0?OcFloppyTray.class:PairedDrive.class;
        if(b==IndustrialOC.STACK)return PairedDrive.class;
        if(b==IndustrialOC.FLOPPY)return OcFloppyTray.class;
        return null;
    }
    static <T extends BlockEntity> void tile(RegisterEvent.RegisterHelper<BlockEntityType<?>> h,String key,Class<T> cls,BlockEntityType.BlockEntitySupplier<T> supplier){
        var valid=blocks.values().stream().filter(b->b.getStateDefinition().getPossibleStates().stream().anyMatch(s->part(s)==cls)).toArray(Block[]::new);
        var type=BlockEntityType.Builder.of(supplier,valid).build(null);
        types.put(cls,type);h.register(id(key),type);
    }
}
class PartItem extends Item {
    PartItem(){this(1);}
    PartItem(int size){super(new Item.Properties().stacksTo(size));}
}
