package dev.industrialoc;

import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

final class VgaCable {
   private static final String KEY = "OpenAssemblyVgaPort";

   static BlockPos origin(World w, BlockPos p) {
      TileEntity t = w.func_175625_s(p);
      return t instanceof VgaCable.Panel ? ((VgaCable.Panel)t).displayOrigin() : p;
   }

   static PatchLinks.Link link(World w, BlockPos p) {
      BlockPos panel = origin(w, p);
      if (w.field_72995_K) {
         for (TileEntity t : w.field_147482_g) {
            if (t instanceof RackTile) {
               for (PatchLinks.Link l : ((RackTile)t).visible) {
                  if (l.b.bay == -2 && origin(w, l.b.pos).equals(panel)) {
                     return l;
                  }
               }
            }
         }
      } else {
         for (PatchLinks.Link lx : PatchLinks.get(w).wires) {
            if (lx.b.bay == -2 && w.func_175667_e(lx.b.pos) && origin(w, lx.b.pos).equals(panel) && w.func_175667_e(lx.a.pos)) {
               TileEntity tx = w.func_175625_s(lx.a.pos);
               if (tx instanceof RackTile) {
                  return lx;
               }
            }
         }
      }

      return null;
   }

   static RackTile connected(World w, BlockPos p) {
      PatchLinks.Link l = link(w, p);
      return l == null ? null : (RackTile)w.func_175625_s(l.a.pos);
   }

   static RackBlade source(World w, BlockPos p) {
      PatchLinks.Link l = link(w, p);
      if (l == null) {
         return null;
      } else if (l.a.bay >= 0) {
         return l.a.blade(w);
      } else {
         RackTile rack = (RackTile)w.func_175625_s(l.a.pos);

         for (RackBlade b : rack.blades) {
            if (b != null && !Ports.noVideo(b)) {
               return b;
            }
         }

         return null;
      }
   }

   static boolean click(World w, BlockPos p, EntityPlayer player, EnumFacing side, float x, float y, float z) {
      y = Wiring.screenY(y, w, p);
      IBlockState s = w.func_180495_p(p);
      if (player.func_70093_af() && side == ((EnumFacing)s.func_177229_b(FacingHardwareBlock.FACING)).func_176734_d()) {
         boolean desktop = s.func_177230_c() instanceof DesktopCaseBlock;
         boolean rack = s.func_177230_c() == IndustrialOC.RACK || desktop;
         if (!rack && !origin(w, p).equals(p)) {
            return false;
         } else {
            double u = side == EnumFacing.NORTH ? 1.0F - x : (side == EnumFacing.SOUTH ? x : (side == EnumFacing.EAST ? 1.0F - z : z));
            double center = rack ? 0.6 : 0.5;
            if (Wiring.equivalent(player.func_184614_ca().func_77973_b()) == ServerRack.PATCH) {
               return false;
            } else if ((rack || !(Math.abs(y - 0.5) > 0.09)) && !(Math.abs(u - center) > (rack ? 1.0 : 0.14))) {
               if (w.field_72995_K) {
                  return true;
               } else if (!w.func_175660_a(player, p)) {
                  return true;
               } else {
                  PatchLinks data = PatchLinks.get(w);
                  PatchLinks.End end = new PatchLinks.End(
                     p,
                     rack ? -1 : -2,
                     0,
                     new UUID(0L, 0L),
                     new Vec3d(p)
                        .func_72441_c(
                           0.5 + side.func_82601_c() * 0.515 + side.func_82599_e() * (center - 0.5),
                           0.5,
                           0.5 + side.func_82599_e() * 0.515 - side.func_82601_c() * (center - 0.5)
                        )
                  );
                  if (rack) {
                     boolean top = !desktop && (Boolean)s.func_177229_b(ServerRack.TOP);
                     RackTile base = (RackTile)w.func_175625_s(top ? p.func_177977_b() : p);
                     RackBlade blade = base == null ? null : base.at(ServerRack.hitUnit(top, y));
                     if (blade == null || Ports.missing(top = (boolean)Ports.display(blade, u, y, top))) {
                        return false;
                     }

                     end = base.port(blade, top);
                  }

                  PatchLinks.Link used = data.occupied(end);
                  if (used != null) {
                     if (w.func_175660_a(player, used.a.pos) && w.func_175660_a(player, used.b.pos)) {
                        data.remove(w, used);
                        ServerRack.give(player, new ItemStack(used.cable()));
                        player.getEntityData().func_82580_o("OpenAssemblyVgaPort");
                     }

                     return true;
                  } else if (Wiring.equivalent(player.func_184614_ca().func_77973_b()) != ServerRack.VGA) {
                     return false;
                  } else {
                     NBTTagCompound state = player.getEntityData();
                     if (state.func_74764_b("OpenAssemblyVgaPort") && state.func_74762_e("OpenAssemblyVgaPortDim") == w.field_73011_w.getDimension()) {
                        PatchLinks.End first = new PatchLinks.End(state.func_74775_l("OpenAssemblyVgaPort"));
                        state.func_82580_o("OpenAssemblyVgaPort");
                        PatchLinks.End out = rack ? end : first;
                        PatchLinks.End in = rack ? first : end;
                        if (Ports.videoType(out.port) == -1
                           && out.blade(w) != null
                           && in.bay == -2
                           && w.func_175667_e(first.pos)
                           && w.func_175660_a(player, first.pos)
                           && w.func_175625_s(out.pos) instanceof RackTile
                           && IndustrialOC.panelBlock(w.func_180495_p(in.pos).func_177230_c()) == IndustrialOC.MONITOR
                           && data.occupied(first) == null
                           && connected(w, in.pos) == null
                           && !(Wiring.video(first.point.func_72438_d(end.point), player, out) > 16.0)) {
                           PatchLinks.Link var10000 = new PatchLinks.Link(out, in);
                           Wiring.mark(var10000, player);
                           PatchLinks.Link link = var10000;
                           data.wires.add(link);
                           data.func_76185_a();
                           link.sync(w);
                           player.func_184614_ca().func_190918_g(1);
                           ServerRack.say(player, "VGA connected");
                           return true;
                        } else {
                           ServerRack.say(player, "VGA link unavailable");
                           return true;
                        }
                     } else {
                        state.func_74782_a("OpenAssemblyVgaPort", end.save());
                        state.func_74768_a("OpenAssemblyVgaPortDim", w.field_73011_w.getDimension());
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

   static void broken(World w, BlockPos p) {
      if (!w.field_72995_K) {
         PatchLinks data = PatchLinks.get(w);

         for (PatchLinks.Link l : new ArrayList<>(data.wires)) {
            if (l.b.bay == -2 && (l.a.pos.equals(p) || l.b.pos.equals(p))) {
               data.remove(w, l);
               InventoryHelper.func_180173_a(w, p.func_177958_n() + 0.5, p.func_177956_o() + 0.5, p.func_177952_p() + 0.5, new ItemStack(l.cable()));
            }
         }
      }
   }

   interface Panel {
      BlockPos displayOrigin();
   }
}
