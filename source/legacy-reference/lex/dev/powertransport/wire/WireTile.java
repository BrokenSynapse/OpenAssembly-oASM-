package dev.powertransport.wire;

import dev.powertransport.api.LongEnergyPort;
import dev.powertransport.api.WideEnergyPort;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

public final class WireTile extends TileEntity implements WideEnergyPort {
   static final int CHANNELS = 17;
   private static final int CHANNEL_MASK = 131071;
   private static final ThreadLocal<Boolean> ROUTING = new ThreadLocal<>();
   private static final BigInteger LONG_LIMIT = BigInteger.valueOf(Long.MAX_VALUE);
   private static final BigInteger INT_LIMIT = BigInteger.valueOf(2147483647L);
   private final int[] faces = new int[6];
   private final int[] terminalDyes = new int[6];
   private final IEnergyStorage[] forgePorts = new IEnergyStorage[6];

   public WireTile() {
      for (EnumFacing face : EnumFacing.field_82609_l) {
         this.forgePorts[face.func_176745_a()] = new WireTile.ForgePort(face);
      }
   }

   int mask(EnumFacing face) {
      return this.faces[face.func_176745_a()];
   }

   boolean has(EnumFacing face, int channel) {
      return (this.mask(face) & 1 << channel) != 0;
   }

   EnumFacing closestFace(float x, float y, float z) {
      float[] depth = new float[]{y, 1.0F - y, z, 1.0F - z, x, 1.0F - x};
      EnumFacing closest = null;
      float distance = Float.POSITIVE_INFINITY;

      for (EnumFacing face : EnumFacing.field_82609_l) {
         if (this.mask(face) != 0 && depth[face.func_176745_a()] < distance) {
            distance = depth[face.func_176745_a()];
            closest = face;
         }
      }

      return closest;
   }

   void add(EnumFacing face, int channel) {
      this.faces[face.func_176745_a()] |= 1 << channel;
      this.sync();
   }

   int removeFace(EnumFacing face) {
      int old = this.mask(face);
      this.faces[face.func_176745_a()] = 0;
      this.terminalDyes[face.func_176745_a()] = 0;
      this.sync();
      return old;
   }

   boolean remove(EnumFacing face, int strand) {
      if (!this.has(face, strand)) {
         return false;
      } else {
         this.faces[face.func_176745_a()] &= ~(1 << strand);
         if (strand == 0) {
            this.terminalDyes[face.func_176745_a()] = 0;
         }

         this.sync();
         return true;
      }
   }

   void toggleTerminalDye(EnumFacing face, int channel) {
      int index = face.func_176745_a();
      this.terminalDyes[index] = this.terminalDyes[index] == channel ? 0 : channel;
      this.sync();
   }

   boolean isEmpty() {
      for (int mask : this.faces) {
         if (mask != 0) {
            return false;
         }
      }

      return true;
   }

   private void sync() {
      this.func_70296_d();
      IBlockState state = this.field_145850_b.func_180495_p(this.field_174879_c);
      this.field_145850_b.func_184138_a(this.field_174879_c, state, state, 3);
   }

   public NBTTagCompound func_189515_b(NBTTagCompound tag) {
      super.func_189515_b(tag);
      tag.func_74783_a("channels", this.faces);
      tag.func_74783_a("terminalDyes", this.terminalDyes);
      return tag;
   }

   public void func_145839_a(NBTTagCompound tag) {
      super.func_145839_a(tag);
      int[] saved = tag.func_74759_k("channels");
      int[] savedDyes = tag.func_74759_k("terminalDyes");

      for (int i = 0; i < this.faces.length; i++) {
         this.faces[i] = i < saved.length ? saved[i] & 131071 : 0;
      }

      for (int i = 0; i < this.terminalDyes.length; i++) {
         int dye = i < savedDyes.length ? savedDyes[i] : 0;
         this.terminalDyes[i] = dye > 0 && dye < 17 ? dye : 0;
      }
   }

   public NBTTagCompound func_189517_E_() {
      return this.func_189515_b(new NBTTagCompound());
   }

