package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

public final class PatchLinks extends SavedData {
   static final String KEY = "oasm_patch_links";
   private static final String PORT_ID = "oasm_ethernet_port";
   private static final int DESKTOP = -4;
   private static final int RELAY = -5;
   final List<PatchLinks.Link> wires = new ArrayList<>();

   public PatchLinks() {
      
   }

   public PatchLinks(String name) {
      
   }

   static PatchLinks get(Level w) {
      if(w instanceof net.minecraft.server.level.ServerLevel server)
          return server.getDataStorage().computeIfAbsent(tag->{var links=new PatchLinks();links.readFromNBT(tag);return links;},PatchLinks::new,KEY);
      return new PatchLinks();
   }

   PatchLinks.Link occupied(PatchLinks.End e) {
      for (PatchLinks.Link l : this.wires) {
         if (l.a.same(e) || l.b.same(e)) {
            return l;
         }
      }

      return null;
   }

   void remove(Level w, PatchLinks.Link l) {
      if (this.wires.remove(l)) {
         this.setDirty();
         l.sync(w);
      }
   }

   private static PatchLinks.End external(BlockEntity tile, int bay, boolean create) {
      CompoundTag tag = tile.getPersistentData();
      if (!tag.hasUUID("oasm_ethernet_port")) {
         if (!create) {
            return null;
         }

         tag.putUUID("oasm_ethernet_port", UUID.randomUUID());
         tile.setChanged();
      }

      BlockPos pos = tile.getBlockPos();
      BlockState state = tile.getLevel().getBlockState(pos);
      Direction rear = ((Direction)state.getValue(FacingHardwareBlock.FACING)).getOpposite();
      int portHeight = bay == -5 && SatelliteRelay.hasMast(state) ? 3 : 0;
      return new PatchLinks.End(
         pos,
         bay,
         0,
         tag.getUUID("oasm_ethernet_port"),
         new Vec3(
            pos.getX() + 0.5 + rear.getStepX() * 0.505,
            pos.getY() + portHeight + 0.5,
            pos.getZ() + 0.5 + rear.getStepZ() * 0.505
         )
      );
   }

   private static PatchLinks.End liveExternal(Level world, PatchLinks.End endpoint) {
      if (endpoint.port == 0 && world.hasChunkAt(endpoint.pos)) {
         BlockEntity tile = world.getBlockEntity(endpoint.pos);
         if (tile == null || tile.isRemoved()) {
            return null;
         } else if (endpoint.bay == -5 && tile instanceof SatelliteRelay.Port && SatelliteRelay.formed(world, endpoint.pos)) {
            return external(tile, -5, false);
         } else {
            return endpoint.bay == -4 && world.getBlockState(endpoint.pos).getBlock() == IndustrialOC.CASE ? external(tile, -4, false) : null;
         }
      } else {
         return null;
      }
   }

   static boolean valid(Level world, PatchLinks.End endpoint) {
      if (endpoint.bay < 0) {
         PatchLinks.End active = liveExternal(world, endpoint);
         return active != null && active.same(endpoint);
      } else {
         RackBlade blade = endpoint.blade(world);
         return blade != null && endpoint.port >= 0 && endpoint.port < (blade.isSwitch() ? 8 : Ports.nics(blade));
      }
   }

