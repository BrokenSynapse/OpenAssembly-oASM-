package dev.industrialoc;

import dev.industrialoc.api.NativePeripheral;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

final class RedstoneIO extends BlockContainer {
   RedstoneIO() {
      super(Material.field_151573_f);
      this.setRegistryName("industrialoc", "redstone_io");
      this.func_149663_c("industrialoc.redstone_io");
      this.func_149711_c(2.0F);
      this.func_149647_a(CreativeTabs.field_78028_d);
   }

   public TileEntity func_149915_a(World world, int meta) {
      return new RedstoneIO.Port();
   }

   public EnumBlockRenderType func_149645_b(IBlockState state) {
      return EnumBlockRenderType.MODEL;
   }

   public boolean func_149744_f(IBlockState state) {
      return true;
   }

   public boolean shouldCheckWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
      return false;
   }

   public int func_180656_a(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
      TileEntity tile = world.func_175625_s(pos);
      return tile instanceof RedstoneIO.Port && side != null ? ((RedstoneIO.Port)tile).outputs[side.func_176734_d().func_176745_a()] : 0;
   }

   public int func_176211_b(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
      return this.func_180656_a(state, world, pos, side);
   }

   public void func_189540_a(IBlockState state, World world, BlockPos pos, Block block, BlockPos changed) {
      if (!world.field_72995_K) {
         TileEntity tile = world.func_175625_s(pos);
         if (tile instanceof RedstoneIO.Port) {
            ((RedstoneIO.Port)tile).sample();
         }
      }
   }

   public void func_180663_b(World world, BlockPos pos, IBlockState state) {
      FireWire.broken(world, pos);
      TileEntity tile = world.func_175625_s(pos);
      super.func_180663_b(world, pos, state);
      if (!world.field_72995_K && tile instanceof RedstoneIO.Port) {
         for (EnumFacing face : EnumFacing.field_82609_l) {
            if (((RedstoneIO.Port)tile).outputs[face.func_176745_a()] != 0) {
               world.func_175695_a(pos.func_177972_a(face), this, face.func_176734_d());
            }
         }
      }
   }

   public static final class Port extends TileEntity implements NativePeripheral {
      private static final int HISTORY = 64;
      private static final Collection<String> METHODS = Collections.unmodifiableList(
         Arrays.asList("getInput", "getOutput", "setOutput", "getInputEventCursor", "pollInputEvent")
      );
      private final byte[] inputs = new byte[6];
      private final byte[] outputs = new byte[6];
      private final byte[] history = new byte[192];
      private boolean initialized;
      private long sequence;

      public void onLoad() {
         if (!this.field_145850_b.field_72995_K) {
            this.sample();
         }
      }

      private void sample() {
         boolean dirty = !this.initialized;

         for (EnumFacing face : EnumFacing.field_82609_l) {
            int index = face.func_176745_a();
            BlockPos neighbor = this.field_174879_c.func_177972_a(face);
            if (this.field_145850_b.func_175667_e(neighbor)) {
               int next = this.field_145850_b.func_175651_c(neighbor, face);
               int previous = this.inputs[index];
               if (this.initialized && previous != next) {
                  int slot = (int)(this.sequence++ % 64L) * 3;
                  this.history[slot] = (byte)index;
                  this.history[slot + 1] = (byte)previous;
                  this.history[slot + 2] = (byte)next;
                  dirty = true;
               }

               this.inputs[index] = (byte)next;
            }
         }

         this.initialized = true;
         if (dirty) {
            this.func_70296_d();
         }
      }

      @Override
      public String type() {
         return "redstone_io";
      }

      @Override
      public Collection<String> methods() {
         return METHODS;
      }

      @Override
      public Object[] call(String method, Object[] args) {
         switch (method) {
            case "getInput":
               EnumFacing input = face(args);
               this.sample();
               return new Object[]{this.inputs[input.func_176745_a()]};
            case "getOutput":
               return new Object[]{this.outputs[face(args).func_176745_a()]};
            case "setOutput":
               EnumFacing output = face(args);
               int strength = (int)integer(args, 1, 15L, "strength (0–15)");
               int index = output.func_176745_a();
               if (this.outputs[index] != strength) {
                  this.outputs[index] = (byte)strength;
                  this.func_70296_d();
                  this.field_145850_b.func_175685_c(this.field_174879_c, this.func_145838_q(), false);
                  this.field_145850_b.func_175695_a(this.field_174879_c.func_177972_a(output), this.func_145838_q(), output.func_176734_d());
               }

               return new Object[]{strength};
            case "getInputEventCursor":
               this.sample();
               return new Object[]{this.sequence};
            case "pollInputEvent":
               long cursor = integer(args, 0, Long.MAX_VALUE, "event cursor");
               this.sample();
               if (cursor > this.sequence) {
                  throw new IllegalArgumentException("Event cursor is ahead of this block");
               } else {
                  if (cursor == this.sequence) {
                     return new Object[]{cursor};
                  }

                  long next = Math.max(cursor, this.sequence - 64L) + 1L;
                  int slot = (int)((next - 1L) % 64L) * 3;
                  return new Object[]{
                     next,
                     "redstone_changed",
                     EnumFacing.field_82609_l[this.history[slot]].func_176610_l(),
                     this.history[slot + 1],
                     this.history[slot + 2],
                     next - cursor - 1L
                  };
               }
            default:
               throw new IllegalArgumentException("Unknown redstone I/O method: " + method);
         }
      }

      private static EnumFacing face(Object[] args) {
         Object value = args.length == 0 ? null : args[0];
         if (value instanceof byte[]) {
            value = new String((byte[])value, StandardCharsets.UTF_8);
         }

         if (value instanceof String) {
            for (EnumFacing face : EnumFacing.field_82609_l) {
               if (face.func_176610_l().equals(value)) {
                  return face;
               }
            }
         } else if (value instanceof Number) {
            return EnumFacing.field_82609_l[(int)integer(args, 0, 5L, "side (0–5)")];
         }

         throw new IllegalArgumentException("Expected down, up, north, south, west, east, or side index 0–5");
      }

      private static long integer(Object[] args, int index, long max, String name) {
         if (index < args.length && args[index] instanceof Number value) {
            long whole = value.longValue();
            double fraction = value.doubleValue();
            if (whole >= 0L && whole <= max && Double.isFinite(fraction) && fraction == whole) {
               return whole;
            }
         }

         throw new IllegalArgumentException("Expected " + name);
      }

      public NBTTagCompound func_189515_b(NBTTagCompound tag) {
         super.func_189515_b(tag);
         tag.func_74773_a("Inputs", (byte[])this.inputs.clone());
         tag.func_74773_a("Outputs", (byte[])this.outputs.clone());
         tag.func_74773_a("InputEvents", (byte[])this.history.clone());
         tag.func_74772_a("InputSequence", this.sequence);
         tag.func_74757_a("InputInitialized", this.initialized);
         return tag;
      }

      public void func_145839_a(NBTTagCompound tag) {
         super.func_145839_a(tag);
         restore(tag, "Inputs", this.inputs);
         restore(tag, "Outputs", this.outputs);
         restore(tag, "InputEvents", this.history);
         this.sequence = Math.max(0L, tag.func_74763_f("InputSequence"));
         this.initialized = tag.func_74767_n("InputInitialized");
      }

      private static void restore(NBTTagCompound tag, String key, byte[] target) {
         byte[] saved = tag.func_74770_j(key);
         if (saved.length == target.length) {
            System.arraycopy(saved, 0, target, 0, target.length);
         }
      }
   }
}
