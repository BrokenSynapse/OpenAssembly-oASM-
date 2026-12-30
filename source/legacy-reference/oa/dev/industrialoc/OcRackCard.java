package dev.industrialoc;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import li.cil.oc.api.Driver;
import li.cil.oc.api.Items;
import li.cil.oc.api.Network;
import li.cil.oc.api.detail.ItemInfo;
import li.cil.oc.api.driver.DriverItem;
import li.cil.oc.api.network.ManagedEnvironment;
import net.minecraft.item.ItemStack;

final class OcRackCard {
   private final IndustrialCase host = new IndustrialCase();
   private final Map<Integer, ManagedEnvironment> mounted = new HashMap<>();
   private final RackBlade blade;

   OcRackCard(RackBlade blade) {
      this.blade = blade;
      this.host.func_145834_a(blade.rack.func_145831_w());
      this.host.func_174878_a(blade.rack.func_174877_v());
      Network.joinNewNetwork(this.host.node());

      for (int i = 11; i < 47; i++) {
         int group = blade.group(i);
         if (group == 11 || group == 43) {
            ItemStack stack = blade.parts.getStackInSlot(i);
            if (!stack.func_190926_b() && !(stack.func_77973_b() instanceof GraphicsCard) && !isInternetCard(stack)) {
               DriverItem driver = Driver.driverFor(stack);
               if (driver != null) {
                  ManagedEnvironment env = driver.createEnvironment(stack, this.host);
                  if (env != null && env.node() != null) {
                     env.load(driver.dataTag(stack));
                     this.host.node().connect(env.node());
                     this.mounted.put(i, env);
                  }
               }
            }
         }
      }
   }

   void tick() {
      for (ManagedEnvironment env : this.mounted.values()) {
         if (env.canUpdate()) {
            env.update();
         }
      }
   }

   void discover(Map<String, PeripheralCalls.Endpoint> devices) {
      CasePeripherals.addNetwork(devices, this.host.node(), this.host.machine());
   }

   void save() {
      this.mounted.forEach((slot, env) -> {
         ItemStack stack = this.blade.parts.getStackInSlot(slot);
         env.save(Driver.driverFor(stack).dataTag(stack));
      });
   }

   void close() {
      this.save();

      for (ManagedEnvironment env : this.mounted.values()) {
         env.node().remove();
      }

      this.host.node().remove();
   }

   static boolean isInternetCard(ItemStack stack) {
      ItemInfo info = Items.get(stack);
      return info != null && "internetcard".equalsIgnoreCase(info.name());
   }

   static boolean accepts(ItemStack stack, boolean graphicsSlot) {
      if (isInternetCard(stack)) {
         return false;
      } else {
         DriverItem driver = Driver.driverFor(stack);
         if (driver != null && "card".equals(driver.slot(stack))) {
            ItemInfo info = Items.get(stack);
            return graphicsSlot || info == null || !info.name().toLowerCase(Locale.ROOT).startsWith("graphicscard");
         } else {
            return false;
         }
      }
   }
}
