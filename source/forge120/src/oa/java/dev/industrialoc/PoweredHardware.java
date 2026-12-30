package dev.industrialoc;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;

import net.minecraftforge.items.ItemStackHandler;


import dev.powertransport.api.WideEnergyPort;
import java.math.BigInteger;
import java.util.Objects;
import li.cil.oc.api.Network;
import li.cil.oc.api.network.Connector;
import li.cil.oc.api.network.Environment;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.SidedEnvironment;
import li.cil.oc.api.network.Visibility;

abstract class PoweredHardware extends BlockEntity implements Environment, SidedEnvironment, EnvironmentHost, WideEnergyPort {
   PoweredHardware(net.minecraft.world.level.block.entity.BlockEntityType<?> kind,net.minecraft.core.BlockPos bp,net.minecraft.world.level.block.state.BlockState state){super(kind,bp,state);}
   private static final long RF_CAPACITY = 200000L;
   private static final double RF_PER_OC = 10.0;
   long rf;
   private Connector power;
   private CompoundTag savedPower;
   private boolean joined;
   private final IEnergyStorage forge = new IEnergyStorage() {
      {
         Objects.requireNonNull(PoweredHardware.this);
      }

      public int receiveEnergy(int amount, boolean simulate) {
         return (int)PoweredHardware.this.receiveLong(null, amount, simulate);
      }

      public int extractEnergy(int amount, boolean simulate) {
         return 0;
      }

      public int getEnergyStored() {
         return (int)PoweredHardware.this.rf;
      }

      public int getMaxEnergyStored() {
         return 200000;
      }

      public boolean canExtract() {
         return false;
      }

      public boolean canReceive() {
         return true;
      }
   };
   int mains;

   abstract ItemStackHandler inventory();

   abstract boolean accepts(int var1, ItemStack var2);

   abstract void updateHardware();

   void updateClient() {
   }

   void onNetworkJoined() {
   }

   abstract void disconnectHardware();

   public final void tick() {
      this.rf = this.mains = Wiring.supply(this, (int)this.rf, 200000);
      if (this.level.isClientSide) {
         this.updateClient();
      } else if (!this.joined) {
         Node node = this.node();
         if (node != null) {
            Network.joinOrCreateNetwork(this);
            if (node.network() == null) {
               Network.joinNewNetwork(node);
            }

            this.power = (Connector)Network.newNode(this, Visibility.None).withConnector(20000.0).create();
            if (this.savedPower != null) {
               this.power.loadData(this.savedPower);
               this.savedPower = null;
            }

            node.connect(this.power);
            this.joined = true;
            this.onNetworkJoined();
         }
      } else {
         if (this.rf > 0L) {
            long room = (long)Math.floor(Math.max(0.0, this.power.localBufferSize() - this.power.localBuffer()) * 10.0);
            long moved = Math.min(room, this.rf);
            if (moved > 0L && this.power.tryChangeBuffer(moved / 10.0)) {
               this.rf -= moved;
               this.setChanged();
            }
         }

         this.updateHardware();
      }
   }

   final boolean hasRF(int demand) {
      return this.power != null && this.power.globalBuffer() * 10.0 + this.rf >= demand;
   }

   final boolean drawRF(int cost) {
      return this.power != null && this.power.tryChangeBuffer(-cost / 10.0);
   }

   private void leave() {
      this.disconnectHardware();
      if (this.power != null) {
         this.savedPower = new CompoundTag();
         this.power.saveData(this.savedPower);
         this.power.remove();
         this.power = null;
      }

      this.joined = false;
   }

   public void setRemoved() {
      if (this.level != null && !this.level.isClientSide) {
         this.leave();
      }

      super.setRemoved();
   }

   public void onChunkUnloaded() {
      if (this.level != null && !this.level.isClientSide) {
         this.leave();
      }

      super.onChunkUnloaded();
   }

   public Level getEnvironmentLevel() {
      return this.level;
   }

   public double xPosition() {
      return this.worldPosition.getX() + 0.5;
   }

   public double yPosition() {
      return this.worldPosition.getY() + 0.5;
   }

   public double zPosition() {
      return this.worldPosition.getZ() + 0.5;
   }

   public void markChanged() {
      this.setChanged();
   }

   public Node sidedNode(Direction side) {
      return this.node();
   }

   public boolean canConnect(Direction side) {
      return true;
   }

   public void onConnect(Node node) {
   }

   public void onDisconnect(Node node) {
   }

   public void onMessage(Message message) {
   }

   public long receiveLong(Direction var1, long var2, boolean var4) {
      return 0L;
   }

   public long extractLong(Direction face, long amount, boolean simulate) {
      return 0L;
   }

   public BigInteger receiveWide(Direction face, BigInteger amount, boolean simulate) {
      return BigInteger.valueOf(this.receiveLong(face, amount.max(BigInteger.ZERO).min(BigInteger.valueOf(200000L)).longValueExact(), simulate));
   }

   public BigInteger extractWide(Direction face, BigInteger amount, boolean simulate) {
      return BigInteger.ZERO;
   }

   public boolean canConnectEnergy(Direction side) {
      return true;
   }

   public int receiveEnergy(Direction side, int amount, boolean simulate) {
      return (int)this.receiveLong(side, amount, simulate);
   }

   public int getEnergyStored(Direction side) {
      return (int)this.rf;
   }

   public int getMaxEnergyStored(Direction side) {
      return 200000;
   }

   
    private final java.util.Map<Direction,net.minecraftforge.common.util.LazyOptional<IEnergyStorage>> energyCaps=new java.util.HashMap<>();
    @Override public void invalidateCaps(){
        super.invalidateCaps();
        energyCaps.values().forEach(net.minecraftforge.common.util.LazyOptional::invalidate);
        energyCaps.clear();
    }
    @Override public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(Capability<T> c,Direction f){
        if(c!=ForgeCapabilities.ENERGY || isRemoved())return super.getCapability(c,f);
        return energyCaps.computeIfAbsent(f,d->net.minecraftforge.common.util.LazyOptional.of(()->this.forge)).cast();
    }


   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
      super.saveAdditional(tag);
      tag.putLong("BufferedRF", this.rf);
      if (this.power != null) {
         CompoundTag buffer = new CompoundTag();
         this.power.saveData(buffer);
         tag.put("Power", buffer);
      } else if (this.savedPower != null) {
         tag.put("Power", this.savedPower);
      }

      return tag;
   }

   public void load(CompoundTag tag) {
      super.load(tag);
      this.rf = Math.max(0L, Math.min(200000L, tag.getLong("BufferedRF")));
      this.savedPower = tag.contains("Power", 10) ? tag.getCompound("Power") : null;
   }
}
