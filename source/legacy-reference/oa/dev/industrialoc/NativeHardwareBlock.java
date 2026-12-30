package dev.industrialoc;

import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.registry.GameRegistry;

class NativeHardwareBlock extends FacingHardwareBlock {
   final int kind;

   NativeHardwareBlock(int kind) {
      this.kind = kind;
      this.func_149711_c(2.0F);
   }

   static void init(IndustrialOC mod) {
      GameRegistry.registerTileEntity(NativePanel.class, new ResourceLocation("industrialoc", "native_panel"));
      GameRegistry.registerTileEntity(NativeCase.class, new ResourceLocation("industrialoc", "case"));
      GameRegistry.registerTileEntity(NativeTray.class, new ResourceLocation("industrialoc", "cdrom"));
      NetworkRegistry.INSTANCE.registerGuiHandler(mod, new NativeMenu.Handler());
   }

   @Override
   protected BlockStateContainer func_180661_e() {
      return new BlockStateContainer(this, new IProperty[]{FACING});
   }

   public TileEntity func_149915_a(World world, int meta) {
      return (TileEntity)(this.kind == 0 ? new NativeCase() : (this.kind == 2 ? new NativeTray() : (this.kind == 3 ? new NativePanel() : null)));
   }

   public boolean hasTileEntity(IBlockState state) {
      return this.kind == 0 || this.kind == 2 || this.kind == 3;
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   static NativeCase computer(World world, BlockPos pos) {
      if (world.func_175625_s(pos) instanceof NativeCase) {
         return (NativeCase)world.func_175625_s(pos);
      } else {
         return IndustrialOC.panelBlock(world.func_180495_p(pos).func_177230_c()) != IndustrialOC.MONITOR
            ? null
            : BusCable.connected(world, pos, NativeCase.class);
      }
   }

   public boolean func_180639_a(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      if (this.kind == 0 && PatchLinks.clickExternal(world, pos, state, player, hand, side, x, y, z)) {
         return true;
      } else if (this.kind == 2) {
         if (!world.field_72995_K) {
            player.openGui(IndustrialOC.instance, 21, world, pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p());
         }

         return true;
      } else if (this.kind == 3 && hand == EnumHand.MAIN_HAND && VgaCable.click(world, pos, player, side, x, y, z)) {
         return true;
      } else if (this.kind == 3 && RackTile.openMonitor(world, pos, player)) {
         return true;
      } else if (computer(world, pos) == null) {
         return false;
      } else {
         if (!world.field_72995_K) {
            player.openGui(IndustrialOC.instance, this.kind, world, pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p());
         }

         return true;
      }
   }

   public void func_180663_b(World world, BlockPos pos, IBlockState state) {
      if (this.kind == 0) {
         PatchLinks.breakExternal(world, pos);
      }

      if (this.kind == 3) {
         VgaCable.broken(world, pos);
      }

      TileEntity tile = world.func_175625_s(pos);
      if (!world.field_72995_K && tile instanceof NativeCase) {
         ((NativeCase)tile).drop();
      }

      if (!world.field_72995_K && tile instanceof NativeTray) {
         InventoryHelper.func_180173_a(world, pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p(), ((NativeTray)tile).disc);
      }

      super.func_180663_b(world, pos, state);
   }
}
