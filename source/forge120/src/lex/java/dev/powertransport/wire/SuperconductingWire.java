package dev.powertransport.wire;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.*;
import static net.minecraftforge.registries.ForgeRegistries.*;

@Mod(SuperconductingWire.ID)
public final class SuperconductingWire {
    public static final String ID="superconductingwire";
    static final DeferredRegister<Block> blocks = DeferredRegister.create(BLOCKS, ID);
    static final DeferredRegister<Item> items = DeferredRegister.create(ITEMS, ID);
    static final DeferredRegister<BlockEntityType<?>> tiles = DeferredRegister.create(BLOCK_ENTITY_TYPES, ID);
    static final DeferredRegister<MenuType<?>> menus = DeferredRegister.create(MENU_TYPES, ID);
    static final DeferredRegister<CreativeModeTab> tabs=DeferredRegister.create(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB,ID);
    static final RegistryObject<WireBlock> BLOCK = blocks.register("wire",WireBlock::new);
    static final RegistryObject<ItemTransfuserBlock> TRANSFUSER=blocks.register("item_transfuser",ItemTransfuserBlock::new);
    static final RegistryObject<WireItem> ITEM=items.register("wire",WireItem::new);
    static final java.util.List<RegistryObject<CapacitorBlock>> BANKS=new java.util.ArrayList<>();
    static final RegistryObject<BlockEntityType<WireTile>> WIRE=tiles.register("surface_wire",()->BlockEntityType.Builder.of(WireTile::new,BLOCK.get()).build(null));
    static final RegistryObject<BlockEntityType<ItemTransfuserTile>> PORT=tiles.register("item_transfuser",()->BlockEntityType.Builder.of(ItemTransfuserTile::new,TRANSFUSER.get()).build(null));
    static final RegistryObject<BlockEntityType<CapacitorTile>> BANK=tiles.register("capacitor",()->BlockEntityType.Builder.of(CapacitorTile::new,BANKS.stream().map(RegistryObject::get).toArray(Block[]::new)).build(null));
    static final RegistryObject<MenuType<CapacitorMenu>> CAP_MENU=menus.register("capacitor",()->IForgeMenuType.create((id,inv,buf)->new CapacitorMenu(id,(CapacitorTile)inv.player.level().getBlockEntity(buf.readBlockPos()))));
    static final RegistryObject<MenuType<TransfuserMenu>> PORT_MENU=menus.register("transfuser",()->IForgeMenuType.create((id,inv,buf)->new TransfuserMenu(id,inv.player,((ItemTransfuserTile)inv.player.level().getBlockEntity(buf.readBlockPos())).port(buf.readEnum(Direction.class)))));
    public SuperconductingWire(){
        var bus=FMLJavaModLoadingContext.get().getModEventBus();
        items.register("item_transfuser",()->TRANSFUSER.get().itemBlock());
        for(int t=0;t<5;t++){
            final int tier=t;
            String name=t==0?"capacitor":"capacitor_tier_"+(t+1);
            var b=blocks.register(name,()->new CapacitorBlock(tier));
            BANKS.add(b);
            items.register(name,()->new BlockItem(b.get(),new Item.Properties()));
        }
        tabs.register("exchange",()->CreativeModeTab.builder().title(Component.literal("Leviathan Exchange")).icon(()->WireItem.stack(0))
            .displayItems((p,out)->{for(int i=0;i<17;i++)out.accept(WireItem.stack(i));out.accept(TRANSFUSER.get());BANKS.forEach(b->out.accept(b.get()));}).build());
        blocks.register(bus);items.register(bus);tiles.register(bus);menus.register(bus);tabs.register(bus);
        MinecraftForge.EVENT_BUS.addListener(SuperconductingWire::end);
    }
    static void end(TickEvent.LevelTickEvent ev){
        if(ev.phase==TickEvent.Phase.END && !ev.level.isClientSide)CapacitorTile.flushGauges(ev.level);
    }
    static void open(ServerPlayer player, BlockPos pos, Direction mount){
        var be=player.level().getBlockEntity(pos);
        if(be instanceof CapacitorTile bank) NetworkHooks.openScreen(player,new SimpleMenuProvider((id,inv,p)->new CapacitorMenu(id,bank),Component.literal("Leviathan Capacitor")),pos);
        if(be instanceof ItemTransfuserTile port && port.port(mount)!=null)
            NetworkHooks.openScreen(player,new SimpleMenuProvider((id,inv,p)->new TransfuserMenu(id,p,port.port(mount)),Component.literal("Item Transfuser")),b->{b.writeBlockPos(pos);b.writeEnum(mount);});
    }
}
