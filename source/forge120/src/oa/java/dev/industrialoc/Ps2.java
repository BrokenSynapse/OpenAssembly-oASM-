package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

final class Ps2 {
   static int devices(RackBlade var0) {
      return var0 != null && var0.rack != null && !var0.isSwitch() ? devices(var0.rack, var0) : 0;
   }

   static int devices(BlockEntity var0, RackBlade var1) {
      Level var2 = var0.getLevel();
      if (var2 != null && !var2.isClientSide) {
         BlockPos var3 = var0.getBlockPos();
         int var4 = 0;

         for (PatchLinks.Link var6 : PatchLinks.get(var2).wires) {
            if ("PS2".equals(var6.lead)) {
               PatchLinks.End var7 = var6.a.bay == -11 ? var6.b : var6.a;
               PatchLinks.End var8 = var7 == var6.a ? var6.b : var6.a;
               if (var8.bay == -11
                  && var3.equals(var7.pos)
                  && (var1 == null ? var7.bay == -12 && var7.port == var8.port : var7.bay == var1.bay && var1.id.equals(var7.id) && var7.port == 60 + var8.port)
                  && DeskInput.present(var2, var8)) {
                  var4 |= 1 << var8.port;
               }
            }
         }

         return var4;
      } else {
         return 0;
      }
   }

   static boolean keyboard(BlockEntity var0) {
      return var0 != null && (devices(var0, null) & 1) != 0;
   }

   static RackBlade key(RackBlade var0, RackDisplayKey var1) {
      int var2 = devices(var0);
      if (var1.key < 253 || var1.key > 255) {
         return (var2 & 1) != 0 ? var0 : null;
      } else if (var0 == null || var0.bios.open || var1.setup) {
         return null;
      } else if (var1.key != 255) {
         return (var2 & 2) != 0 ? var0 : null;
      } else if (var2 == 0 && var1.c != 0) {
         return null;
      } else {
         var1.c = (char)Desk.buttons(var1.c, var2);
         return var0;
      }
   }

   static RackBlade pointer(RackBlade var0) {
      return (devices(var0) & 2) != 0 ? var0 : null;
   }

   static boolean menu(RackMenu var0, int var1) {
      return var0.panel != null || var1 != 0 && var1 != 1 && var1 != 9 ? (devices(var0.blade) & 1) != 0 : true;
   }
}
