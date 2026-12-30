package dev.industrialoc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

public final class RackTile extends TileEntity implements ITickable, WideRfInput {
   final RackBlade[] blades = new RackBlade[32];
   final List<PatchLinks.Link> visible = new ArrayList<>();
   final List<NBTTagCompound> overflow = new ArrayList<>();
   int stored;
   boolean powered;
   boolean baseLive;

   int demand() {
      long total = 0L;

      for (RackBlade b : this.blades) {
         if (b != null) {
            total += b.loadRF();
         }
      }

      return (int)Math.min(2147483647L, total);
   }

   static boolean canSupply(int buffer, int demand) {
      return demand > 0 && buffer >= demand;
   }

   @Override
   public int acceptRf(EnumFacing var1, int var2, boolean var3) {
      return 0;
   }

   public boolean hasCapability(Capability<?> c, EnumFacing f) {
      return c == CapabilityEnergy.ENERGY || super.hasCapability(c, f);
   }

   public <T> T getCapability(Capability<T> c, final EnumFacing f) {
      return (T)(c == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(new IEnergyStorage() {
         {
            Objects.requireNonNull(RackTile.this);
         }

         public boolean canReceive() {
            return true;
         }

         public boolean canExtract() {
            return false;
         }

         public int extractEnergy(int n, boolean sim) {
            return 0;
         }

         public int getEnergyStored() {
            return RackTile.this.stored;
         }

         public int getMaxEnergyStored() {
            return 400000;
         }

         public int receiveEnergy(int n, boolean sim) {
            return RackTile.this.acceptRf(f, n, sim);
         }
      }) : super.getCapability(c, f));
   }

