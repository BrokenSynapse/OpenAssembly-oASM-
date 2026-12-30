package dev.industrialoc;

import li.cil.oc.api.Driver;
import li.cil.oc.api.FileSystem;
import li.cil.oc.api.Items;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.ManagedEnvironment;
import net.minecraft.block.Block;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.registry.GameRegistry;

final class OcPlatform {
   static TileEntity cable() {
      return new OcBusCable();
   }

   static void flush(World world) {
      IndustrialCase.flushInput(world);
   }

   static Block block(int kind) {
      switch (kind) {
         case 0:
            return new HardwareBlock(false);
         case 1:
            return new HardwareBlock(true);
         case 2:
            return new OpticalDriveBlock();
         default:
            return new MonitorBlock();
      }
   }

   static TileEntity floppy() {
      return new OcFloppyTray();
   }

   static TileEntity optical() {
      return new OpticalTray();
   }

   static TileEntity stack() {
      return new PairedDrive();
   }

   static void init(IndustrialOC mod) {
      GameRegistry.registerTileEntity(OcBusCable.class, new ResourceLocation("industrialoc", "bus_cable"));
      GameRegistry.registerTileEntity(PairedDrive.class, new ResourceLocation("industrialoc", "drive_stack"));
      GameRegistry.registerTileEntity(OcFloppyTray.class, new ResourceLocation("industrialoc", "floppy_drive"));
      GameRegistry.registerTileEntity(OpticalTray.class, new ResourceLocation("industrialoc", "cdrom"));
      GameRegistry.registerTileEntity(IndustrialCase.class, new ResourceLocation("industrialoc", "case"));
      GameRegistry.registerTileEntity(GpuServer.class, new ResourceLocation("industrialoc", "gpu_server"));
      GameRegistry.registerTileEntity(IndustrialMonitor.class, new ResourceLocation("industrialoc", "monitor"));
      Driver.add(new HardwareDrivers.RamDriver(IndustrialOC.VM_MEMORY, -1));
      Driver.add(new HardwareDrivers.PartDriver(IndustrialOC.EEPROM, "eeprom"));
      Driver.add(new HardwareDrivers.BusDriver(IndustrialOC.BUS));

      for (Item drive : new Item[]{IndustrialOC.DRIVE, IndustrialOC.BROWN32, IndustrialOC.VELOCIREX, IndustrialOC.X30K, IndustrialOC.SIMTONGUE}) {
         Driver.add(new HardwareDrivers.DriveDriver(drive));
      }

      Driver.add(new HardwareDrivers.PartDriver(IndustrialOC.TORR, "card"));
      Driver.add(new HardwareDrivers.PartDriver(IndustrialOC.TORR_B105, "card"));

      for (Item card : new Item[]{IndustrialOC.GPU, IndustrialOC.GPU_8800, IndustrialOC.TITAN, IndustrialOC.QUINTO, IndustrialOC.TITAN_S}) {
         Driver.add(new HardwareDrivers.PartDriver(card, "card") {
            @Override
            public ManagedEnvironment createEnvironment(ItemStack stack, EnvironmentHost host) {
               return new IndustrialGraphics();
            }
         });
      }

      NetworkRegistry.INSTANCE.registerGuiHandler(mod, new HardwareMenu.Handler());
   }

   static void companion() {
      Items.registerFloppy(
         "OpenAssembly Companion",
         EnumDyeColor.GRAY,
         () -> FileSystem.asReadOnly(FileSystem.fromClass(IndustrialOC.class, "industrialoc", "industrial_pair")),
         true
      );
   }
}
