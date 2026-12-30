package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import dev.industrialoc.api.NativePeripheral;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;

final class RedstoneIO extends MachineBlock {
   RedstoneIO() {
      super();
      ForgeContent.name(this, "redstone_io");



   }


   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public boolean isSignalSource(BlockState state) {
      return true;
   }

   public boolean shouldCheckWeakPower(BlockState state, BlockGetter world, BlockPos pos, Direction side) {
      return false;
   }

   public int getSignal(BlockState state, BlockGetter world, BlockPos pos, Direction side) {
      BlockEntity tile = world.getBlockEntity(pos);
      return tile instanceof RedstoneIO.Port && side != null ? ((RedstoneIO.Port)tile).outputs[side.getOpposite().get3DDataValue()] : 0;
   }

   public int getDirectSignal(BlockState state, BlockGetter world, BlockPos pos, Direction side) {
      return this.getSignal(state, world, pos, side);
   }

   public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos changed,boolean moving) {
      if (!world.isClientSide) {
         BlockEntity tile = world.getBlockEntity(pos);
         if (tile instanceof RedstoneIO.Port) {
            ((RedstoneIO.Port)tile).sample();
         }
      }
   }

   public void breakBlock(Level world, BlockPos pos, BlockState state) {
      FireWire.broken(world, pos);
      BlockEntity tile = world.getBlockEntity(pos);
      super.breakBlock(world, pos, state);
      if (!world.isClientSide && tile instanceof RedstoneIO.Port) {
         for (Direction face : Direction.values()) {
            if (((RedstoneIO.Port)tile).outputs[face.get3DDataValue()] != 0) {
               world.updateNeighborsAtExceptFromFacing(pos.relative(face), this, face.getOpposite());
            }
         }
      }
   }

   public static final class Port extends BlockEntity implements NativePeripheral {
   public Port(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(Port.class),bp,state);}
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
         if (!this.level.isClientSide) {
            this.sample();
         }
      }

      private void sample() {
         boolean dirty = !this.initialized;

         for (Direction face : Direction.values()) {
            int index = face.get3DDataValue();
            BlockPos neighbor = this.worldPosition.relative(face);
            if (this.level.hasChunkAt(neighbor)) {
               int next = this.level.getSignal(neighbor, face);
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
            this.setChanged();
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
               Direction input = face(args);
               this.sample();
               return new Object[]{this.inputs[input.get3DDataValue()]};
            case "getOutput":
               return new Object[]{this.outputs[face(args).get3DDataValue()]};
            case "setOutput":
               Direction output = face(args);
               int strength = (int)integer(args, 1, 15L, "strength (0–15)");
               int index = output.get3DDataValue();
               if (this.outputs[index] != strength) {
                  this.outputs[index] = (byte)strength;
                  this.setChanged();
                  this.level.updateNeighborsAt(this.worldPosition, this.getBlockState().getBlock());
                  this.level.updateNeighborsAtExceptFromFacing(this.worldPosition.relative(output), this.getBlockState().getBlock(), output.getOpposite());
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
                     Direction.values()[this.history[slot]].getSerializedName(),
                     this.history[slot + 1],
                     this.history[slot + 2],
                     next - cursor - 1L
                  };
               }
            default:
               throw new IllegalArgumentException("Unknown redstone I/O method: " + method);
         }
      }

      private static Direction face(Object[] args) {
         Object value = args.length == 0 ? null : args[0];
         if (value instanceof byte[]) {
            value = new String((byte[])value, StandardCharsets.UTF_8);
         }

         if (value instanceof String) {
            for (Direction face : Direction.values()) {
               if (face.getSerializedName().equals(value)) {
                  return face;
               }
            }
         } else if (value instanceof Number) {
            return Direction.values()[(int)integer(args, 0, 5L, "side (0–5)")];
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

      public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
         super.saveAdditional(tag);
         tag.putByteArray("Inputs", (byte[])this.inputs.clone());
         tag.putByteArray("Outputs", (byte[])this.outputs.clone());
         tag.putByteArray("InputEvents", (byte[])this.history.clone());
         tag.putLong("InputSequence", this.sequence);
         tag.putBoolean("InputInitialized", this.initialized);
         return tag;
      }

      public void load(CompoundTag tag) {
         super.load(tag);
         restore(tag, "Inputs", this.inputs);
         restore(tag, "Outputs", this.outputs);
         restore(tag, "InputEvents", this.history);
         this.sequence = Math.max(0L, tag.getLong("InputSequence"));
         this.initialized = tag.getBoolean("InputInitialized");
      }

      private static void restore(CompoundTag tag, String key, byte[] target) {
         byte[] saved = tag.getByteArray(key);
         if (saved.length == target.length) {
            System.arraycopy(saved, 0, target, 0, target.length);
         }
      }
   }
}
