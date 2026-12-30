package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class FireWire {
   static final int FIRST = 16;
   static final int SECOND = 17;
   static final String KEY = "OpenAssemblyPeripheralPort";

   private static boolean controlDevice(Block b) {
      return b instanceof RedstoneIO || b instanceof PanelIO || b instanceof PanelIO.Wing || b instanceof GaugeDisplay;
   }

   static boolean device(Block b) {
      return b instanceof WideDrive
         ? true
         : controlDevice(b)
            || b == IndustrialOC.ADAPTER
            || b == IndustrialOC.CDROM
            || b == IndustrialOC.CASE
            || b == IndustrialOC.STACK
            || b == IndustrialOC.SPEAKER
            || b == IndustrialOC.FLOPPY;
   }

   static boolean valid(Level w, PatchLinks.End e) {
      if (!w.hasChunkAt(e.pos)) {
         return false;
      } else if (e.bay >= 0) {
         return e.blade(w) != null && !e.blade(w).isSwitch();
      } else {
         Block block = w.getBlockState(e.pos).getBlock();
         return controlDevice(block) ? e.port == 16 || e.port == 17 : device(block);
      }
   }

   static PatchLinks.End controlPort(BlockState state, BlockPos pos, Direction side, Vec3 hit) {
      Block block = state.getBlock();
      boolean flat = block instanceof PanelIO panel && !panel.console || block instanceof PanelIO.Wing wing && !wing.console;
      boolean console = block instanceof PanelIO panelx && panelx.console || block instanceof PanelIO.Wing wingx && wingx.console;
      Direction front = block instanceof PanelIO.Wing wingxx
         ? wingxx.front(state)
         : (block instanceof RedstoneIO ? Direction.NORTH : (Direction)state.getValue(FacingHardwareBlock.FACING));
      Direction face = flat ? front : front.getOpposite();
      if (side != face) {
         return null;
      } else {
         double dx = hit.x - pos.getX() - 0.5;
         double dz = hit.z - pos.getZ() - 0.5;
         double u = 0.5 + dx * face.getStepZ() - dz * face.getStepX();
         int port = u < 0.5 ? 16 : 17;
         double center = port == 16 ? 0.35 : 0.65;
         double height = flat ? 0.05 : (console ? 0.375 : 0.5);
         double tolerance = flat ? 0.047 : 0.078;
         if (block instanceof GaugeDisplay) {
            GaugeDisplay.Sockets sockets = GaugeDisplay.sockets(state);
            if (!sockets.first && !sockets.second) {
               return null;
            }

            if (!sockets.second) {
               port = 16;
            }

            if (!sockets.first) {
               port = 17;
            }

            center = sockets.offset(port == 16);
            height = sockets.height();
            if (sockets.high) {
               tolerance = 0.065;
            }
         }

         if (!(Math.abs(u - center) > 0.085) && !(Math.abs(hit.y - pos.getY() - height) > tolerance)) {
            double depth = flat ? -0.303 : 0.51;
            return new PatchLinks.End(
               pos,
               -3,
               port,
               new UUID(0L, 0L),
               Vec3.atLowerCornerOf(pos)
                  .add(
                     0.5 + face.getStepX() * depth + face.getStepZ() * (center - 0.5),
                     height,
                     0.5 + face.getStepZ() * depth - face.getStepX() * (center - 0.5)
                  )
            );
         } else {
            return null;
         }
      }
   }

   static boolean click(Level w, BlockPos pos, Direction side, Vec3 hit, Player player) {
      BlockState s = w.getBlockState(pos);
      boolean desktop = s.getBlock() instanceof DesktopCaseBlock;
      boolean rack = s.getBlock() == IndustrialOC.RACK || desktop;
      if (!rack && !device(s.getBlock())) {
         return false;
      } else {
         PatchLinks.End end;
         if (controlDevice(s.getBlock()) | s.getBlock() instanceof WideDrive) {
            end = WideDrive.controlPort(s, pos, side, hit);
            if (end == null) {
               return false;
            }
         } else {
            Direction rear = s.getProperties().contains(FacingHardwareBlock.FACING)
               ? ((Direction)s.getValue(FacingHardwareBlock.FACING)).getOpposite()
               : Direction.SOUTH;
            boolean adapter = s.getBlock() == IndustrialOC.ADAPTER;
            if (adapter) {
               rear = rear.getOpposite();
            }

            if (side != rear) {
               return false;
            }

            double dx = hit.x - pos.getX() - 0.5;
            double dz = hit.z - pos.getZ() - 0.5;
            double y = hit.y - pos.getY();
            double u = 0.5 + dx * rear.getStepZ() - dz * rear.getStepX();
            int port = u < 0.3 ? 16 : 17;
            double center = port == 16 ? 0.23 : 0.37;
            boolean drive = s.getBlock() instanceof DriveBlock;
            boolean upper = WideDrive.paired(s.getBlock()) == IndustrialOC.STACK && y >= 0.09375 + DriveStack.lift(s);
            double level = drive ? (upper ? 0.140625 + DriveStack.lift(s) : 0.046875 + DriveStack.lift(s)) : 0.5;
            boolean floppy = s.getBlock() == IndustrialOC.FLOPPY
               || WideDrive.paired(s.getBlock()) == IndustrialOC.STACK && upper != (Boolean)s.getValue(DriveBlock.HIGH);
            double width = floppy ? 0.28125 : 0.328125;
            if (adapter) {
               port = u < 0.5 ? 16 : 17;
               center = port == 16 ? 0.43 : 0.57;
            }

            if (drive) {
               port = (u < 0.5 + width * -0.2 ? 16 : 17) + (upper ? 2 : 0);
               center = 0.5 + width * ((port % 2 == 0 ? 0.23 : 0.37) - 0.5);
            }

            if (Math.abs(u - center) > Ports.tolerance(rack) || !rack && Math.abs(y - level) > 0.09) {
               return false;
            }

            if (!rack) {
               double depth = adapter ? 0.135 : (drive ? width / 2.0 + 0.001875 : 0.515);
               end = new PatchLinks.End(
                  pos,
                  -3,
                  port,
                  new UUID(0L, 0L),
                  Vec3.atLowerCornerOf(pos)
                     .add(
                        0.5 + rear.getStepX() * depth + rear.getStepZ() * (center - 0.5),
                        level,
                        0.5 + rear.getStepZ() * depth - rear.getStepX() * (center - 0.5)
                     )
               );
            } else {
               boolean top = !desktop && (Boolean)s.getValue(ServerRack.TOP);
               RackTile r = (RackTile)w.getBlockEntity(top ? pos.below() : pos);
               RackBlade b = r == null ? null : r.at(ServerRack.hitUnit(top, (float)y));
               if (b == null || Ports.missing(port = Ports.peripheral(b, u, y, top))) {
                  return false;
               }

               end = r.port(b, port);
            }
         }

         boolean cable = player.getMainHandItem().getItem() == ServerRack.PERIPHERAL;
         if (w.isClientSide) {
            return cable;
         } else if (!w.mayInteract(player, pos)) {
            return false;
         } else {
            PatchLinks data = PatchLinks.get(w);
            PatchLinks.Link old = data.occupied(end);
            if (old == null || !cable && !player.getMainHandItem().isEmpty()) {
               if (!cable) {
                  return false;
               } else {
                  CompoundTag state = player.getPersistentData();
                  if (state.contains("OpenAssemblyPeripheralPort") && state.getInt("OpenAssemblyPeripheralPortDim") == w.dimension().location().toString().hashCode()
                     )
                   {
                     PatchLinks.End first = new PatchLinks.End(state.getCompound("OpenAssemblyPeripheralPort"));
                     state.remove("OpenAssemblyPeripheralPort");
                     if (valid(w, first)
                        && w.mayInteract(player, first.pos)
                        && data.occupied(first) == null
                        && !sameDevice(first, end, WideDrive.paired(w.getBlockState(pos).getBlock()) == IndustrialOC.STACK)
                        && !sameGauge(w, first, end)
                        && !(first.point.distanceTo(end.point) > 16.0)) {
                        PatchLinks.Link wire = new PatchLinks.Link(first, end);
                        data.wires.add(wire);
                        data.setDirty();
                        wire.sync(w);
                        player.getMainHandItem().shrink(1);
                        return true;
                     } else {
                        ServerRack.say(player, "Peripheral connection cancelled");
                        return true;
                     }
                  } else {
                     state.put("OpenAssemblyPeripheralPort", end.save());
                     state.putInt("OpenAssemblyPeripheralPortDim", w.dimension().location().toString().hashCode());
                     ServerRack.say(player, "First peripheral port selected");
                     return true;
                  }
               }
            } else {
               if (w.mayInteract(player, old.a.pos) && w.mayInteract(player, old.b.pos)) {
                  data.remove(w, old);
                  ServerRack.give(player, new ItemStack(old.cable()));
                  player.getPersistentData().remove("OpenAssemblyPeripheralPort");
               }

               return true;
            }
         }
      }
   }

   static boolean sameDevice(PatchLinks.End a, PatchLinks.End b, boolean stack) {
      return a.pos.equals(b.pos) && a.bay == b.bay && (!stack || a.port / 2 == b.port / 2);
   }

   private static boolean sameGauge(Level world, PatchLinks.End a, PatchLinks.End b) {
      return world.getBlockEntity(a.pos) instanceof GaugeDisplay.Port first
         && world.getBlockEntity(b.pos) instanceof GaugeDisplay.Port second
         && first.group().anchor().equals(second.group().anchor());
   }

   static List<BlockPos> devices(RackBlade host) {
      return !Ports.fire(host) ? Collections.emptyList() : walk(host.rack.getLevel(), host.rack.port(host, 16), host.rack.port(host, 17));
   }

   static List<BlockPos> devices(Level w, BlockPos host) {
      return walk(w, new PatchLinks.End(host, -3, 16, new UUID(0L, 0L), Vec3.atLowerCornerOf(host)), new PatchLinks.End(host, -3, 17, new UUID(0L, 0L), Vec3.atLowerCornerOf(host)));
   }

   private static List<BlockPos> walk(Level w, PatchLinks.End a, PatchLinks.End b) {
      PatchLinks links = PatchLinks.get(w);
      Set<BlockPos> seen = new LinkedHashSet<>();
      ArrayDeque<PatchLinks.End> queue = new ArrayDeque<>();
      HashSet expandedGauges = new HashSet();
      Ports.peripherals(queue, a, w);
      queue.add(a);
      queue.add(b);

      while (!queue.isEmpty()) {
         PatchLinks.End e = queue.remove();
         PatchLinks.Link wire = links.occupied(e);
         if (wire != null) {
            PatchLinks.End next = wire.a.same(e) ? wire.b : wire.a;
            if (next.bay == -3
               && valid(w, next)
               && !next.pos.equals(a.pos)
               && w.getBlockState(next.pos).getBlock() != IndustrialOC.CASE
               && seen.add(next.pos)) {
               if (w.getBlockEntity(next.pos) instanceof GaugeDisplay.Port gauge) {
                  GaugeDisplay.Group group = gauge.group();
                  if (expandedGauges.add(group.anchor())) {
                     for (int x = 0; x < group.width(); x++) {
                        for (int y = 0; y < group.height(); y++) {
                           BlockPos member = group.anchor().relative(group.right(), x).above(y);
                           byte var10005 = 17;
                           enqueuePorts(queue, next, member, WideDrive.lastPort(17, member, w));
                        }
                     }
                  }
               } else {
                  BlockPos var10002 = next.pos;
                  enqueuePorts(
                     queue, next, next.pos, WideDrive.lastPort(w.getBlockState(next.pos).getBlock() == IndustrialOC.STACK ? 19 : 17, var10002, w)
                  );
               }
            }
         }
      }

      return new ArrayList<>(seen);
   }

   private static void enqueuePorts(ArrayDeque<PatchLinks.End> queue, PatchLinks.End incoming, BlockPos pos, int last) {
      for (int port = 16; port <= last; port++) {
         if (!pos.equals(incoming.pos) || port != incoming.port) {
            queue.add(new PatchLinks.End(pos, incoming.bay, port, incoming.id, incoming.point));
         }
      }
   }

   static void broken(Level w, BlockPos pos) {
      Wiring.cleanup(w, pos);
      if (!w.isClientSide) {
         PatchLinks data = PatchLinks.get(w);

         for (PatchLinks.Link wire : new ArrayList<>(data.wires)) {
            if (wire.a.port >= 16 && (wire.a.pos.equals(pos) || wire.b.pos.equals(pos))) {
               data.remove(w, wire);
               Containers.dropItemStack(w, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(wire.cable()));
            }
         }
      }
   }
}
