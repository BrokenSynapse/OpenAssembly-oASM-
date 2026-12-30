package dev.industrialoc;

import java.util.List;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

final class FloppyMedia extends Item {
   static final String[] SIZE = new String[]{"3.5", "5.25", "8"};
   static final int[] KIB = new int[]{1440, 1200, 250};
   static final FloppyMedia[] DISKS = new FloppyMedia[]{new FloppyMedia(0, "35"), new FloppyMedia(1, "525"), new FloppyMedia(2, "8")};
   static final WideDrive[] LAYOUTS = new WideDrive[16];
   static final WideDrive[] DRIVES;
   final int format;

   private FloppyMedia(int var1, String var2) {
      this.format = var1;
      this.setRegistryName("industrialoc", "floppy_" + var2);
      this.func_77655_b("industrialoc.floppy_" + var2);
      this.func_77637_a(CreativeTabs.field_78028_d);
      this.func_77625_d(1);
   }

   static boolean locked(ItemStack var0) {
      return var0.func_77942_o() && var0.func_77978_p().func_74767_n("OasmWriteProtect");
   }

   static UUID identity(ItemStack var0) {
      NBTTagCompound var1 = var0.func_190925_c("OasmFloppy");
      if (!var1.func_186855_b("Id")) {
         var1.func_186854_a("Id", UUID.randomUUID());
      }

      return var1.func_186857_a("Id");
   }

   public ActionResult<ItemStack> func_77659_a(World var1, EntityPlayer var2, EnumHand var3) {
      ItemStack var4 = var2.func_184586_b(var3);
      if (!var2.func_70093_af()) {
         return new ActionResult(EnumActionResult.PASS, var4);
      } else {
         if (!var1.field_72995_K) {
            identity(var4);
            boolean var5 = !locked(var4);
            var4.func_77978_p().func_74757_a("OasmWriteProtect", var5);
            var2.func_146105_b(new TextComponentString(SIZE[this.format] + " in floppy  /  " + (var5 ? "Read-only" : "Read/write")), true);
         }

         return new ActionResult(EnumActionResult.SUCCESS, var4);
      }
   }

   public void func_77624_a(ItemStack var1, World var2, List<String> var3, ITooltipFlag var4) {
      var3.add(KIB[this.format] + " KiB   /   " + (locked(var1) ? "Read-only" : "Read/write"));
      var3.add("Sneak + right-click in air to toggle write protection");
      var3.add("Fits a " + SIZE[this.format] + " in FireWire floppy drive");
   }

   static boolean fits(TileEntity var0, ItemStack var1) {
      World var2 = var0.func_145831_w();
      if (var2 != null && !var1.func_190926_b()) {
         Block var3 = var2.func_180495_p(var0.func_174877_v()).func_177230_c();
         return matches(var3, var1);
      } else {
         return true;
      }
   }

   static boolean matches(Block var0, ItemStack var1) {
      int var2 = WideDrive.diskBit(format(var1));
      return var0 instanceof WideDrive var3 ? (var3.mask & var2) != 0 : var2 == 1;
   }

   static int format(ItemStack var0) {
      return var0.func_77973_b() instanceof FloppyMedia var1 ? var1.format : 0;
   }

   static {
      for (int var0 = 4; var0 < 16; var0++) {
         LAYOUTS[var0] = new WideDrive(var0);
      }

      DRIVES = new WideDrive[]{LAYOUTS[4], LAYOUTS[8]};
   }
}
