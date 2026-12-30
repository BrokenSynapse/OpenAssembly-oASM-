package dev.industrialoc;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.minecraftforge.network.NetworkRegistry;

import li.cil.oc.api.Driver;
import li.cil.oc.api.FileSystem;
import li.cil.oc.api.Items;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.ManagedEnvironment;

final class OcPlatform {


   static void flush(Level world) {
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







   static void init(IndustrialOC mod) {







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

   }

   static void companion() {
      Items.registerFloppy(
         "OpenAssembly Companion",ForgeContent.id("companion"),
         DyeColor.GRAY,
         () -> FileSystem.asReadOnly(FileSystem.fromResource(ForgeContent.id("industrial_pair"))),
         true
      );
   }
}
