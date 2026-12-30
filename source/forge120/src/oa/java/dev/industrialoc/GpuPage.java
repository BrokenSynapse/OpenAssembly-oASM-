package dev.industrialoc;

import net.minecraft.world.item.ItemStack;

final class GpuPage {
   private static final String[] labels = new String[]{"Card slot", "Core clock", "Core voltage", "VRAM clock", "VRAM voltage"};
   int row;
   int slot;
   boolean locked;

   boolean find(RackBios var1, int var2) {
      for (int var3 = 0; var3 < 8; var3++) {
         if (ComponentTuning.card(var1.blade, this.slot)) {
            return true;
         }

         this.slot = Math.floorMod(this.slot + var2, 8);
      }

      return false;
   }

   void change(RackBios var1, int var2) {
      if (this.find(var1, 1)) {
         if (this.row == 0) {
            int var8 = Integer.signum(var2);
            this.slot = Math.floorMod(this.slot + var8, 8);
            this.find(var1, var8);
         } else {
            ComponentTuning var3 = var1.menu.cpu.components;
            int var4 = this.slot * 2 + (this.row - 1) / 2;
            ComponentTuning.Rail var5 = var3.rail(var1, var4);
            if (this.row % 2 == 0) {
               var3.rails[var4] = Bounds.clamp((long)(var5.mv() + var2 * 5), var5.minMV(), var5.maxMV());
            } else {
               int var6 = this.row == 1 ? 25 : 100;
               int var7 = Bounds.clamp((long)var5.mhz() + var2, var6, var5.stock() * 3 / 2);
               var1.apply(BiosSetup.Field.values()[BiosSetup.Field.GPU1_CORE.ordinal() + var4], var7 - var6);
            }

            BoardSettings.save(var1.blade);
            var1.blade.markChanged();
            String var9 = var1.menu.cpu.failure(var1);
            var1.status = var9 == null ? "Saved. Clock and power checks passed." : var9;
         }
      }
   }

   boolean key(RackBios var1, int var2) {
      switch (var2) {
         case 15:
         case 199:
            return false;
         case 28:
         case 156:
            if (this.find(var1, 1)) {
               this.locked = !this.locked;
            }
            break;
         case 200:
         case 208:
            if (this.locked) {
               this.change(var1, var2 == 200 ? 10 : -10);
            } else {
               this.row = Math.floorMod(this.row + (var2 == 200 ? -1 : 1), 5);
            }
            break;
         case 201:
         case 203:
         case 205:
         case 209:
            this.change(var1, var2 == 203 ? -1 : (var2 == 205 ? 1 : (var2 == 201 ? 10 : -10)));
      }

      return true;
   }

   void click(RackBios var1, int var2, int var3) {
      if (var3 >= 5 && var3 <= 19 && var2 < 40) {
         int var4 = (var3 - 5) / 3;
         this.locked = var2 < 16 || var2 >= 20 && var2 < 33 ? var4 != this.row || !this.locked : this.locked && this.row == var4;
         this.row = var4;
         if (var2 >= 16 && var2 < 20) {
            this.change(var1, -1);
         }

         if (var2 >= 33) {
            this.change(var1, 1);
         }
      }
   }

   void draw(RackBios var1, char[][] var2, String var3) {
      BiosSetup.put(var2, 3, 1, 38, "Graphics clocks and voltages");
      BiosSetup.put(var2, 21, 1, 38, this.locked ? "[ Enter / Finish editing ]" : "[ Backspace / Display settings ]");
      if (!this.find(var1, 1)) {
         BiosSetup.put(var2, 6, 1, 38, "No graphics card installed");
      } else {
         ComponentTuning var4 = var1.menu.cpu.components;
         ComponentTuning.Rail var5 = var4.rail(var1, this.slot * 2);
         ComponentTuning.Rail var6 = var4.rail(var1, this.slot * 2 + 1);
         ItemStack var7 = var1.blade.parts.getStackInSlot(11 + this.slot);
         String[] var8 = new String[]{
            "Slot " + (this.slot + 1), var5.mhz() + " MHz", Processor.volts(var5.mv()), var6.mhz() + " MHz", Processor.volts(var6.mv())
         };

         for (int var9 = 0; var9 < 5; var9++) {
            int var10 = 6 + var9 * 3;
            BiosSetup.put(var2, var10, 0, 16, (var9 == this.row ? (this.locked ? "* " : "> ") : "  ") + labels[var9]);
            BiosSetup.put(var2, var10, 16, 20, "[<]");
            BiosSetup.put(var2, var10, 21, 33, var8[var9]);
            BiosSetup.put(var2, var10, 33, 38, "[>]");
         }

         BiosSetup.put(var2, 3, 40, 80, HardwareItems.displayName(var7));
         BiosSetup.put(var2, 6, 40, 80, "Silicon " + SiliconPart.bin(var7) + "   " + HardwareItems.spec(var7.getItem(), "Memory Type"));
         BiosSetup.put(var2, 9, 40, 80, "Core stock  " + var5.stock() + " MHz   " + Processor.volts(var5.nominal()));
         BiosSetup.put(var2, 10, 40, 80, "Core limit  " + var5.limit() + " MHz");
         BiosSetup.put(var2, 15, 40, 80, "VRAM stock  " + var6.stock() + " MHz   " + Processor.volts(var6.nominal()));
         BiosSetup.put(var2, 16, 40, 80, "VRAM limit  " + var6.limit() + " MHz");
         BiosSetup.put(var2, 17, 40, 80, "Effective   " + 2L * var6.mhz() + " MT/s");
         BiosSetup.put(var2, 19, 40, 80, "System  " + var1.blade.runningRF() + " / " + var1.blade.powerCapacity() + " RF/t");
         BiosSetup.put(var2, 22, 1, 80, var3);
         BiosSetup.put(
            var2,
            24,
            0,
            80,
            this.locked
               ? " Enter finish   Up/Down +/-10   Left/Right +/-1   Changes auto-save"
               : " Up/Down select   Enter edit   Left/Right adjust   Changes auto-save"
         );
      }
   }
}
