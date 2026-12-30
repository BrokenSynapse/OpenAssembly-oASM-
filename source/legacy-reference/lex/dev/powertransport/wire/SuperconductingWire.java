package dev.powertransport.wire;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent.Register;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.Mod.Instance;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.registry.GameRegistry;

@Mod(
   modid = "superconductingwire",
   name = "Leviathan Exchange",
   version = "1.0.0",
   acceptedMinecraftVersions = "[1.12.2]",
   dependencies = "required-after:powertransportapi@[1.0.0,2.0.0);after:projecte"
)
@EventBusSubscriber(modid = "superconductingwire")
public final class SuperconductingWire {
   public static final String ID = "superconductingwire";
   @Instance("superconductingwire")
   public static SuperconductingWire instance;
   static final WireBlock BLOCK = new WireBlock();
   static final WireItem ITEM = new WireItem();
   static final ItemTransfuserBlock TRANSFUSER = new ItemTransfuserBlock();
   static final CapacitorBlock[] CAPACITORS = new CapacitorBlock[]{
      new CapacitorBlock(0), new CapacitorBlock(1), new CapacitorBlock(2), new CapacitorBlock(3), new CapacitorBlock(4)
   };

   @SubscribeEvent
   public static void finishWorldTick(WorldTickEvent event) {
      if (!event.world.field_72995_K && event.phase == Phase.END) {
         CapacitorTile.flushGauges(event.world);
      }
   }

   @EventHandler
   public void registerTile(FMLPreInitializationEvent event) {
      GameRegistry.registerTileEntity(WireTile.class, new ResourceLocation("superconductingwire", "surface_wire"));
      GameRegistry.registerTileEntity(ItemTransfuserTile.class, new ResourceLocation("superconductingwire", "item_transfuser"));
      GameRegistry.registerTileEntity(CapacitorTile.class, new ResourceLocation("superconductingwire", "capacitor"));
      NetworkRegistry.INSTANCE.registerGuiHandler(this, new TransfuserMenu.Handler());
   }

   @SubscribeEvent
   public static void registerBlocks(Register<Block> event) {
      event.getRegistry().register(((Block)BLOCK.setRegistryName("superconductingwire", "surface_wire")).func_149663_c("superconductingwire.surface_wire"));
      event.getRegistry()
         .register(
            ((Block)TRANSFUSER.setRegistryName("superconductingwire", "item_transfuser"))
               .func_149663_c("superconductingwire.item_transfuser")
               .func_149647_a(CreativeTabs.field_78028_d)
         );

      for (CapacitorBlock bank : CAPACITORS) {
         String path = bank.tier == 0 ? "capacitor" : "capacitor_tier_" + (bank.tier + 1);
         event.getRegistry()
            .register(
               ((Block)bank.setRegistryName("superconductingwire", path))
                  .func_149663_c("superconductingwire." + path)
                  .func_149647_a(CreativeTabs.field_78028_d)
            );
      }
   }

   @SubscribeEvent
   public static void registerItems(Register<Item> event) {
      event.getRegistry().register(((Item)ITEM.setRegistryName("superconductingwire", "wire")).func_77637_a(CreativeTabs.field_78028_d));
      event.getRegistry().register(TRANSFUSER.itemBlock().setRegistryName(TRANSFUSER.getRegistryName()));

      for (CapacitorBlock bank : CAPACITORS) {
         event.getRegistry().register(new ItemBlock(bank).setRegistryName(bank.getRegistryName()));
      }
   }
}
