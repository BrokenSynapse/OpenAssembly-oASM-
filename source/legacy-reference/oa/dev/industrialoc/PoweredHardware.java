package dev.industrialoc;

import cofh.redstoneflux.api.IEnergyReceiver;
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
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.common.Optional.Interface;
import net.minecraftforge.items.ItemStackHandler;

@Interface(iface = "cofh.redstoneflux.api.IEnergyReceiver", modid = "redstoneflux")
abstract class PoweredHardware extends TileEntity implements Environment, SidedEnvironment, EnvironmentHost, ITickable, WideEnergyPort, IEnergyReceiver {
   private static final long RF_CAPACITY = 200000L;
   private static final double RF_PER_OC = 10.0;
   long rf;
   private Connector power;
   private NBTTagCompound savedPower;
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

   public final void func_73660_a() {
      this.rf = this.mains = Wiring.supply(this, (int)this.rf, 200000);
      if (this.field_145850_b.field_72995_K) {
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
               this.power.load(this.savedPower);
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
               this.func_70296_d();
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
         this.savedPower = new NBTTagCompound();
         this.power.save(this.savedPower);
         this.power.remove();
         this.power = null;
      }

      this.joined = false;
   }

   public void func_145843_s() {
      if (this.field_145850_b != null && !this.field_145850_b.field_72995_K) {
         this.leave();
      }

      super.func_145843_s();
   }

   public void onChunkUnload() {
      if (this.field_145850_b != null && !this.field_145850_b.field_72995_K) {
         this.leave();
      }

      super.onChunkUnload();
   }

   public World world() {
      return this.field_145850_b;
   }

   public double xPosition() {
      return this.field_174879_c.func_177958_n() + 0.5;
   }

   public double yPosition() {
      return this.field_174879_c.func_177956_o() + 0.5;
   }

   public double zPosition() {
      return this.field_174879_c.func_177952_p() + 0.5;
   }

   public void markChanged() {
      this.func_70296_d();
   }

   public Node sidedNode(EnumFacing side) {
      return this.node();
   }

   public boolean canConnect(EnumFacing side) {
      return true;
   }

   public void onConnect(Node node) {
   }

   public void onDisconnect(Node node) {
   }

   public void onMessage(Message message) {
   }

   public long receiveLong(EnumFacing var1, long var2, boolean var4) {
      return 0L;
   }

   public long extractLong(EnumFacing face, long amount, boolean simulate) {
      return 0L;
   }

   public BigInteger receiveWide(EnumFacing face, BigInteger amount, boolean simulate) {
      return BigInteger.valueOf(this.receiveLong(face, amount.max(BigInteger.ZERO).min(BigInteger.valueOf(200000L)).longValueExact(), simulate));
   }

   public BigInteger extractWide(EnumFacing face, BigInteger amount, boolean simulate) {
      return BigInteger.ZERO;
   }

   public boolean canConnectEnergy(EnumFacing side) {
      return true;
   }

   public int receiveEnergy(EnumFacing side, int amount, boolean simulate) {
      return (int)this.receiveLong(side, amount, simulate);
   }

   public int getEnergyStored(EnumFacing side) {
      return (int)this.rf;
   }

   public int getMaxEnergyStored(EnumFacing side) {
      return 200000;
   }

   public boolean hasCapability(Capability<?> capability, EnumFacing side) {
      return capability == CapabilityEnergy.ENERGY || super.hasCapability(capability, side);
   }

   public <T> T getCapability(Capability<T> capability, EnumFacing side) {
      return (T)(capability == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(this.forge) : super.getCapability(capability, side));
   }

   public NBTTagCompound func_189515_b(NBTTagCompound tag) {
      super.func_189515_b(tag);
      tag.func_74772_a("BufferedRF", this.rf);
      if (this.power != null) {
         NBTTagCompound buffer = new NBTTagCompound();
         this.power.save(buffer);
         tag.func_74782_a("Power", buffer);
      } else if (this.savedPower != null) {
         tag.func_74782_a("Power", this.savedPower);
      }

      return tag;
   }

   public void func_145839_a(NBTTagCompound tag) {
      super.func_145839_a(tag);
      this.rf = Math.max(0L, Math.min(200000L, tag.func_74763_f("BufferedRF")));
      this.savedPower = tag.func_150297_b("Power", 10) ? tag.func_74775_l("Power") : null;
   }
}
