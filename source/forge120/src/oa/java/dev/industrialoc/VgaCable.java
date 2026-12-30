package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.UUID;

final class VgaCable {
   static final java.util.Map<RackTile,Boolean> racks=new java.util.WeakHashMap<>();
   private static final String KEY = "OpenAssemblyVgaPort";

   static BlockPos origin(Level w, BlockPos p) {
      BlockEntity t = w.getBlockEntity(p);
      return t instanceof VgaCable.Panel ? ((VgaCable.Panel)t).displayOrigin() : p;
   }

   static PatchLinks.Link link(Level w, BlockPos p) {
      BlockPos panel = origin(w, p);
      if (w.isClientSide) {
         for (BlockEntity t : racks.keySet()) {
            if (t instanceof RackTile && t.getLevel()==w && !t.isRemoved()) {
               for (PatchLinks.Link l : ((RackTile)t).visible) {
                  if (l.b.bay == -2 && origin(w, l.b.pos).equals(panel)) {
                     return l;
                  }
               }
            }
         }
      } else {
         for (PatchLinks.Link lx : PatchLinks.get(w).wires) {
            if (lx.b.bay == -2 && w.hasChunkAt(lx.b.pos) && origin(w, lx.b.pos).equals(panel) && w.hasChunkAt(lx.a.pos)) {
               BlockEntity tx = w.getBlockEntity(lx.a.pos);
               if (tx instanceof RackTile) {
                  return lx;
               }
            }
         }
      }

      return null;
   }

   static RackTile connected(Level w, BlockPos p) {
      PatchLinks.Link l = link(w, p);
      return l == null ? null : (RackTile)w.getBlockEntity(l.a.pos);
   }

   static RackBlade source(Level w, BlockPos p) {
      PatchLinks.Link l = link(w, p);
      if (l == null) {
         return null;
      } else if (l.a.bay >= 0) {
         return l.a.blade(w);
      } else {
         RackTile rack = (RackTile)w.getBlockEntity(l.a.pos);

         for (RackBlade b : rack.blades) {
            if (b != null && !Ports.noVideo(b)) {
               return b;
            }
         }

         return null;
      }
   }

   static boolean click(Level w, BlockPos p, Player player, Direction side, float x, float y, float z) {
      y = Wiring.screenY(y, w, p);
      BlockState s = w.getBlockState(p);
      if (player.isShiftKeyDown() && side == ((Direction)s.getValue(FacingHardwareBlock.FACING)).getOpposite()) {
         boolean desktop = s.getBlock() instanceof DesktopCaseBlock;
         boolean rack = s.getBlock() == IndustrialOC.RACK || desktop;
         if (!rack && !origin(w, p).equals(p)) {
            return false;
         } else {
            double u = side == Direction.NORTH ? 1.0F - x : (side == Direction.SOUTH ? x : (side == Direction.EAST ? 1.0F - z : z));
            double center = rack ? 0.6 : 0.5;
            if (Wiring.equivalent(player.getMainHandItem().getItem()) == ServerRack.PATCH) {
               return false;
            } else if ((rack || !(Math.abs(y - 0.5) > 0.09)) && !(Math.abs(u - center) > (rack ? 1.0 : 0.14))) {
               if (w.isClientSide) {
                  return true;
               } else if (!w.mayInteract(player, p)) {
                  return true;
               } else {
                  PatchLinks data = PatchLinks.get(w);
                  PatchLinks.End end = new PatchLinks.End(
                     p,
                     rack ? -1 : -2,
                     0,
                     new UUID(0L, 0L),
                     Vec3.atLowerCornerOf(p)
                        .add(
                           0.5 + side.getStepX() * 0.515 + side.getStepZ() * (center - 0.5),
                           0.5,
                           0.5 + side.getStepZ() * 0.515 - side.getStepX() * (center - 0.5)
                        )
                  );
                  if (rack) {
                     boolean top = !desktop && (Boolean)s.getValue(ServerRack.TOP);
                     RackTile base = (RackTile)w.getBlockEntity(top ? p.below() : p);
                     RackBlade blade = base == null ? null : base.at(ServerRack.hitUnit(top, y));
                     int port;
                     if (blade == null || Ports.missing(port = Ports.display(blade, u, y, top))) {
                        return false;
                     }

                     end = base.port(blade, port);
                  }

                  PatchLinks.Link used = data.occupied(end);
                  if (used != null) {
                     if (w.mayInteract(player, used.a.pos) && w.mayInteract(player, used.b.pos)) {
                        data.remove(w, used);
                        ServerRack.give(player, new ItemStack(used.cable()));
                        player.getPersistentData().remove("OpenAssemblyVgaPort");
                     }

                     return true;
                  } else if (Wiring.equivalent(player.getMainHandItem().getItem()) != ServerRack.VGA) {
                     return false;
                  } else {
                     CompoundTag state = player.getPersistentData();
                     if (state.contains("OpenAssemblyVgaPort") && state.getInt("OpenAssemblyVgaPortDim") == w.dimension().location().toString().hashCode()) {
                        PatchLinks.End first = new PatchLinks.End(state.getCompound("OpenAssemblyVgaPort"));
                        state.remove("OpenAssemblyVgaPort");
                        PatchLinks.End out = rack ? end : first;
                        PatchLinks.End in = rack ? first : end;
                        if (Ports.videoType(out.port) == -1
                           && out.blade(w) != null
                           && in.bay == -2
                           && w.hasChunkAt(first.pos)
                           && w.mayInteract(player, first.pos)
                           && w.getBlockEntity(out.pos) instanceof RackTile
                           && IndustrialOC.panelBlock(w.getBlockState(in.pos).getBlock()) == IndustrialOC.MONITOR
                           && data.occupied(first) == null
                           && connected(w, in.pos) == null
                           && !(Wiring.video(first.point.distanceTo(end.point), player, out) > 16.0)) {
                           PatchLinks.Link var10000 = new PatchLinks.Link(out, in);
                           Wiring.mark(var10000, player);
                           PatchLinks.Link link = var10000;
                           data.wires.add(link);
                           data.setDirty();
                           link.sync(w);
                           player.getMainHandItem().shrink(1);
                           ServerRack.say(player, "VGA connected");
                           return true;
                        } else {
                           ServerRack.say(player, "VGA link unavailable");
                           return true;
                        }
                     } else {
                        state.put("OpenAssemblyVgaPort", end.save());
                        state.putInt("OpenAssemblyVgaPortDim", w.dimension().location().toString().hashCode());
                        ServerRack.say(player, "VGA port selected");
                        return true;
                     }
                  }
               }
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   static void broken(Level w, BlockPos p) {
      if (!w.isClientSide) {
         PatchLinks data = PatchLinks.get(w);

         for (PatchLinks.Link l : new ArrayList<>(data.wires)) {
            if (l.b.bay == -2 && (l.a.pos.equals(p) || l.b.pos.equals(p))) {
               data.remove(w, l);
               Containers.dropItemStack(w, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, new ItemStack(l.cable()));
            }
         }
      }
   }

   interface Panel {
      BlockPos displayOrigin();
   }
}
