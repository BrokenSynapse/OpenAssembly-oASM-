package dev.industrialoc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumFacing.Axis;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;

public final class PatchLinks extends WorldSavedData {
   static final String KEY = "oasm_patch_links";
   private static final String PORT_ID = "oasm_ethernet_port";
   private static final int DESKTOP = -4;
   private static final int RELAY = -5;
   final List<PatchLinks.Link> wires = new ArrayList<>();

   public PatchLinks() {
      super("oasm_patch_links");
   }

   public PatchLinks(String name) {
      super(name);
   }

   static PatchLinks get(World w) {
      PatchLinks data = (PatchLinks)w.getPerWorldStorage().func_75742_a(PatchLinks.class, "oasm_patch_links");
      if (data == null) {
         data = new PatchLinks();
         w.getPerWorldStorage().func_75745_a("oasm_patch_links", data);
      }

      return data;
   }

   PatchLinks.Link occupied(PatchLinks.End e) {
      for (PatchLinks.Link l : this.wires) {
         if (l.a.same(e) || l.b.same(e)) {
            return l;
         }
      }

      return null;
   }

   void remove(World w, PatchLinks.Link l) {
      if (this.wires.remove(l)) {
         this.func_76185_a();
         l.sync(w);
      }
   }

   private static PatchLinks.End external(TileEntity tile, int bay, boolean create) {
      NBTTagCompound tag = tile.getTileData();
      if (!tag.func_186855_b("oasm_ethernet_port")) {
         if (!create) {
            return null;
         }

         tag.func_186854_a("oasm_ethernet_port", UUID.randomUUID());
         tile.func_70296_d();
      }

      BlockPos pos = tile.func_174877_v();
      IBlockState state = tile.func_145831_w().func_180495_p(pos);
      EnumFacing rear = ((EnumFacing)state.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d();
      int portHeight = bay == -5 && SatelliteRelay.hasMast(state) ? 3 : 0;
      return new PatchLinks.End(
         pos,
         bay,
         0,
         tag.func_186857_a("oasm_ethernet_port"),
         new Vec3d(
            pos.func_177958_n() + 0.5 + rear.func_82601_c() * 0.505,
            pos.func_177956_o() + portHeight + 0.5,
            pos.func_177952_p() + 0.5 + rear.func_82599_e() * 0.505
         )
      );
   }

   private static PatchLinks.End liveExternal(World world, PatchLinks.End endpoint) {
      if (endpoint.port == 0 && world.func_175667_e(endpoint.pos)) {
         TileEntity tile = world.func_175625_s(endpoint.pos);
         if (tile == null || tile.func_145837_r()) {
            return null;
         } else if (endpoint.bay == -5 && tile instanceof SatelliteRelay.Port && SatelliteRelay.formed(world, endpoint.pos)) {
            return external(tile, -5, false);
         } else {
            return endpoint.bay == -4 && world.func_180495_p(endpoint.pos).func_177230_c() == IndustrialOC.CASE ? external(tile, -4, false) : null;
         }
      } else {
         return null;
      }
   }

   static boolean valid(World world, PatchLinks.End endpoint) {
      if (endpoint.bay < 0) {
         PatchLinks.End active = liveExternal(world, endpoint);
         return active != null && active.same(endpoint);
      } else {
         RackBlade blade = endpoint.blade(world);
         return blade != null && endpoint.port >= 0 && endpoint.port < (blade.isSwitch() ? 8 : Ports.nics(blade));
      }
   }

   static boolean clickExternal(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
      if (!(Math.abs(y - 0.5) > 0.16) && (side == null || !(Math.abs((side.func_176740_k() == Axis.X ? z : x) - 0.5) > 0.15))) {
         if (hand == EnumHand.MAIN_HAND
            && side == ((EnumFacing)state.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d()
            && (player.func_70093_af() || Wiring.equivalent(player.func_184614_ca().func_77973_b()) == ServerRack.PATCH)
            && world.func_175660_a(player, pos)) {
            if (!world.field_72995_K) {
               TileEntity tile = world.func_175625_s(pos);
               if (tile == null) {
                  return false;
               }

               int bay = tile instanceof SatelliteRelay.Port ? -5 : -4;
               if (bay == -5 && !SatelliteRelay.formed(world, pos)) {
                  return false;
               }

               PatchLinks links = get(world);
               PatchLinks.End port = external(tile, bay, false);
               if (port == null && Wiring.equivalent(player.func_184614_ca().func_77973_b()) != ServerRack.PATCH) {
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

   static void breakExternal(World world, BlockPos pos) {
      Wiring.cleanup(world, pos);
      if (!world.field_72995_K) {
         PatchLinks links = get(world);

         for (PatchLinks.Link wire : new ArrayList<>(links.wires)) {
            if (wire.externalEthernet() && (wire.a.pos.equals(pos) || wire.b.pos.equals(pos))) {
               links.remove(world, wire);
               Block.func_180635_a(world, pos, new ItemStack(wire.cable()));
            }
         }
      }
   }

   static PatchLinks.End relay(TileEntity desktop) {
      if (!desktop.func_145837_r()
         && desktop.func_145831_w().func_175667_e(desktop.func_174877_v())
         && desktop.func_145831_w().func_175625_s(desktop.func_174877_v()) == desktop) {
         PatchLinks.End start = external(desktop, -4, false);
         return start == null ? null : get(desktop.func_145831_w()).relay(desktop.func_145831_w(), start);
      } else {
         return null;
      }
   }

   static PatchLinks.End relay(RackBlade blade) {
      World world = blade.rack.func_145831_w();
      return blade.rack.powered && !blade.rack.func_145837_r() && world.func_175667_e(blade.rack.func_174877_v())
         ? Ports.relay(get(world), world, blade.rack.port(blade, 0), blade)
         : null;
   }

   PatchLinks.End relay(World world, PatchLinks.End start) {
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

   void click(EntityPlayer var1, PatchLinks.End var2) {
      Wiring.click(this, var1, var2);
   }

   boolean unplugAimed(EntityPlayer p) {
      if (!p.func_70093_af()) {
         return false;
      } else {
         Vec3d eye = p.func_174824_e(1.0F);
         Vec3d dir = p.func_70040_Z();
         double reach = p.func_110148_a(EntityPlayer.REACH_DISTANCE).func_111126_e();
         RayTraceResult hit = p.field_70170_p.func_147447_a(eye, eye.func_178787_e(dir.func_186678_a(reach)), false, true, false);
         double nearest = hit == null ? reach : eye.func_72438_d(hit.field_72307_f);
         PatchLinks.Link best = null;

         for (PatchLinks.Link wire : this.wires) {
            if (!(wire.a.point.func_72438_d(eye) > reach + 2002.0)) {
               for (int i = 1; i < 192; i++) {
                  Vec3d delta = wire.point(i / 192.0).func_178788_d(eye);
                  double t = delta.func_72430_b(dir);
                  if (t >= 0.0 && t < nearest && delta.func_178788_d(dir.func_186678_a(t)).func_189985_c() < 0.003025) {
                     nearest = t;
                     best = wire;
                  }
               }
            }
         }

         if (best != null && p.field_70170_p.func_175660_a(p, best.a.pos) && p.field_70170_p.func_175660_a(p, best.b.pos)) {
            this.remove(p.field_70170_p, best);
            ServerRack.give(p, new ItemStack(best.cable()));
            return true;
         } else {
            return false;
         }
      }
   }

   public NBTTagCompound func_189551_b(NBTTagCompound n) {
      NBTTagList list = new NBTTagList();

      for (PatchLinks.Link l : this.wires) {
         list.func_74742_a(l.save());
      }

      n.func_74782_a("w", list);
      return n;
   }

   public void func_76184_a(NBTTagCompound n) {
      this.wires.clear();
      NBTTagList list = n.func_150295_c("w", 10);

      for (int i = 0; i < list.func_74745_c(); i++) {
         this.wires.add(new PatchLinks.Link(list.func_150305_b(i)));
      }
   }

   static class End {
      final BlockPos pos;
      final int bay;
      final int port;
      final UUID id;
      Vec3d point;

      End(BlockPos p, int b, int n, UUID id, Vec3d point) {
         this.pos = p;
         this.bay = b;
         this.port = n;
         this.id = id;
         this.point = point;
      }

      boolean same(PatchLinks.End e) {
         return this.id.equals(e.id) && this.port == e.port && this.pos.equals(e.pos) && this.bay == e.bay;
      }

      NBTTagCompound save() {
         NBTTagCompound n = new NBTTagCompound();
         n.func_74757_a("Centered", true);
         WorldPosition.save(n, "p", this.pos);
         n.func_74768_a("b", this.bay);
         n.func_74768_a("n", this.port);
         n.func_186854_a("id", this.id);
         n.func_74780_a("x", this.point.field_72450_a);
         n.func_74780_a("y", this.point.field_72448_b);
         n.func_74780_a("z", this.point.field_72449_c);
         return n;
      }

      End(NBTTagCompound n) {
         this(
            WorldPosition.load(n, "p"),
            n.func_74762_e("b"),
            n.func_74762_e("n"),
            n.func_186857_a("id"),
            new Vec3d(
               n.func_74769_h("x"),
               !n.func_74767_n("Centered") && n.func_74762_e("b") >= 0
                  ? WorldPosition.load(n, "p").func_177956_o() + ServerRack.portY(n.func_74762_e("b"))
                  : n.func_74769_h("y"),
               n.func_74769_h("z")
            )
         );
      }

      RackBlade blade(World w) {
         if (w.func_175667_e(this.pos) && w.func_175625_s(this.pos) instanceof RackTile) {
            RackBlade b = ((RackTile)w.func_175625_s(this.pos)).at(this.bay);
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

      Link(NBTTagCompound n) {
         this(new PatchLinks.End(n.func_74775_l("a")), new PatchLinks.End(n.func_74775_l("b")));
         Wiring.load(this, n);
      }

      NBTTagCompound save() {
         NBTTagCompound n = new NBTTagCompound();
         n.func_74782_a("a", this.a.save());
         n.func_74782_a("b", this.b.save());
         Wiring.save(n, this);
         return n;
      }

      Vec3d point(double t) {
         Vec3d d = this.b.point.func_178788_d(this.a.point);
         Vec3d line = this.a.point.func_178787_e(d.func_186678_a(t));
         if (this.a.port >= 16 && this.a.pos.equals(this.b.pos) && this.a.bay == -3 && this.b.bay == -3) {
            double x = this.a.point.field_72450_a - this.a.pos.func_177958_n() - 0.5;
            double z = this.a.point.field_72449_c - this.a.pos.func_177952_p() - 0.5;
            double bow = 0.72 * t * (1.0 - t);
            return line.func_72441_c(
               Math.abs(x) > Math.abs(z) ? Math.signum(x) * bow : 0.0, -bow * 0.25, Math.abs(z) >= Math.abs(x) ? Math.signum(z) * bow : 0.0
            );
         } else {
            return line.func_72441_c(0.0, -4.0 * t * (1.0 - t) * Math.min(1.8, 0.12 + d.func_72433_c() * 0.12), 0.0);
         }
      }

      void sync(World w) {
         for (PatchLinks.End e : new PatchLinks.End[]{this.a, this.b}) {
            if (w.func_175667_e(e.pos) && w.func_175625_s(e.pos) instanceof RackTile) {
               ((RackTile)w.func_175625_s(e.pos)).changed();
            }
         }
      }
   }
}