   static boolean clickExternal(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand, Direction side, float x, float y, float z) {
      if (!(Math.abs(y - 0.5) > 0.16) && (side == null || !(Math.abs((side.getAxis() == Axis.X ? z : x) - 0.5) > 0.15))) {
         if (hand == InteractionHand.MAIN_HAND
            && side == ((Direction)state.getValue(FacingHardwareBlock.FACING)).getOpposite()
            && (player.isShiftKeyDown() || Wiring.equivalent(player.getMainHandItem().getItem()) == ServerRack.PATCH)
            && world.mayInteract(player, pos)) {
            if (!world.isClientSide) {
               BlockEntity tile = world.getBlockEntity(pos);
               if (tile == null) {
                  return false;
               }

               int bay = tile instanceof SatelliteRelay.Port ? -5 : -4;
               if (bay == -5 && !SatelliteRelay.formed(world, pos)) {
                  return false;
               }

               PatchLinks links = get(world);
               PatchLinks.End port = external(tile, bay, false);
               if (port == null && Wiring.equivalent(player.getMainHandItem().getItem()) != ServerRack.PATCH) {
                  return false;
               }

               links.click(player, port == null ? external(tile, bay, true) : port);
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   static void breakExternal(Level world, BlockPos pos) {
      Wiring.cleanup(world, pos);
      if (!world.isClientSide) {
         PatchLinks links = get(world);

         for (PatchLinks.Link wire : new ArrayList<>(links.wires)) {
            if (wire.externalEthernet() && (wire.a.pos.equals(pos) || wire.b.pos.equals(pos))) {
               links.remove(world, wire);
               Block.popResource(world, pos, new ItemStack(wire.cable()));
            }
         }
      }
   }

   static PatchLinks.End relay(BlockEntity desktop) {
      if (!desktop.isRemoved()
         && desktop.getLevel().hasChunkAt(desktop.getBlockPos())
         && desktop.getLevel().getBlockEntity(desktop.getBlockPos()) == desktop) {
         PatchLinks.End start = external(desktop, -4, false);
         return start == null ? null : get(desktop.getLevel()).relay(desktop.getLevel(), start);
      } else {
         return null;
      }
   }

   static PatchLinks.End relay(RackBlade blade) {
      Level world = blade.rack.getLevel();
      return blade.rack.powered && !blade.rack.isRemoved() && world.hasChunkAt(blade.rack.getBlockPos())
         ? Ports.relay(get(world), world, blade.rack.port(blade, 0), blade)
         : null;
   }

   PatchLinks.End relay(Level world, PatchLinks.End start) {
      if (!valid(world, start)) {
         return null;
      } else {
         Set<UUID> seen = new HashSet<>();
         Queue<PatchLinks.End> ports = new ArrayDeque<>();
         seen.add(start.id);
         ports.add(start);

         while (!ports.isEmpty()) {
            PatchLinks.End here = ports.remove();
            PatchLinks.Link link = Wiring.through(this, here, world, 0);
            if (link != null && Wiring.equivalent(link.cable()) == ServerRack.PATCH) {
               PatchLinks.End next = link.a.same(here) ? link.b : link.a;
               if (seen.add(next.id) && valid(world, next)) {
                  if (next.bay == -5) {
                     return next;
                  }

                  RackBlade blade = next.blade(world);
                  if (blade != null && blade.isSwitch() && blade.rack.powered) {
                     for (int port = 0; port < 8; port++) {
                        if (port != next.port) {
                           ports.add(blade.rack.port(blade, port));
                        }
                     }
                  }
               }
            }
         }

         return null;
      }
   }

   void click(Player var1, PatchLinks.End var2) {
      Wiring.click(this, var1, var2);
   }

   boolean unplugAimed(Player p) {
      if (!p.isShiftKeyDown()) {
         return false;
      } else {
         Vec3 eye = p.getEyePosition(1.0F);
         Vec3 dir = p.getLookAngle();
         double reach = p.getBlockReach();
         BlockHitResult hit = (BlockHitResult)p.pick(reach,1f,false);
         double nearest = hit == null ? reach : eye.distanceTo(hit.getLocation());
         PatchLinks.Link best = null;

         for (PatchLinks.Link wire : this.wires) {
            if (!(wire.a.point.distanceTo(eye) > reach + 2002.0)) {
               for (int i = 1; i < 192; i++) {
                  Vec3 delta = wire.point(i / 192.0).subtract(eye);
                  double t = delta.dot(dir);
                  if (t >= 0.0 && t < nearest && delta.subtract(dir.scale(t)).lengthSqr() < 0.003025) {
                     nearest = t;
                     best = wire;
                  }
               }
            }
         }

         if (best != null && p.level().mayInteract(p, best.a.pos) && p.level().mayInteract(p, best.b.pos)) {
            this.remove(p.level(), best);
            ServerRack.give(p, new ItemStack(best.cable()));
            return true;
         } else {
            return false;
         }
      }
   }

   public CompoundTag save(CompoundTag n) {
      ListTag list = new ListTag();

      for (PatchLinks.Link l : this.wires) {
         list.add(l.save());
      }

      n.put("w", list);
      return n;
   }

   public void readFromNBT(CompoundTag n) {
      this.wires.clear();
      ListTag list = n.getList("w", 10);

      for (int i = 0; i < list.size(); i++) {
         this.wires.add(new PatchLinks.Link(list.getCompound(i)));
      }
   }

   static class End {
      final BlockPos pos;
      final int bay;
      final int port;
      final UUID id;
      Vec3 point;

      End(BlockPos p, int b, int n, UUID id, Vec3 point) {
         // A ray hit may reference a MutableBlockPos that Minecraft reuses.
         this.pos = p.immutable();
         this.bay = b;
         this.port = n;
         this.id = id;
         this.point = point;
      }

      private static UUID savedId(CompoundTag tag) {
         // The preview hashed BlockPos.toString(), which changed between a
         // MutableBlockPos click and a BlockPos lookup. Repair only fixed ports.
         // Rack blades, network cards and satellite dishes own persistent IDs.
         int bay = tag.getInt("b");
         return switch (bay) {
            case -3, -6, -7, -8, -9, -10, -11, -12 ->
               Wiring.fixedId(WorldPosition.load(tag, "p"), bay);
            default -> tag.getUUID("id");
         };
      }

      boolean same(PatchLinks.End e) {
         return this.id.equals(e.id) && this.port == e.port && this.pos.equals(e.pos) && this.bay == e.bay;
      }

      CompoundTag save() {
         CompoundTag n = new CompoundTag();
         n.putBoolean("Centered", true);
         WorldPosition.save(n, "p", this.pos);
         n.putInt("b", this.bay);
         n.putInt("n", this.port);
         n.putUUID("id", this.id);
         n.putDouble("x", this.point.x);
         n.putDouble("y", this.point.y);
         n.putDouble("z", this.point.z);
         return n;
      }

      End(CompoundTag n) {
         this(
            WorldPosition.load(n, "p"),
            n.getInt("b"),
            n.getInt("n"),
            savedId(n),
            new Vec3(
               n.getDouble("x"),
               !n.getBoolean("Centered") && n.getInt("b") >= 0
                  ? WorldPosition.load(n, "p").getY() + ServerRack.portY(n.getInt("b"))
                  : n.getDouble("y"),
               n.getDouble("z")
            )
         );
      }

      RackBlade blade(Level w) {
         if (w.hasChunkAt(this.pos) && w.getBlockEntity(this.pos) instanceof RackTile) {
            RackBlade b = ((RackTile)w.getBlockEntity(this.pos)).at(this.bay);
            return Ports.active(b != null && b.id.equals(this.id) ? b : null, this.port);
         } else {
            return Ports.active(null, this.port);
         }
      }
   }

   static class Link {
      final PatchLinks.End a;
      final PatchLinks.End b;
      public String lead;

      Item cable() {
         return Wiring.drop(this.a.port >= 16 ? ServerRack.PERIPHERAL : (this.b.bay == -2 ? ServerRack.VGA : ServerRack.PATCH), this);
      }

      Link(PatchLinks.End a, PatchLinks.End b) {
         this.a = a;
         this.b = b;
      }

      boolean externalEthernet() {
         return this.a.bay <= -4 || this.b.bay <= -4;
      }

      Link(CompoundTag n) {
         this(new PatchLinks.End(n.getCompound("a")), new PatchLinks.End(n.getCompound("b")));
         Wiring.load(this, n);
      }

      CompoundTag save() {
         CompoundTag n = new CompoundTag();
         n.put("a", this.a.save());
         n.put("b", this.b.save());
         Wiring.save(n, this);
         return n;
      }

      Vec3 point(double t) {
         Vec3 d = this.b.point.subtract(this.a.point);
         Vec3 line = this.a.point.add(d.scale(t));
         if (this.a.port >= 16 && this.a.pos.equals(this.b.pos) && this.a.bay == -3 && this.b.bay == -3) {
            double x = this.a.point.x - this.a.pos.getX() - 0.5;
            double z = this.a.point.z - this.a.pos.getZ() - 0.5;
            double bow = 0.72 * t * (1.0 - t);
            return line.add(
               Math.abs(x) > Math.abs(z) ? Math.signum(x) * bow : 0.0, -bow * 0.25, Math.abs(z) >= Math.abs(x) ? Math.signum(z) * bow : 0.0
            );
         } else {
            return line.add(0.0, -4.0 * t * (1.0 - t) * Math.min(1.8, 0.12 + d.length() * 0.12), 0.0);
         }
      }

      void sync(Level w) {
         for (PatchLinks.End e : new PatchLinks.End[]{this.a, this.b}) {
            if (w.hasChunkAt(e.pos) && w.getBlockEntity(e.pos) instanceof RackTile) {
               ((RackTile)w.getBlockEntity(e.pos)).changed();
            }
         }
      }
   }
}