   RackBlade at(int u) {
      if (u >= 0 && u < this.blades.length) {
         for (int i = u; i >= 0; i--) {
            if (this.blades[i] != null) {
               return i + this.blades[i].height() > u ? this.blades[i] : null;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   void changed() {
      this.func_70296_d();
      if (this.field_145850_b != null) {
         this.field_145850_b
            .func_184138_a(
               this.field_174879_c, this.field_145850_b.func_180495_p(this.field_174879_c), this.field_145850_b.func_180495_p(this.field_174879_c), 2
            );
      }
   }

   void frontClick(EntityPlayer p, int unit) {
      if (!SizedRack.reserved(this, p, unit)) {
         if (this.field_145850_b.func_175660_a(p, this.field_174879_c)) {
            if (!this.overflow.isEmpty() && p.func_70093_af() && p.func_184614_ca().func_190926_b()) {
               NBTTagCompound saved = this.overflow.remove(0);
               this.releaseOverflow(saved, p);
               this.changed();
            } else {
               RackBlade b = this.at(unit);
               ItemStack held = p.func_184614_ca();
               if (b == null) {
                  if (!(Block.func_149634_a(held.func_77973_b()) instanceof DesktopCaseBlock)) {
                     int h = ServerRack.units(held.func_77973_b());
                     if (h == 0) {
                        this.status(p);
                     } else if (h + unit > SizedRack.units(this)) {
                        ServerRack.say(p, "Chassis extends above the rack");
                     } else {
                        for (int n = unit; n < unit + h; n++) {
                           if (this.at(n) != null) {
                              ServerRack.say(p, "Adjacent rack units are occupied");
                              return;
                           }
                        }

                        ItemStack module = held.func_77979_a(1);
                        this.blades[unit] = new RackBlade(this, unit, module);
                        this.changed();
                     }
                  }
               } else if (p.func_70093_af() && held.func_190926_b()) {
                  if (!b.vm.active() && !b.bios.open) {
                     this.removeWires(b, p);
                     ServerRack.give(p, b.pack());
                     this.blades[b.bay] = null;
                     this.changed();
                  } else {
                     ServerRack.say(p, "Power down the chassis first");
                  }
               } else if (b.isSwitch()) {
                  this.status(p);
               } else {
                  p.getEntityData().func_186854_a("OpenAssemblyRackConsole", b.id);
                  p.openGui(
                     IndustrialOC.instance,
                     100 + b.bay,
                     this.field_145850_b,
                     this.field_174879_c.func_177958_n(),
                     this.field_174879_c.func_177956_o(),
                     this.field_174879_c.func_177952_p()
                  );
               }
            }
         }
      }
   }

   static RackTile linked(World world, BlockPos panel) {
      RackTile explicit = VgaCable.connected(world, panel);
      if (explicit != null) {
         return explicit;
      } else {
         RackTile lower = BusCable.connected(world, panel, RackTile.class);
         if (lower != null) {
            return lower;
         } else {
            RackPowerTap upper = BusCable.connected(world, panel, RackPowerTap.class);
            if (upper == null) {
               return null;
            } else {
               TileEntity base = world.func_175625_s(upper.func_174877_v().func_177977_b());
               return base instanceof RackTile ? (RackTile)base : null;
            }
         }
      }
   }

   static boolean openMonitor(World world, BlockPos panel, EntityPlayer player) {
      if (VgaCable.link(world, panel) == null) {
         return false;
      } else {
         if (world.field_72995_K) {
            RackDisplayScreen.open(panel);
         }

         return true;
      }
   }

   private void status(EntityPlayer player) {
      ServerRack.say(player, "Rack: " + this.stored + " / 400000 RF, " + this.demand() + " RF/t");
   }

   PatchLinks.End port(RackBlade b, int port) {
      EnumFacing f = ((EnumFacing)this.field_145850_b.func_180495_p(this.field_174879_c).func_177229_b(FacingHardwareBlock.FACING)).func_176734_d();
      double u = Ports.jack(port == 16 ? 0.23 : (port == 17 ? 0.37 : (port == -1 ? 0.6 : (b.isSwitch() ? 0.15 + port * 0.1 : 0.78))), b, port);
      return new PatchLinks.End(
         this.field_174879_c,
         b.bay,
         port,
         b.id,
         new Vec3d(
            this.field_174879_c.func_177958_n() + 0.5 + f.func_82601_c() * Desk.depth(0.516, b) + f.func_82599_e() * (u - 0.5),
            this.field_174879_c.func_177956_o() + Ports.level((b.bay + b.height() * 0.5) * 0.0625, b, port),
            this.field_174879_c.func_177952_p() + 0.5 + f.func_82599_e() * Desk.depth(0.516, b) - f.func_82601_c() * (u - 0.5)
         )
      );
   }

   boolean portClick(EntityPlayer p, int u, double x, double y) {
      if (!this.field_145850_b.func_175660_a(p, this.field_174879_c)) {
         return false;
      } else {
         RackBlade b = this.at(u);
         if (b == null) {
            return false;
         } else {
            int n = Ports.ethernet(b.isSwitch() ? (int)Math.round((x - 0.15) / 0.1) : 0, b, x, y);
            if (n >= 0 && n <= 7 && (b.isSwitch() || Wiring.equivalent(p.func_184614_ca().func_77973_b()) == ServerRack.PATCH || !(Math.abs(x - 0.78) > 1.0))) {
               PatchLinks.get(this.field_145850_b).click(p, this.port(b, n));
               return true;
            } else {
               return false;
            }
         }
      }
   }

   void removeWires(RackBlade b, EntityPlayer p) {
      PatchLinks data = PatchLinks.get(this.field_145850_b);

      for (PatchLinks.Link l : new ArrayList<>(data.wires)) {
         if (l.a.id.equals(b.id) || l.b.id.equals(b.id)) {
            data.remove(this.field_145850_b, l);
            ItemStack cable = new ItemStack(l.cable());
            if (p != null) {
               ServerRack.give(p, cable);
            } else {
               this.drop(cable);
            }
         }
      }
   }

   void drop(ItemStack s) {
      InventoryHelper.func_180173_a(
         this.field_145850_b,
         this.field_174879_c.func_177958_n() + 0.5,
         this.field_174879_c.func_177956_o() + 0.5,
         this.field_174879_c.func_177952_p() + 0.5,
         s
      );
   }

   private void releaseOverflow(NBTTagCompound saved, EntityPlayer player) {
      PatchLinks data = PatchLinks.get(this.field_145850_b);
      UUID id = saved.func_186857_a("ID");

      for (PatchLinks.Link link : new ArrayList<>(data.wires)) {
         if (link.a.id.equals(id) || link.b.id.equals(id)) {
            data.remove(this.field_145850_b, link);
            ItemStack cable = new ItemStack(link.cable());
            if (player == null) {
               this.drop(cable);
            } else {
               ServerRack.give(player, cable);
            }
         }
      }

      ItemStack item = new ItemStack(saved.func_74775_l("Module"));
      if (player == null) {
         this.drop(item);
      } else {
         ServerRack.give(player, item);
      }
   }

   void dropAll() {
      Wiring.cleanup(this);

      for (NBTTagCompound saved : this.overflow) {
         this.releaseOverflow(saved, null);
      }

      this.overflow.clear();
      VgaCable.broken(this.field_145850_b, this.field_174879_c);

      for (RackBlade b : this.blades) {
         if (b != null) {
            this.removeWires(b, null);
            this.drop(b.pack());
         }
      }

      Arrays.fill(this.blades, null);
   }

   public void func_73660_a() {
      this.stored = Wiring.supply(this, this.stored, 400000);
      SizedRack.updateLamp(this);
      if (this.field_145850_b.field_72995_K) {
         DriveSounds.rackMotors(this);
      } else {
         int demand = this.demand();
         this.powered = canSupply(this.stored, demand);
         if (this.powered) {
            this.stored -= demand;
            this.func_70296_d();
         }

         for (RackBlade b : this.blades) {
            if (b != null) {
               b.tick();
            }
         }

         DriveSounds.rackMotors(this);
      }
   }

   public void onChunkUnload() {
      for (RackBlade b : this.blades) {
         if (b != null) {
            b.detach();
         }
      }

      super.onChunkUnload();
   }

   public void func_145843_s() {
      for (RackBlade b : this.blades) {
         if (b != null) {
            b.detach();
         }
      }

      super.func_145843_s();
   }

   NBTTagCompound modules(NBTTagCompound n, boolean full) {
      NBTTagList list = new NBTTagList();

      for (RackBlade b : this.blades) {
         if (b != null) {
            NBTTagCompound t = new NBTTagCompound();
            Ports.sync(t, b, full);
            t.func_74768_a("Bay", b.bay);
            t.func_186854_a("ID", b.id);
            t.func_74782_a("Module", (full ? b.snapshot() : new ItemStack(b.module.func_77973_b())).serializeNBT());
            list.func_74742_a(t);
         }
      }

      if (full) {
         for (NBTTagCompound saved : this.overflow) {
            list.func_74742_a(saved.func_74737_b());
         }
      }

      n.func_74782_a("Modules", list);
      return n;
   }

   void loadModules(NBTTagCompound n) {
      this.overflow.clear();
      Arrays.fill(this.blades, null);
      NBTTagList list = n.func_150295_c("Modules", 10);

      for (int i = 0; i < list.func_74745_c(); i++) {
         NBTTagCompound t = list.func_150305_b(i);
         int u = t.func_74762_e("Bay");
         ItemStack item = new ItemStack(t.func_74775_l("Module"));
         int h = ServerRack.units(item.func_77973_b());
         if (h > 0 && u >= 0 && u + h <= this.blades.length) {
            RackBlade b = new RackBlade(this, u, item);
            b.id = t.func_186857_a("ID");
            Ports.load(t, b);
            this.blades[u] = b;
         } else if (h > 0) {
            this.overflow.add(t.func_74737_b());
         }
      }
   }

   public NBTTagCompound func_189515_b(NBTTagCompound n) {
      super.func_189515_b(n);
      n.func_74768_a("RF", this.stored);
      return this.modules(n, true);
   }

   public void func_145839_a(NBTTagCompound n) {
      super.func_145839_a(n);
      this.stored = n.func_74762_e("RF");
      this.loadModules(n);
   }

   public NBTTagCompound func_189517_E_() {
      NBTTagCompound n = this.modules(new NBTTagCompound(), false);
      n.func_74768_a("x", this.field_174879_c.func_177958_n());
      n.func_74768_a("y", this.field_174879_c.func_177956_o());
      n.func_74768_a("z", this.field_174879_c.func_177952_p());
      NBTTagList ls = new NBTTagList();
      if (this.field_145850_b != null && !this.field_145850_b.field_72995_K) {
         for (PatchLinks.Link l : PatchLinks.get(this.field_145850_b).wires) {
            if (l.a.pos.equals(this.field_174879_c) || l.b.pos.equals(this.field_174879_c)) {
               Ports.align(l, this.field_145850_b);
               ls.func_74742_a(l.save());
            }
         }
      }

      n.func_74782_a("Links", ls);
      n.func_74757_a("BaseLive", this.baseLive);
      return n;
   }

   public void handleUpdateTag(NBTTagCompound n) {
      this.baseLive = n.func_74767_n("BaseLive");
      this.loadModules(n);
      this.visible.clear();
      NBTTagList ls = n.func_150295_c("Links", 10);

      for (int i = 0; i < ls.func_74745_c(); i++) {
         this.visible.add(new PatchLinks.Link(ls.func_150305_b(i)));
      }
   }

   public SPacketUpdateTileEntity func_189518_D_() {
      return new SPacketUpdateTileEntity(this.field_174879_c, 0, this.func_189517_E_());
   }

   public void onDataPacket(NetworkManager m, SPacketUpdateTileEntity p) {
      this.handleUpdateTag(p.func_148857_g());
   }

   public AxisAlignedBB getRenderBoundingBox() {
      return new AxisAlignedBB(this.field_174879_c, this.field_174879_c.func_177982_a(1, 2, 1)).func_186662_g(17.0);
   }

   public boolean func_145842_c(int var1, int var2) {
      if (var1 >= DriveSounds.SPINDLE_EVENT && var1 <= DriveSounds.PARK) {
         DriveSounds.receive(this, var1, var2);
         return true;
      } else {
         return super.func_145842_c(var1, var2);
      }
   }
}
