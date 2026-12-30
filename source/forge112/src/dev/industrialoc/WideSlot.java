package dev.industrialoc;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class WideSlot implements DiscMenu.Tray {
   private static final String KEY = "OasmParkedFloppy";
   final int format;
   private final DiscMenu.Tray mounted;
   private final TileEntity tile;

   WideSlot(TileEntity var1, int var2, DiscMenu.Tray var3) {
      this.tile = var1;
      this.format = var2;
      this.mounted = var3;
   }

   static Object menu(int var0, EntityPlayer var1, World var2, int var3, int var4, int var5) {
      BlockPos var6 = new BlockPos(var3, var4, var5);
      TileEntity var7 = var2.func_175625_s(var6);
      int var8 = var0 - 70;
      return var7 instanceof DiscMenu.Tray var9
            && var2.func_180495_p(var6).func_177230_c() instanceof WideDrive var10
            && (var10.mask & WideDrive.diskBit(var8)) != 0
         ? new DiscMenu(var1, var7, new WideSlot(var7, var8, var7 instanceof PairedDrive var12 ? var12.floppy : var9))
         : null;
   }

   static int active(TileEntity var0) {
      DiscMenu.Tray var1 = var0 instanceof PairedDrive var2 ? var2.floppy : (DiscMenu.Tray)var0;
      ItemStack var3 = var1.medium();
      return var3.func_190926_b() ? ((WideDrive)var0.func_145838_q()).format : FloppyMedia.format(var3);
   }

   static int format(Object var0) {
      return var0 instanceof WideSlot var1 ? var1.format : 0;
   }

   static Block label(Block var0, int var1) {
      return (Block)(var1 == 0 ? var0 : FloppyMedia.DRIVES[var1 - 1]);
   }

   @Override
   public boolean acceptsMedium(ItemStack var1) {
      return this.format == FloppyMedia.format(var1) && this.mounted.acceptsMedium(var1);
   }

   @Override
   public ItemStack medium() {
      ItemStack var1 = this.mounted.medium();
      return !var1.func_190926_b() && FloppyMedia.format(var1) == this.format ? var1 : parked(this.tile, this.format);
   }

   static ItemStack parked(TileEntity var0, int var1) {
      NBTTagCompound var2 = var0.getTileData();
      return var2.func_74764_b("OasmParkedFloppy" + var1) ? new ItemStack(var2.func_74775_l("OasmParkedFloppy" + var1)) : ItemStack.field_190927_a;
   }

   @Override
   public void medium(ItemStack var1) {
      ItemStack var2 = this.mounted.medium();
      NBTTagCompound var3 = this.tile.getTileData();
      var3.func_82580_o("OasmParkedFloppy" + this.format);
      boolean var4 = !var2.func_190926_b() && FloppyMedia.format(var2) != this.format;
      if (!var1.func_190926_b()) {
         if (var4) {
            this.mounted.medium(ItemStack.field_190927_a);
            var3.func_74782_a("OasmParkedFloppy" + FloppyMedia.format(var2), var2.serializeNBT());
         }

         this.mounted.medium(var1);
      } else if (!var4) {
         ItemStack var5 = ItemStack.field_190927_a;

         for (int var6 = 0; var6 < 3; var6++) {
            var5 = parked(this.tile, var6);
            if (!var5.func_190926_b()) {
               var3.func_82580_o("OasmParkedFloppy" + var6);
               break;
            }
         }

         this.mounted.medium(var5);
      }

      this.tile.func_70296_d();
   }

   static void dropExtras(World var0, BlockPos var1, TileEntity var2) {
      if (var2 != null) {
         for (int var3 = 0; var3 < 3; var3++) {
            ItemStack var4 = parked(var2, var3);
            if (!var4.func_190926_b()) {
               var2.getTileData().func_82580_o("OasmParkedFloppy" + var3);
               Block.func_180635_a(var0, var1, var4);
            }
         }

         if (var2 instanceof PairedDrive var5) {
            ItemStack var6 = var5.floppy.medium();
            if (!var6.func_190926_b()) {
               var5.floppy.medium(ItemStack.field_190927_a);
               Block.func_180635_a(var0, var1, var6);
            }
         }
      }
   }
   static void park(TileEntity tile, int format, ItemStack disk) {
      tile.getTileData().func_74782_a(KEY + format, disk.serializeNBT());
   }
}