   public SPacketUpdateTileEntity func_189518_D_() {
      return new SPacketUpdateTileEntity(this.field_174879_c, 0, this.func_189517_E_());
   }

   public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
      this.handleUpdateTag(packet.func_148857_g());
   }

   private WireTile at(BlockPos position) {
      if (!this.field_145850_b.func_175667_e(position)) {
         return null;
      } else {
         TileEntity tile = this.field_145850_b.func_175625_s(position);
         return tile instanceof WireTile ? (WireTile)tile : null;
      }
   }

   WireTile.Contact adjacent(EnumFacing mount, EnumFacing along, int shape) {
      if (along.func_176740_k() == mount.func_176740_k()) {
         return null;
      } else if (shape == 1) {
         return new WireTile.Contact(this, along);
      } else {
         BlockPos next = this.field_174879_c.func_177972_a(along);
         EnumFacing nextMount = mount;
         if (shape == 2) {
            if (!this.field_145850_b.func_175667_e(next) || this.field_145850_b.isSideSolid(next, along.func_176734_d())) {
               return null;
            }

            next = next.func_177972_a(mount);
            nextMount = along.func_176734_d();
         }

         WireTile tile = this.at(next);
         return tile == null ? null : new WireTile.Contact(tile, nextMount);
      }
   }

   int bareChannels(EnumFacing mount) {
      if (!this.has(mount, 0)) {
         return 0;
      } else {
         int explicit = this.terminalDyes[mount.func_176745_a()];
         if (explicit != 0) {
            return 1 << explicit;
         } else {
            int dyes = this.mask(mount) & -2;
            if (dyes != 0) {
               return dyes;
            } else {
               for (EnumFacing along : EnumFacing.field_82609_l) {
                  for (int shape = 0; shape < 3; shape++) {
                     WireTile.Contact neighbor = this.adjacent(mount, along, shape);
                     if (neighbor != null) {
                        dyes |= neighbor.tile.mask(neighbor.mount) & -2;
                     }
                  }
               }

               return dyes == 0 ? 1 : dyes;
            }
         }
      }
   }

   boolean hasConnectedArm(EnumFacing mount, int strand, EnumFacing along) {
      for (int channels = strand == 0 ? this.bareChannels(mount) : 1 << strand; channels != 0; channels &= channels - 1) {
         int channel = Integer.numberOfTrailingZeros(channels);
         if (this.connected(mount, channel, along) != null) {
            return true;
         }
      }

      return false;
   }

   ItemTransfuserTile cornerPort(EnumFacing mount, EnumFacing along) {
      if (along.func_176740_k() == mount.func_176740_k()) {
         return null;
      } else {
         BlockPos gap = this.field_174879_c.func_177972_a(along);
         BlockPos end = gap.func_177972_a(mount);
         if (this.field_145850_b.func_175667_e(gap) && this.field_145850_b.func_175667_e(end) && !this.field_145850_b.isSideSolid(gap, along.func_176734_d())) {
            TileEntity tile = this.field_145850_b.func_175625_s(end);
            return !(tile instanceof ItemTransfuserTile) ? null : ((ItemTransfuserTile)tile).port(along.func_176734_d());
         } else {
            return null;
         }
      }
   }

   ItemTransfuserTile planePort(EnumFacing mount, EnumFacing along) {
      if (along.func_176740_k() == mount.func_176740_k()) {
         return null;
      } else {
         BlockPos end = this.field_174879_c.func_177972_a(along);
         if (!this.field_145850_b.func_175667_e(end)) {
            return null;
         } else {
            TileEntity tile = this.field_145850_b.func_175625_s(end);
            return tile instanceof ItemTransfuserTile ? ((ItemTransfuserTile)tile).port(mount) : null;
         }
      }
   }

   private ItemTransfuserTile edgePort(EnumFacing mount, EnumFacing along) {
      ItemTransfuserTile planar = this.planePort(mount, along);
      return planar != null ? planar : this.cornerPort(mount, along);
   }

   private WireTile.Contact firstEdge(EnumFacing mount, int channel, EnumFacing along) {
      for (int shape = 0; shape < 3; shape++) {
         WireTile.Contact neighbor = this.adjacent(mount, along, shape);
         if (neighbor != null && neighbor.carries(channel) && this.allowsBranch(mount, channel, along, neighbor)) {
            return neighbor;
         }
      }

      return null;
   }

   private boolean allowsBranch(EnumFacing mount, int channel, EnumFacing along, WireTile.Contact neighbor) {
      int bare = this.bareChannels(mount);
      if ((bare & 1 << channel) != 0 && Integer.bitCount(bare) > 1 && !this.has(mount, channel)) {
         if (!neighbor.tile.has(neighbor.mount, channel)) {
            return false;
         } else {
            for (int shape = 0; shape < 3; shape++) {
               for (EnumFacing candidate : EnumFacing.field_82609_l) {
                  WireTile.Contact first = this.adjacent(mount, candidate, shape);
                  if (first != null && first.tile.has(first.mount, channel)) {
                     return candidate == along && first.tile == neighbor.tile && first.mount == neighbor.mount;
                  }
               }
            }

            return false;
         }
      } else {
         return true;
      }
   }

   WireTile.Contact connected(EnumFacing mount, int channel, EnumFacing along) {
      WireTile.Contact next = this.firstEdge(mount, channel, along);
      if (next == null) {
         return null;
      } else {
         EnumFacing reverse = next.mount == mount ? along.func_176734_d() : (next.tile == this ? mount : mount.func_176734_d());
         WireTile.Contact back = next.tile.firstEdge(next.mount, channel, reverse);
         return back != null && back.tile == this && back.mount == mount ? next : null;
      }
   }

   int outsideCornerStrand(EnumFacing mount, int strand, EnumFacing along) {
      int channel = strand == 0 ? Integer.numberOfTrailingZeros(this.bareChannels(mount)) : strand;
      if (channel >= 17) {
         return -1;
      } else {
         WireTile.Contact next = this.connected(mount, channel, along);
         return next != null && next.mount != mount && next.tile != this ? next.strand(channel) : -1;
      }
   }

   private BigInteger route(EnumFacing side, BigInteger amount, boolean simulate, boolean extract) {
      return side != null && this.field_145850_b != null && !this.field_145850_b.field_72995_K
         ? this.route(side, this.field_174879_c.func_177972_a(side), this.bareChannels(side), amount, simulate, extract)
         : BigInteger.ZERO;
   }

   BigInteger pullItemPortPower(EnumFacing mount, BlockPos requester, BigInteger amount) {
      return this.route(mount, requester, this.bareChannels(mount) | this.mask(mount) & -2, amount, false, true);
   }

   private BigInteger route(EnumFacing side, BlockPos origin, int channels, BigInteger amount, boolean simulate, boolean extract) {
      if (side != null && this.field_145850_b != null && !this.field_145850_b.field_72995_K && amount.signum() > 0 && ROUTING.get() == null) {
         ArrayDeque<WireTile.RouteNode> pending = new ArrayDeque<>();
         if (this.at(origin) != null) {
            return BigInteger.ZERO;
         } else {
            seed(pending, new WireTile.Contact(this, side), channels);
            return route(this.field_145850_b, pending, origin, Collections.emptySet(), amount, simulate, extract);
         }
      } else {
         return BigInteger.ZERO;
      }
   }

   static BigInteger pullBeyondBank(
      World world, BlockPos requester, Set<CapacitorTile> visitedBanks, List<WireTile.Contact> entries, BigInteger amount, boolean simulate
   ) {
      if (amount.signum() > 0 && ROUTING.get() == null) {
         ArrayDeque<WireTile.RouteNode> pending = new ArrayDeque<>();

         for (WireTile.Contact entry : entries) {
            seed(pending, entry, entry.tile.bareChannels(entry.mount));
         }

         return route(world, pending, requester, visitedBanks, amount, simulate, true);
      } else {
         return BigInteger.ZERO;
      }
   }

   private static void seed(ArrayDeque<WireTile.RouteNode> pending, WireTile.Contact contact, int channels) {
      while (channels != 0) {
         pending.add(new WireTile.RouteNode(contact, Integer.numberOfTrailingZeros(channels)));
         channels &= channels - 1;
      }
   }

   private static BigInteger route(
      World world, ArrayDeque<WireTile.RouteNode> pending, BlockPos origin, Set<CapacitorTile> excluded, BigInteger amount, boolean simulate, boolean extract
   ) {
      Set<WireTile.RouteNode> visited = new HashSet<>();
      Set<TileEntity> endpoints = new HashSet<>(excluded);
      BigInteger remaining = amount.min(MAX_TRANSFER);
      BigInteger requested = remaining;
      ROUTING.set(true);

      try {
         while (remaining.signum() > 0 && !pending.isEmpty()) {
            WireTile.RouteNode node = pending.removeFirst();
            if (visited.add(node)) {
               WireTile wire = node.contact.tile;
               EnumFacing mount = node.contact.mount;
               boolean terminal = (wire.bareChannels(mount) & 1 << node.channel) != 0;

               for (EnumFacing along : EnumFacing.field_82609_l) {
                  if (along.func_176740_k() != mount.func_176740_k()) {
                     WireTile.Contact next = wire.connected(mount, node.channel, along);
                     if (next != null) {
                        pending.add(new WireTile.RouteNode(next, node.channel));
                     }

                     ItemTransfuserTile corner = wire.edgePort(mount, along);
                     if (!extract && corner != null && remaining.signum() > 0 && endpoints.add(corner)) {
                        remaining = remaining.subtract(corner.acceptWirePower(remaining, simulate));
                     }
                  }
               }

               BlockPos targetPos = wire.field_174879_c.func_177972_a(mount);
               if (!targetPos.equals(origin) && world.func_175667_e(targetPos)) {
                  TileEntity target = world.func_175625_s(targetPos);
                  if ((terminal || target instanceof ItemTransfuserTile) && target != null && !(target instanceof WireTile)) {
                     TileEntity key = (TileEntity)(target instanceof CapacitorTile ? ((CapacitorTile)target).leader() : target);
                     if (!endpoints.contains(key)) {
                        BigInteger moved = transact(target, mount.func_176734_d(), remaining, simulate, extract);
                        if (moved.signum() > 0) {
                           endpoints.add(key);
                           remaining = remaining.subtract(moved);
                        }
                     }
                  }
               }
            }
         }
      } finally {
         ROUTING.remove();
      }

      return requested.subtract(remaining);
   }

   boolean connectsItemPort(EnumFacing side, ItemTransfuserTile destination) {
      return this.connectsItemPort(side, destination.func_174877_v(), destination);
   }

   boolean connectsItemPort(EnumFacing side, BlockPos destination) {
      return this.connectsItemPort(side, destination, null);
   }

   private boolean connectsItemPort(EnumFacing side, BlockPos destination, ItemTransfuserTile intended) {
      ArrayDeque<WireTile.RouteNode> pending = new ArrayDeque<>();
      Set<WireTile.RouteNode> visited = new HashSet<>();

      for (int channels = this.bareChannels(side) | this.mask(side) & -2; channels != 0; channels &= channels - 1) {
         pending.add(new WireTile.RouteNode(new WireTile.Contact(this, side), Integer.numberOfTrailingZeros(channels)));
      }

      while (!pending.isEmpty()) {
         WireTile.RouteNode node = pending.removeFirst();
         if (visited.add(node)) {
            WireTile wire = node.contact.tile;
            EnumFacing mount = node.contact.mount;
            if (wire.field_174879_c.func_177972_a(mount).equals(destination)) {
               if (intended == null) {
                  return true;
               }

               TileEntity host = this.field_145850_b.func_175625_s(destination);
               if (host instanceof ItemTransfuserTile && ((ItemTransfuserTile)host).directPort(mount.func_176734_d()) == intended) {
                  return true;
               }
            }

            for (EnumFacing along : EnumFacing.field_82609_l) {
               ItemTransfuserTile corner = wire.edgePort(mount, along);
               if (corner != null && (intended == null ? corner.func_174877_v().equals(destination) : corner == intended)) {
                  return true;
               }

               WireTile.Contact next = wire.connected(mount, node.channel, along);
               if (next != null) {
                  pending.add(new WireTile.RouteNode(next, node.channel));
               }
            }
         }
      }

      return false;
   }

   void collectBankConnections(EnumFacing side, Set<CapacitorTile> banks, Set<WireTile.BankEndpoint> endpoints) {
      ArrayDeque<WireTile.RouteNode> pending = new ArrayDeque<>();
      Set<WireTile.RouteNode> visited = new HashSet<>();

      for (int channels = this.bareChannels(side); channels != 0; channels &= channels - 1) {
         pending.add(new WireTile.RouteNode(new WireTile.Contact(this, side), Integer.numberOfTrailingZeros(channels)));
      }

      while (!pending.isEmpty()) {
         WireTile.RouteNode node = pending.removeFirst();
         if (visited.add(node)) {
            WireTile wire = node.contact.tile;
            EnumFacing mount = node.contact.mount;

            for (EnumFacing along : EnumFacing.field_82609_l) {
               WireTile.Contact next = wire.connected(mount, node.channel, along);
               if (next != null) {
                  pending.add(new WireTile.RouteNode(next, node.channel));
               }

               ItemTransfuserTile corner = wire.edgePort(mount, along);
               if (corner != null) {
                  endpoints.add(new WireTile.BankEndpoint(corner, null));
               }
            }

            BlockPos end = wire.field_174879_c.func_177972_a(mount);
            if (this.field_145850_b.func_175667_e(end)) {
               TileEntity target = this.field_145850_b.func_175625_s(end);
               if (target instanceof ItemTransfuserTile) {
                  ItemTransfuserTile port = ((ItemTransfuserTile)target).directPort(mount.func_176734_d());
                  if (port != null) {
                     endpoints.add(new WireTile.BankEndpoint(port, null));
                  }
               }

               if ((wire.bareChannels(mount) & 1 << node.channel) != 0) {
                  if (target instanceof CapacitorTile) {
                     CapacitorTile bank = (CapacitorTile)target;
                     banks.add(bank.leader());
                  } else if (target != null && !(target instanceof WireTile) && !(target instanceof ItemTransfuserTile)) {
                     endpoints.add(new WireTile.BankEndpoint(target, mount.func_176734_d()));
                  }
               }
            }
         }
      }
   }

   private static BigInteger transact(TileEntity target, EnumFacing face, BigInteger amount, boolean simulate, boolean extract) {
      if (extract && target instanceof CapacitorTile) {
         return ((CapacitorTile)target).extractLocal(amount, simulate);
      } else if (target instanceof WideEnergyPort) {
         WideEnergyPort port = (WideEnergyPort)target;
         BigInteger moved = extract ? port.extractWide(face, amount, simulate) : port.receiveWide(face, amount, simulate);
         return moved.max(BigInteger.ZERO).min(amount);
      } else if (target instanceof LongEnergyPort) {
         LongEnergyPort port = (LongEnergyPort)target;
         long offer = amount.min(LONG_LIMIT).longValueExact();
         long moved = extract ? port.extractLong(face, offer, simulate) : port.receiveLong(face, offer, simulate);
         return BigInteger.valueOf(Math.max(0L, Math.min(offer, moved)));
      } else {
         IEnergyStorage port = (IEnergyStorage)target.getCapability(CapabilityEnergy.ENERGY, face);
         if (port != null && (extract ? port.canExtract() : port.canReceive())) {
            int offer = amount.min(INT_LIMIT).intValueExact();
            int moved = extract ? port.extractEnergy(offer, simulate) : port.receiveEnergy(offer, simulate);
            return BigInteger.valueOf(Math.max(0, Math.min(offer, moved)));
         } else {
            return BigInteger.ZERO;
         }
      }
   }

   public BigInteger receiveWide(EnumFacing side, BigInteger amount, boolean simulate) {
      return this.route(side, amount, simulate, false);
   }

   public BigInteger extractWide(EnumFacing side, BigInteger amount, boolean simulate) {
      return this.route(side, amount, simulate, true);
   }

   public long receiveLong(EnumFacing side, long amount, boolean simulate) {
      return this.receiveWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   public long extractLong(EnumFacing side, long amount, boolean simulate) {
      return this.extractWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   private boolean hasTerminal(EnumFacing side) {
      return side != null && this.has(side, 0);
   }

   public boolean hasCapability(Capability<?> capability, EnumFacing side) {
      return capability == CapabilityEnergy.ENERGY && this.hasTerminal(side) || super.hasCapability(capability, side);
   }

   public <T> T getCapability(Capability<T> capability, EnumFacing side) {
      return (T)(capability == CapabilityEnergy.ENERGY && this.hasTerminal(side)
         ? CapabilityEnergy.ENERGY.cast(this.forgePorts[side.func_176745_a()])
         : super.getCapability(capability, side));
   }

   static final class BankEndpoint {
      private final TileEntity tile;
      private final EnumFacing face;

      BankEndpoint(TileEntity tile, EnumFacing face) {
         this.tile = tile;
         this.face = face;
      }

      BigInteger move(BigInteger amount, boolean simulate, boolean extract) {
         if (this.tile instanceof ItemTransfuserTile) {
            return extract ? BigInteger.ZERO : ((ItemTransfuserTile)this.tile).acceptWirePower(amount, simulate);
         } else {
            return WireTile.transact(this.tile, this.face, amount, simulate, extract);
         }
      }

      boolean bidirectional() {
         if (this.face == null) {
            return false;
         } else {
            IEnergyStorage legacy = (IEnergyStorage)this.tile.getCapability(CapabilityEnergy.ENERGY, this.face);
            return legacy != null && legacy.canExtract() && legacy.canReceive();
         }
      }

      @Override
      public int hashCode() {
         return 31 * System.identityHashCode(this.tile) + (this.face == null ? 0 : this.face.func_176745_a() + 1);
      }

      @Override
      public boolean equals(Object other) {
         if (!(other instanceof WireTile.BankEndpoint)) {
            return false;
         } else {
            WireTile.BankEndpoint endpoint = (WireTile.BankEndpoint)other;
            return this.tile == endpoint.tile && this.face == endpoint.face;
         }
      }
   }

   static final class Contact {
      final WireTile tile;
      final EnumFacing mount;

      Contact(WireTile tile, EnumFacing mount) {
         this.tile = tile;
         this.mount = mount;
      }

      private boolean carries(int channel) {
         return channel > 0 && this.tile.has(this.mount, channel) || (this.tile.bareChannels(this.mount) & 1 << channel) != 0;
      }

      int strand(int channel) {
         return (this.tile.bareChannels(this.mount) & 1 << channel) != 0 ? 0 : channel;
      }
   }

   private final class ForgePort implements IEnergyStorage {
      private final EnumFacing side;

      private ForgePort(EnumFacing side) {
         this.side = side;
      }

      public int receiveEnergy(int amount, boolean simulate) {
         return (int)WireTile.this.receiveLong(this.side, amount, simulate);
      }

      public int extractEnergy(int amount, boolean simulate) {
         return (int)WireTile.this.extractLong(this.side, amount, simulate);
      }

      public int getEnergyStored() {
         return 0;
      }

      public int getMaxEnergyStored() {
         return Integer.MAX_VALUE;
      }

      public boolean canExtract() {
         return WireTile.this.hasTerminal(this.side);
      }

      public boolean canReceive() {
         return WireTile.this.hasTerminal(this.side);
      }
   }

   private static final class RouteNode {
      private final WireTile.Contact contact;
      private final int channel;

      private RouteNode(WireTile.Contact contact, int channel) {
         this.contact = contact;
         this.channel = channel;
      }

      @Override
      public boolean equals(Object other) {
         if (!(other instanceof WireTile.RouteNode)) {
            return false;
         } else {
            WireTile.RouteNode node = (WireTile.RouteNode)other;
            return this.contact.tile == node.contact.tile && this.contact.mount == node.contact.mount && this.channel == node.channel;
         }
      }

      @Override
      public int hashCode() {
         return (System.identityHashCode(this.contact.tile) * 31 + this.contact.mount.func_176745_a()) * 31 + this.channel;
      }
   }
}
