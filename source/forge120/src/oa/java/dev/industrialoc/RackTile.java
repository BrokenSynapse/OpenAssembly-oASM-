package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class RackTile extends BlockEntity implements WideRfInput {
   public RackTile(net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(ForgeContent.types.get(RackTile.class),bp,state);}
   final RackBlade[] blades = new RackBlade[32];
   final List<PatchLinks.Link> visible = new ArrayList<>();
   final List<CompoundTag> overflow = new ArrayList<>();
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

   String powerWarning() {
      return getBlockState().getBlock() instanceof DesktopCaseBlock
         ? "PC needs RF. Check the IEC cable and outlet power."
         : "Rack needs RF. Check the IEC cable and outlet power.";
   }

   static boolean canSupply(int buffer, int demand) {
      return demand > 0 && buffer >= demand;
   }

   @Override
   public int acceptRf(Direction var1, int var2, boolean var3) {
      return 0;
   }

   
    private final java.util.Map<Direction,net.minecraftforge.common.util.LazyOptional<IEnergyStorage>> energyCaps=new java.util.HashMap<>();
    @Override public void invalidateCaps(){
        super.invalidateCaps();
        energyCaps.values().forEach(net.minecraftforge.common.util.LazyOptional::invalidate);
        energyCaps.clear();
    }
    @Override public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(Capability<T> c,Direction f){
        if(c!=ForgeCapabilities.ENERGY || isRemoved())return super.getCapability(c,f);
        return energyCaps.computeIfAbsent(f,d->net.minecraftforge.common.util.LazyOptional.of(()->new IEnergyStorage() {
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
      })).cast();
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
      this.setChanged();
      if (this.level != null) {
         this.level
            .sendBlockUpdated(
               this.worldPosition, this.level.getBlockState(this.worldPosition), this.level.getBlockState(this.worldPosition), 2
            );
      }
   }

   void frontClick(Player p, int unit) {
      if (!SizedRack.reserved(this, p, unit)) {
         if (this.level.mayInteract(p, this.worldPosition)) {
            if (!this.overflow.isEmpty() && p.isShiftKeyDown() && p.getMainHandItem().isEmpty()) {
               CompoundTag saved = this.overflow.remove(0);
               this.releaseOverflow(saved, p);
               this.changed();
            } else {
               RackBlade b = this.at(unit);
               ItemStack held = p.getMainHandItem();
               if (b == null) {
                  if (!(Block.byItem(held.getItem()) instanceof DesktopCaseBlock)) {
                     int h = ServerRack.units(held.getItem());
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

                        ItemStack module = held.split(1);
                        this.blades[unit] = new RackBlade(this, unit, module);
                        this.changed();
                     }
                  }
               } else if (p.isShiftKeyDown() && held.isEmpty()) {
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
                  p.getPersistentData().putUUID("OpenAssemblyRackConsole", b.id);
                  ComputerMenus.open(p,
                     100 + b.bay,
                     this.level,
                     this.worldPosition.getX(),
                     this.worldPosition.getY(),
                     this.worldPosition.getZ()
                  );
               }
            }
         }
      }
   }

   @Override public void onLoad(){super.onLoad(); if(level.isClientSide)VgaCable.racks.put(this,true);}

   static RackTile linked(Level world, BlockPos panel) {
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
               BlockEntity base = world.getBlockEntity(upper.getBlockPos().below());
               return base instanceof RackTile ? (RackTile)base : null;
            }
         }
      }
   }

   static boolean openMonitor(Level world, BlockPos panel, Player player) {
      if (VgaCable.link(world, panel) == null) {
         return false;
      } else {
         if (world.isClientSide) {
            RackDisplayScreen.open(panel);
         }

         return true;
      }
   }

   private void status(Player player) {
      ServerRack.say(player, "Rack: " + this.stored + " / 400000 RF, " + this.demand() + " RF/t");
   }

   PatchLinks.End port(RackBlade b, int port) {
      Direction f = ((Direction)this.level.getBlockState(this.worldPosition).getValue(FacingHardwareBlock.FACING)).getOpposite();
      double u = Ports.jack(port == 16 ? 0.23 : (port == 17 ? 0.37 : (port == -1 ? 0.6 : (b.isSwitch() ? 0.15 + port * 0.1 : 0.78))), b, port);
      return new PatchLinks.End(
         this.worldPosition,
         b.bay,
         port,
         b.id,
         new Vec3(
            this.worldPosition.getX() + 0.5 + f.getStepX() * Desk.depth(0.516, b) + f.getStepZ() * (u - 0.5),
            this.worldPosition.getY() + Ports.level((b.bay + b.height() * 0.5) * 0.0625, b, port),
            this.worldPosition.getZ() + 0.5 + f.getStepZ() * Desk.depth(0.516, b) - f.getStepX() * (u - 0.5)
         )
      );
   }

   boolean portClick(Player p, int u, double x, double y) {
      if (!this.level.mayInteract(p, this.worldPosition)) {
         return false;
      } else {
         RackBlade b = this.at(u);
         if (b == null) {
            return false;
         } else {
            int n = Ports.ethernet(b.isSwitch() ? (int)Math.round((x - 0.15) / 0.1) : 0, b, x, y);
            if (n >= 0 && n <= 7 && (b.isSwitch() || Wiring.equivalent(p.getMainHandItem().getItem()) == ServerRack.PATCH || !(Math.abs(x - 0.78) > 1.0))) {
               PatchLinks.get(this.level).click(p, this.port(b, n));
               return true;
            } else {
               return false;
            }
         }
      }
   }

   void removeWires(RackBlade b, Player p) {
      PatchLinks data = PatchLinks.get(this.level);

      for (PatchLinks.Link l : new ArrayList<>(data.wires)) {
         if (l.a.id.equals(b.id) || l.b.id.equals(b.id)) {
            data.remove(this.level, l);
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
      Containers.dropItemStack(
         this.level,
         this.worldPosition.getX() + 0.5,
         this.worldPosition.getY() + 0.5,
         this.worldPosition.getZ() + 0.5,
         s
      );
   }

   private void releaseOverflow(CompoundTag saved, Player player) {
      PatchLinks data = PatchLinks.get(this.level);
      UUID id = saved.getUUID("ID");

      for (PatchLinks.Link link : new ArrayList<>(data.wires)) {
         if (link.a.id.equals(id) || link.b.id.equals(id)) {
            data.remove(this.level, link);
            ItemStack cable = new ItemStack(link.cable());
            if (player == null) {
               this.drop(cable);
            } else {
               ServerRack.give(player, cable);
            }
         }
      }

      ItemStack item = ItemStack.of(saved.getCompound("Module"));
      if (player == null) {
         this.drop(item);
      } else {
         ServerRack.give(player, item);
      }
   }

   void dropAll() {
      Wiring.cleanup(this);

      for (CompoundTag saved : this.overflow) {
         this.releaseOverflow(saved, null);
      }

      this.overflow.clear();
      VgaCable.broken(this.level, this.worldPosition);

      for (RackBlade b : this.blades) {
         if (b != null) {
            this.removeWires(b, null);
            this.drop(b.pack());
         }
      }

      Arrays.fill(this.blades, null);
   }

   public void tick() {
      this.stored = Wiring.supply(this, this.stored, 400000);
      SizedRack.updateLamp(this);
      if (this.level.isClientSide) {
         DriveSounds.rackMotors(this);
      } else {
         int demand = this.demand();
         this.powered = canSupply(this.stored, demand);
         if (this.powered) {
            this.stored -= demand;
            this.setChanged();
         }

         for (RackBlade b : this.blades) {
            if (b != null) {
               b.tick();
            }
         }

         DriveSounds.rackMotors(this);
      }
   }

   public void onChunkUnloaded() {
      for (RackBlade b : this.blades) {
         if (b != null) {
            b.detach();
         }
      }

      super.onChunkUnloaded();
   }

   public void setRemoved() {
      for (RackBlade b : this.blades) {
         if (b != null) {
            b.detach();
         }
      }

      super.setRemoved();
   }

   CompoundTag modules(CompoundTag n, boolean full) {
      ListTag list = new ListTag();

      for (RackBlade b : this.blades) {
         if (b != null) {
            CompoundTag t = new CompoundTag();
            Ports.sync(t, b, full);
            t.putInt("Bay", b.bay);
            t.putUUID("ID", b.id);
            t.put("Module", (full ? b.snapshot() : new ItemStack(b.module.getItem())).serializeNBT());
            list.add(t);
         }
      }

      if (full) {
         for (CompoundTag saved : this.overflow) {
            list.add(saved.copy());
         }
      }

      n.put("Modules", list);
      return n;
   }

   void loadModules(CompoundTag n) {
      this.overflow.clear();
      Arrays.fill(this.blades, null);
      ListTag list = n.getList("Modules", 10);

      for (int i = 0; i < list.size(); i++) {
         CompoundTag t = list.getCompound(i);
         int u = t.getInt("Bay");
         ItemStack item = ItemStack.of(t.getCompound("Module"));
         int h = ServerRack.units(item.getItem());
         if (h > 0 && u >= 0 && u + h <= this.blades.length) {
            RackBlade b = new RackBlade(this, u, item);
            b.id = t.getUUID("ID");
            Ports.load(t, b);
            this.blades[u] = b;
         } else if (h > 0) {
            this.overflow.add(t.copy());
         }
      }
   }

   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag n) {
      super.saveAdditional(n);
      n.putInt("RF", this.stored);
      return this.modules(n, true);
   }

   public void load(CompoundTag n) {
      super.load(n);
      this.stored = n.getInt("RF");
      this.loadModules(n);
   }

   public CompoundTag getUpdateTag() {
      CompoundTag n = this.modules(new CompoundTag(), false);
      n.putInt("x", this.worldPosition.getX());
      n.putInt("y", this.worldPosition.getY());
      n.putInt("z", this.worldPosition.getZ());
      ListTag ls = new ListTag();
      if (this.level != null && !this.level.isClientSide) {
         for (PatchLinks.Link l : PatchLinks.get(this.level).wires) {
            if (l.a.pos.equals(this.worldPosition) || l.b.pos.equals(this.worldPosition)) {
               Ports.align(l, this.level);
               ls.add(l.save());
            }
         }
      }

      n.put("Links", ls);
      n.putBoolean("BaseLive", this.baseLive);
      return n;
   }

   public void handleUpdateTag(CompoundTag n) {
      this.baseLive = n.getBoolean("BaseLive");
      this.loadModules(n);
      this.visible.clear();
      ListTag ls = n.getList("Links", 10);

      for (int i = 0; i < ls.size(); i++) {
         this.visible.add(new PatchLinks.Link(ls.getCompound(i)));
      }
   }

   public ClientboundBlockEntityDataPacket getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public void onDataPacket(Connection m, ClientboundBlockEntityDataPacket p) {
      this.handleUpdateTag(p.getTag());
   }

   public AABB getRenderBoundingBox() {
      return new AABB(this.worldPosition, this.worldPosition.offset(1, 2, 1)).inflate(17.0);
   }

   public boolean triggerEvent(int var1, int var2) {
      if (DriveSounds.driveEvent(var1)) {
         DriveSounds.receive(this, var1, var2);
         return true;
      } else {
         return super.triggerEvent(var1, var2);
      }
   }
}
