package dev.industrialoc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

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

   static boolean valid(World w, PatchLinks.End e) {
      if (!w.func_175667_e(e.pos)) {
         return false;
      } else if (e.bay >= 0) {
         return e.blade(w) != null && !e.blade(w).isSwitch();
      } else {
         Block block = w.func_180495_p(e.pos).func_177230_c();
         return controlDevice(block) ? e.port == 16 || e.port == 17 : device(block);
      }
   }

   static PatchLinks.End controlPort(IBlockState state, BlockPos pos, EnumFacing side, Vec3d hit) {
      Block block = state.func_177230_c();
      boolean flat = block instanceof PanelIO panel && !panel.console || block instanceof PanelIO.Wing wing && !wing.console;
      boolean console = block instanceof PanelIO panelx && panelx.console || block instanceof PanelIO.Wing wingx && wingx.console;
      EnumFacing front = block instanceof PanelIO.Wing wingxx
         ? wingxx.front(state)
         : (block instanceof RedstoneIO ? EnumFacing.NORTH : (EnumFacing)state.func_177229_b(FacingHardwareBlock.FACING));
      EnumFacing face = flat ? front : front.func_176734_d();
      if (side != face) {
         return null;
      } else {
         double dx = hit.field_72450_a - pos.func_177958_n() - 0.5;
         double dz = hit.field_72449_c - pos.func_177952_p() - 0.5;
         double u = 0.5 + dx * face.func_82599_e() - dz * face.func_82601_c();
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

         if (!(Math.abs(u - center) > 0.085) && !(Math.abs(hit.field_72448_b - pos.func_177956_o() - height) > tolerance)) {
            double depth = flat ? -0.303 : 0.51;
            return new PatchLinks.End(
               pos,
               -3,
               port,
               new UUID(0L, 0L),
               new Vec3d(pos)
                  .func_72441_c(
                     0.5 + face.func_82601_c() * depth + face.func_82599_e() * (center - 0.5),
                     height,
                     0.5 + face.func_82599_e() * depth - face.func_82601_c() * (center - 0.5)
                  )
            );
         } else {
            return null;
         }
      }
   }

   static boolean click(World w, BlockPos pos, EnumFacing side, Vec3d hit, EntityPlayer player) {
      IBlockState s = w.func_180495_p(pos);
      boolean desktop = s.func_177230_c() instanceof DesktopCaseBlock;
      boolean rack = s.func_177230_c() == IndustrialOC.RACK || desktop;
      if (!rack && !device(s.func_177230_c())) {
         return false;
      } else {
         PatchLinks.End end;
         if (controlDevice(s.func_177230_c()) | s.func_177230_c() instanceof WideDrive) {
            end = WideDrive.controlPort(s.func_177230_c().func_176221_a(s, w, pos), pos, side, hit);
            if (end == null) {
               return false;
            }
         } else {
            EnumFacing rear = s.func_177227_a().contains(FacingHardwareBlock.FACING)
               ? ((EnumFacing)s.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d()
               : EnumFacing.SOUTH;
            boolean adapter = s.func_177230_c() == IndustrialOC.ADAPTER;
            if (adapter) {
               rear = rear.func_176734_d();
            }

            if (side != rear) {
               return false;
            }

            double dx = hit.field_72450_a - pos.func_177958_n() - 0.5;
            double dz = hit.field_72449_c - pos.func_177952_p() - 0.5;
            double y = hit.field_72448_b - pos.func_177956_o();
            double u = 0.5 + dx * rear.func_82599_e() - dz * rear.func_82601_c();
            int port = u < 0.3 ? 16 : 17;
            double center = port == 16 ? 0.23 : 0.37;
            boolean drive = s.func_177230_c() instanceof DriveBlock;
            boolean upper = WideDrive.paired(s.func_177230_c()) == IndustrialOC.STACK && y >= 0.09375 + DriveStack.lift(s);
            double level = drive ? (upper ? 0.140625 + DriveStack.lift(s) : 0.046875 + DriveStack.lift(s)) : 0.5;
            boolean floppy = s.func_177230_c() == IndustrialOC.FLOPPY
               || WideDrive.paired(s.func_177230_c()) == IndustrialOC.STACK && upper != (Boolean)s.func_177229_b(DriveBlock.HIGH);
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
                  new Vec3d(pos)
                     .func_72441_c(
                        0.5 + rear.func_82601_c() * depth + rear.func_82599_e() * (center - 0.5),
                        level,
                        0.5 + rear.func_82599_e() * depth - rear.func_82601_c() * (center - 0.5)
                     )
               );
            } else {
               boolean top = !desktop && (Boolean)s.func_177229_b(ServerRack.TOP);
               RackTile r = (RackTile)w.func_175625_s(top ? pos.func_177977_b() : pos);
               RackBlade b = r == null ? null : r.at(ServerRack.hitUnit(top, (float)y));
               if (b == null || Ports.missing(port = Ports.peripheral(b, u, y, top))) {
                  return false;
               }

               end = r.port(b, port);
            }
         }

         boolean cable = player.func_184614_ca().func_77973_b() == ServerRack.PERIPHERAL;
         if (w.field_72995_K) {
            return cable;
         } else if (!w.func_175660_a(player, pos)) {
            return false;
         } else {
            PatchLinks data = PatchLinks.get(w);
            PatchLinks.Link old = data.occupied(end);
            if (old == null || !cable && !player.func_184614_ca().func_190926_b()) {
               if (!cable) {
                  return false;
               } else {
                  NBTTagCompound state = player.getEntityData();
                  if (state.func_74764_b("OpenAssemblyPeripheralPort") && state.func_74762_e("OpenAssemblyPeripheralPortDim") == w.field_73011_w.getDimension()
                     )
                   {
                     PatchLinks.End first = new PatchLinks.End(state.func_74775_l("OpenAssemblyPeripheralPort"));
                     state.func_82580_o("OpenAssemblyPeripheralPort");
                     if (valid(w, first)
                        && w.func_175660_a(player, first.pos)
                        && data.occupied(first) == null
                        && !sameDevice(first, end, WideDrive.paired(w.func_180495_p(pos).func_177230_c()) == IndustrialOC.STACK)
                        && !sameGauge(w, first, end)
                        && !(first.point.func_72438_d(end.point) > 16.0)) {
                        PatchLinks.Link wire = new PatchLinks.Link(first, end);
                        data.wires.add(wire);
                        data.func_76185_a();
                        wire.sync(w);
                        player.func_184614_ca().func_190918_g(1);
                        return true;
                     } else {
                        ServerRack.say(player, "Peripheral connection cancelled");
                        return true;
                     }
                  } else {
                     state.func_74782_a("OpenAssemblyPeripheralPort", end.save());
                     state.func_74768_a("OpenAssemblyPeripheralPortDim", w.field_73011_w.getDimension());
                     ServerRack.say(player, "First peripheral port selected");
                     return true;
                  }
               }
            } else {
               if (w.func_175660_a(player, old.a.pos) && w.func_175660_a(player, old.b.pos)) {
                  data.remove(w, old);
                  ServerRack.give(player, new ItemStack(old.cable()));
                  player.getEntityData().func_82580_o("OpenAssemblyPeripheralPort");
               }

               return true;
            }
         }
      }
   }

   static boolean sameDevice(PatchLinks.End a, PatchLinks.End b, boolean stack) {
      return a.pos.equals(b.pos) && a.bay == b.bay && (!stack || a.port / 2 == b.port / 2);
   }

   private static boolean sameGauge(World world, PatchLinks.End a, PatchLinks.End b) {
      return world.func_175625_s(a.pos) instanceof GaugeDisplay.Port first
         && world.func_175625_s(b.pos) instanceof GaugeDisplay.Port second
         && first.group().anchor().equals(second.group().anchor());
   }

   static List<BlockPos> devices(RackBlade host) {
      return !Ports.fire(host) ? Collections.emptyList() : walk(host.rack.func_145831_w(), host.rack.port(host, 16), host.rack.port(host, 17));
   }

   static List<BlockPos> devices(World w, BlockPos host) {
      return walk(w, new PatchLinks.End(host, -3, 16, new UUID(0L, 0L), new Vec3d(host)), new PatchLinks.End(host, -3, 17, new UUID(0L, 0L), new Vec3d(host)));
   }

   private static List<BlockPos> walk(World w, PatchLinks.End a, PatchLinks.End b) {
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
               && w.func_180495_p(next.pos).func_177230_c() != IndustrialOC.CASE
               && seen.add(next.pos)) {
               if (w.func_175625_s(next.pos) instanceof GaugeDisplay.Port gauge) {
                  GaugeDisplay.Group group = gauge.group();
                  if (expandedGauges.add(group.anchor())) {
                     for (int x = 0; x < group.width(); x++) {
                        for (int y = 0; y < group.height(); y++) {
                           BlockPos member = group.anchor().func_177967_a(group.right(), x).func_177981_b(y);
                           byte var10005 = 17;
                           enqueuePorts(queue, next, member, WideDrive.lastPort(17, member, w));
                        }
                     }
                  }
               } else {
                  BlockPos var10002 = next.pos;
                  enqueuePorts(
                     queue, next, next.pos, WideDrive.lastPort(w.func_180495_p(next.pos).func_177230_c() == IndustrialOC.STACK ? 19 : 17, var10002, w)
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

   static void broken(World w, BlockPos pos) {
      Wiring.cleanup(w, pos);
      if (!w.field_72995_K) {
         PatchLinks data = PatchLinks.get(w);

         for (PatchLinks.Link wire : new ArrayList<>(data.wires)) {
            if (wire.a.port >= 16 && (wire.a.pos.equals(pos) || wire.b.pos.equals(pos))) {
               data.remove(w, wire);
               InventoryHelper.func_180173_a(w, pos.func_177958_n() + 0.5, pos.func_177956_o() + 0.5, pos.func_177952_p() + 0.5, new ItemStack(wire.cable()));
            }
         }
      }
   }
}
