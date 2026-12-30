package dev.industrialoc;

import java.util.Collection;
import java.util.UUID;
import li.cil.oc.api.FileSystem;
import li.cil.oc.api.Machine;
import li.cil.oc.api.driver.DriverItem;
import li.cil.oc.api.driver.item.CallBudget;
import li.cil.oc.api.driver.item.Memory;
import li.cil.oc.api.driver.item.MutableProcessor;
import li.cil.oc.api.fs.Label;
import li.cil.oc.api.machine.Architecture;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.ManagedEnvironment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

final class HardwareDrivers {
   static final int CALL_BUDGET = 24;
   static final long DRIVE_SIZE = 16777216L;
   static final String DRIVE_LABEL = "oc:fs.label";

   static final class BusDriver extends HardwareDrivers.PartDriver implements li.cil.oc.api.driver.item.Processor {
      BusDriver(Item item) {
         super(item, "component_bus");
      }

      public int supportedComponents(ItemStack stack) {
         return 128;
      }

      public Class<? extends Architecture> architecture(ItemStack stack) {
         return null;
      }
   }

   static final class DriveDriver extends HardwareDrivers.PartDriver {
      DriveDriver(Item item) {
         super(item, "hdd");
      }

      @Override
      public ManagedEnvironment createEnvironment(ItemStack stack, EnvironmentHost host) {
         NBTTagCompound data = this.dataTag(stack);
         if (!data.func_186855_b("IndustrialDrive")) {
            data.func_186854_a("IndustrialDrive", UUID.randomUUID());
         }

         return FileSystem.asManagedEnvironment(
            FileSystem.fromSaveDirectory(data.func_186857_a("IndustrialDrive").toString(), BootDrive.capacity(stack), true),
            new HardwareDrivers.DriveLabel(),
            host,
            null,
            3
         );
      }
   }

   private static final class DriveLabel implements Label {
      private String name;

      public String getLabel() {
         return this.name;
      }

      public void setLabel(String value) {
         this.name = value != null && !value.isEmpty() ? value.substring(0, Math.min(16, value.length())) : null;
      }

      public void load(NBTTagCompound tag) {
         this.setLabel(tag.func_74779_i("oc:fs.label"));
      }

      public void save(NBTTagCompound tag) {
         if (this.name == null) {
            tag.func_82580_o("oc:fs.label");
         } else {
            tag.func_74778_a("oc:fs.label", this.name);
         }
      }
   }

   static class PartDriver implements DriverItem {
      private final Item item;
      private final String slot;

      PartDriver(Item item, String slot) {
         this.item = item;
         this.slot = slot;
      }

      public boolean worksWith(ItemStack stack) {
         return stack.func_77973_b() == this.item;
      }

      public String slot(ItemStack stack) {
         return this.slot;
      }

      public int tier(ItemStack stack) {
         return 3;
      }

      public ManagedEnvironment createEnvironment(ItemStack stack, EnvironmentHost host) {
         return null;
      }

      public NBTTagCompound dataTag(ItemStack stack) {
         NBTTagCompound root = stack.func_77978_p();
         if (root == null) {
            root = new NBTTagCompound();
            stack.func_77982_d(root);
         }

         if (!root.func_150297_b("oc:data", 10)) {
            root.func_74782_a("oc:data", new NBTTagCompound());
         }

         return root.func_74775_l("oc:data");
      }
   }

   static final class ProcessorDriver extends HardwareDrivers.PartDriver implements MutableProcessor, CallBudget {
      ProcessorDriver(Item item) {
         super(item, "cpu");
      }

      public int supportedComponents(ItemStack stack) {
         return 256;
      }

      public Collection<Class<? extends Architecture>> allArchitectures() {
         return Machine.architectures();
      }

      public Class<? extends Architecture> architecture(ItemStack stack) {
         if (stack.func_77942_o()) {
            String selected = stack.func_77978_p().func_74779_i("oc:archClass");

            for (Class<? extends Architecture> candidate : this.allArchitectures()) {
               if (candidate.getName().equals(selected)) {
                  return candidate;
               }
            }
         }

         return Machine.LuaArchitecture;
      }

      public void setArchitecture(ItemStack stack, Class<? extends Architecture> selected) {
         if (this.worksWith(stack) && this.allArchitectures().contains(selected)) {
            if (!stack.func_77942_o()) {
               stack.func_77982_d(new NBTTagCompound());
            }

            stack.func_77978_p().func_74778_a("oc:archClass", selected.getName());
            stack.func_77978_p().func_74778_a("oc:archName", Machine.getArchitectureName(selected));
         } else {
            throw new IllegalArgumentException("Unsupported CPU architecture");
         }
      }

      public double getCallBudget(ItemStack stack) {
         return 24.0;
      }
   }

   static final class RamDriver extends HardwareDrivers.PartDriver implements Memory {
      private final int kib;

      RamDriver(Item item, int kib) {
         super(item, "memory");
         this.kib = kib;
      }

      public double amount(ItemStack stack) {
         return this.kib >= 0 ? this.kib : (stack.func_77942_o() ? stack.func_77978_p().func_74762_e("Kib") : 0.0);
      }
   }
}
