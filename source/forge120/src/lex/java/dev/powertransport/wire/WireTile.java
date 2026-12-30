package dev.powertransport.wire;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.LazyOptional;


import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;

import dev.powertransport.api.LongEnergyPort;
import dev.powertransport.api.WideEnergyPort;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class WireTile extends BlockEntity implements WideEnergyPort {
   static final int CHANNELS = 17;
   private static final int CHANNEL_MASK = 131071;
   private static final ThreadLocal<Boolean> ROUTING = new ThreadLocal<>();
   private static final BigInteger LONG_LIMIT = BigInteger.valueOf(Long.MAX_VALUE);
   private static final BigInteger INT_LIMIT = BigInteger.valueOf(2147483647L);
   private final int[] faces = new int[6];
   private final int[] terminalDyes = new int[6];
   private final IEnergyStorage[] forgePorts = new IEnergyStorage[6];

   public WireTile(BlockPos pos,BlockState state) {
      super(SuperconductingWire.WIRE.get(),pos,state);
      for (Direction face : Direction.values()) {
         this.forgePorts[face.get3DDataValue()] = new WireTile.ForgePort(face);
      }
   }

   int mask(Direction face) {
      return this.faces[face.get3DDataValue()];
   }

   boolean has(Direction face, int channel) {
      return (this.mask(face) & 1 << channel) != 0;
   }

   Direction closestFace(float x, float y, float z) {
      float[] depth = new float[]{y, 1.0F - y, z, 1.0F - z, x, 1.0F - x};
      Direction closest = null;
      float distance = Float.POSITIVE_INFINITY;

      for (Direction face : Direction.values()) {
         if (this.mask(face) != 0 && depth[face.get3DDataValue()] < distance) {
            distance = depth[face.get3DDataValue()];
            closest = face;
         }
      }

      return closest;
   }

   void add(Direction face, int channel) {
      this.faces[face.get3DDataValue()] |= 1 << channel;
      this.sync();
   }

   int removeFace(Direction face) {
      int old = this.mask(face);
      this.faces[face.get3DDataValue()] = 0;
      this.terminalDyes[face.get3DDataValue()] = 0;
      this.sync();
      return old;
   }

   boolean remove(Direction face, int strand) {
      if (!this.has(face, strand)) {
         return false;
      } else {
         this.faces[face.get3DDataValue()] &= ~(1 << strand);
         if (strand == 0) {
            this.terminalDyes[face.get3DDataValue()] = 0;
         }

         this.sync();
         return true;
      }
   }

   void toggleTerminalDye(Direction face, int channel) {
      int index = face.get3DDataValue();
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
      clearPorts();
      this.setChanged();
      BlockState state = this.level.getBlockState(this.worldPosition);
      this.level.sendBlockUpdated(this.worldPosition, state, state, 3);
   }

   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
      super.saveAdditional(tag);
      tag.putIntArray("channels", this.faces);
      tag.putIntArray("terminalDyes", this.terminalDyes);
      return tag;
   }

   public void load(CompoundTag tag) {
      super.load(tag);
      int[] saved = tag.getIntArray("channels");
      int[] savedDyes = tag.getIntArray("terminalDyes");

      for (int i = 0; i < this.faces.length; i++) {
         this.faces[i] = i < saved.length ? saved[i] & 131071 : 0;
      }

      for (int i = 0; i < this.terminalDyes.length; i++) {
         int dye = i < savedDyes.length ? savedDyes[i] : 0;
         this.terminalDyes[i] = dye > 0 && dye < 17 ? dye : 0;
      }
   }

   public CompoundTag getUpdateTag() {
      return this.writeData(new CompoundTag());
   }

   public ClientboundBlockEntityDataPacket getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket packet) {
      this.handleUpdateTag(packet.getTag());
   }

   private WireTile at(BlockPos position) {
      if (!this.level.hasChunkAt(position)) {
         return null;
      } else {
         BlockEntity tile = this.level.getBlockEntity(position);
         return tile instanceof WireTile ? (WireTile)tile : null;
      }
   }

   WireTile.Contact adjacent(Direction mount, Direction along, int shape) {
      if (along.getAxis() == mount.getAxis()) {
         return null;
      } else if (shape == 1) {
         return new WireTile.Contact(this, along);
      } else {
         BlockPos next = this.worldPosition.relative(along);
         Direction nextMount = mount;
         if (shape == 2) {
            if (!this.level.hasChunkAt(next) || this.level.getBlockState(next).isFaceSturdy(this.level,next,along.getOpposite())) {
               return null;
            }

            next = next.relative(mount);
            nextMount = along.getOpposite();
         }

         WireTile tile = this.at(next);
         return tile == null ? null : new WireTile.Contact(tile, nextMount);
      }
   }

   int bareChannels(Direction mount) {
      if (!this.has(mount, 0)) {
         return 0;
      } else {
         int explicit = this.terminalDyes[mount.get3DDataValue()];
         if (explicit != 0) {
            return 1 << explicit;
         } else {
            int dyes = this.mask(mount) & -2;
            if (dyes != 0) {
               return dyes;
            } else {
               for (Direction along : Direction.values()) {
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

   boolean hasConnectedArm(Direction mount, int strand, Direction along) {
      for (int channels = strand == 0 ? this.bareChannels(mount) : 1 << strand; channels != 0; channels &= channels - 1) {
         int channel = Integer.numberOfTrailingZeros(channels);
         if (this.connected(mount, channel, along) != null) {
            return true;
         }
      }

      return false;
   }

   ItemTransfuserTile cornerPort(Direction mount, Direction along) {
      if (along.getAxis() == mount.getAxis()) {
         return null;
      } else {
         BlockPos gap = this.worldPosition.relative(along);
         BlockPos end = gap.relative(mount);
         if (this.level.hasChunkAt(gap) && this.level.hasChunkAt(end) && !this.level.getBlockState(gap).isFaceSturdy(this.level,gap,along.getOpposite())) {
            BlockEntity tile = this.level.getBlockEntity(end);
            return !(tile instanceof ItemTransfuserTile) ? null : ((ItemTransfuserTile)tile).port(along.getOpposite());
         } else {
            return null;
         }
      }
   }

   ItemTransfuserTile planePort(Direction mount, Direction along) {
      if (along.getAxis() == mount.getAxis()) {
         return null;
      } else {
         BlockPos end = this.worldPosition.relative(along);
         if (!this.level.hasChunkAt(end)) {
            return null;
         } else {
            BlockEntity tile = this.level.getBlockEntity(end);
            return tile instanceof ItemTransfuserTile ? ((ItemTransfuserTile)tile).port(mount) : null;
         }
      }
   }

   private ItemTransfuserTile edgePort(Direction mount, Direction along) {
      ItemTransfuserTile planar = this.planePort(mount, along);
      return planar != null ? planar : this.cornerPort(mount, along);
   }

   private WireTile.Contact firstEdge(Direction mount, int channel, Direction along) {
      for (int shape = 0; shape < 3; shape++) {
         WireTile.Contact neighbor = this.adjacent(mount, along, shape);
         if (neighbor != null && neighbor.carries(channel) && this.allowsBranch(mount, channel, along, neighbor)) {
            return neighbor;
         }
      }

      return null;
   }

   private boolean allowsBranch(Direction mount, int channel, Direction along, WireTile.Contact neighbor) {
      int bare = this.bareChannels(mount);
      if ((bare & 1 << channel) != 0 && Integer.bitCount(bare) > 1 && !this.has(mount, channel)) {
         if (!neighbor.tile.has(neighbor.mount, channel)) {
            return false;
         } else {
            for (int shape = 0; shape < 3; shape++) {
               for (Direction candidate : Direction.values()) {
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

   WireTile.Contact connected(Direction mount, int channel, Direction along) {
      WireTile.Contact next = this.firstEdge(mount, channel, along);
      if (next == null) {
         return null;
      } else {
         Direction reverse = next.mount == mount ? along.getOpposite() : (next.tile == this ? mount : mount.getOpposite());
         WireTile.Contact back = next.tile.firstEdge(next.mount, channel, reverse);
         return back != null && back.tile == this && back.mount == mount ? next : null;
      }
   }

   int outsideCornerStrand(Direction mount, int strand, Direction along) {
      int channel = strand == 0 ? Integer.numberOfTrailingZeros(this.bareChannels(mount)) : strand;
      if (channel >= 17) {
         return -1;
      } else {
         WireTile.Contact next = this.connected(mount, channel, along);
         return next != null && next.mount != mount && next.tile != this ? next.strand(channel) : -1;
      }
   }

   private BigInteger route(Direction side, BigInteger amount, boolean simulate, boolean extract) {
      return side != null && this.level != null && !this.level.isClientSide
         ? this.route(side, this.worldPosition.relative(side), this.bareChannels(side), amount, simulate, extract)
         : BigInteger.ZERO;
   }

   BigInteger pullItemPortPower(Direction mount, BlockPos requester, BigInteger amount) {
      return this.route(mount, requester, this.bareChannels(mount) | this.mask(mount) & -2, amount, false, true);
   }

   private BigInteger route(Direction side, BlockPos origin, int channels, BigInteger amount, boolean simulate, boolean extract) {
      if (side != null && this.level != null && !this.level.isClientSide && amount.signum() > 0 && ROUTING.get() == null) {
         ArrayDeque<WireTile.RouteNode> pending = new ArrayDeque<>();
         if (this.at(origin) != null) {
            return BigInteger.ZERO;
         } else {
            seed(pending, new WireTile.Contact(this, side), channels);
            return route(this.level, pending, origin, Collections.emptySet(), amount, simulate, extract);
         }
      } else {
         return BigInteger.ZERO;
      }
   }

   static BigInteger pullBeyondBank(
      Level world, BlockPos requester, Set<CapacitorTile> visitedBanks, List<WireTile.Contact> entries, BigInteger amount, boolean simulate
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
      Level world, ArrayDeque<WireTile.RouteNode> pending, BlockPos origin, Set<CapacitorTile> excluded, BigInteger amount, boolean simulate, boolean extract
   ) {
      Set<WireTile.RouteNode> visited = new HashSet<>();
      Set<BlockEntity> endpoints = new HashSet<>(excluded);
      BigInteger remaining = amount.min(MAX_TRANSFER);
      BigInteger requested = remaining;
      ROUTING.set(true);

      try {
         while (remaining.signum() > 0 && !pending.isEmpty()) {
            WireTile.RouteNode node = pending.removeFirst();
            if (visited.add(node)) {
               WireTile wire = node.contact.tile;
               Direction mount = node.contact.mount;
               boolean terminal = (wire.bareChannels(mount) & 1 << node.channel) != 0;

               for (Direction along : Direction.values()) {
                  if (along.getAxis() != mount.getAxis()) {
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

               BlockPos targetPos = wire.worldPosition.relative(mount);
               if (!targetPos.equals(origin) && world.hasChunkAt(targetPos)) {
                  BlockEntity target = world.getBlockEntity(targetPos);
                  if ((terminal || target instanceof ItemTransfuserTile) && target != null && !(target instanceof WireTile)) {
                     BlockEntity key = (BlockEntity)(target instanceof CapacitorTile ? ((CapacitorTile)target).leader() : target);
                     if (!endpoints.contains(key)) {
                        BigInteger moved = transact(target, mount.getOpposite(), remaining, simulate, extract);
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

   boolean connectsItemPort(Direction side, ItemTransfuserTile destination) {
      return this.connectsItemPort(side, destination.getBlockPos(), destination);
   }

   boolean connectsItemPort(Direction side, BlockPos destination) {
      return this.connectsItemPort(side, destination, null);
   }

   private boolean connectsItemPort(Direction side, BlockPos destination, ItemTransfuserTile intended) {
      ArrayDeque<WireTile.RouteNode> pending = new ArrayDeque<>();
      Set<WireTile.RouteNode> visited = new HashSet<>();

      for (int channels = this.bareChannels(side) | this.mask(side) & -2; channels != 0; channels &= channels - 1) {
         pending.add(new WireTile.RouteNode(new WireTile.Contact(this, side), Integer.numberOfTrailingZeros(channels)));
      }

      while (!pending.isEmpty()) {
         WireTile.RouteNode node = pending.removeFirst();
         if (visited.add(node)) {
            WireTile wire = node.contact.tile;
            Direction mount = node.contact.mount;
            if (wire.worldPosition.relative(mount).equals(destination)) {
               if (intended == null) {
                  return true;
               }

               BlockEntity host = this.level.getBlockEntity(destination);
               if (host instanceof ItemTransfuserTile && ((ItemTransfuserTile)host).directPort(mount.getOpposite()) == intended) {
                  return true;
               }
            }

            for (Direction along : Direction.values()) {
               ItemTransfuserTile corner = wire.edgePort(mount, along);
               if (corner != null && (intended == null ? corner.getBlockPos().equals(destination) : corner == intended)) {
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

   void collectBankConnections(Direction side, Set<CapacitorTile> banks, Set<WireTile.BankEndpoint> endpoints) {
      ArrayDeque<WireTile.RouteNode> pending = new ArrayDeque<>();
      Set<WireTile.RouteNode> visited = new HashSet<>();

      for (int channels = this.bareChannels(side); channels != 0; channels &= channels - 1) {
         pending.add(new WireTile.RouteNode(new WireTile.Contact(this, side), Integer.numberOfTrailingZeros(channels)));
      }

      while (!pending.isEmpty()) {
         WireTile.RouteNode node = pending.removeFirst();
         if (visited.add(node)) {
            WireTile wire = node.contact.tile;
            Direction mount = node.contact.mount;

            for (Direction along : Direction.values()) {
               WireTile.Contact next = wire.connected(mount, node.channel, along);
               if (next != null) {
                  pending.add(new WireTile.RouteNode(next, node.channel));
               }

               ItemTransfuserTile corner = wire.edgePort(mount, along);
               if (corner != null) {
                  endpoints.add(new WireTile.BankEndpoint(corner, null));
               }
            }

            BlockPos end = wire.worldPosition.relative(mount);
            if (this.level.hasChunkAt(end)) {
               BlockEntity target = this.level.getBlockEntity(end);
               if (target instanceof ItemTransfuserTile) {
                  ItemTransfuserTile port = ((ItemTransfuserTile)target).directPort(mount.getOpposite());
                  if (port != null) {
                     endpoints.add(new WireTile.BankEndpoint(port, null));
                  }
               }

               if ((wire.bareChannels(mount) & 1 << node.channel) != 0) {
                  if (target instanceof CapacitorTile) {
                     CapacitorTile bank = (CapacitorTile)target;
                     banks.add(bank.leader());
                  } else if (target != null && !(target instanceof WireTile) && !(target instanceof ItemTransfuserTile)) {
                     endpoints.add(new WireTile.BankEndpoint(target, mount.getOpposite()));
                  }
               }
            }
         }
      }
   }

   private static BigInteger transact(BlockEntity target, Direction face, BigInteger amount, boolean simulate, boolean extract) {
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
         IEnergyStorage port = (IEnergyStorage)target.getCapability(ForgeCapabilities.ENERGY, face).orElse(null);
         if (port != null && (extract ? port.canExtract() : port.canReceive())) {
            int offer = amount.min(INT_LIMIT).intValueExact();
            int moved = extract ? port.extractEnergy(offer, simulate) : port.receiveEnergy(offer, simulate);
            return BigInteger.valueOf(Math.max(0, Math.min(offer, moved)));
         } else {
            return BigInteger.ZERO;
         }
      }
   }

   public BigInteger receiveWide(Direction side, BigInteger amount, boolean simulate) {
      return this.route(side, amount, simulate, false);
   }

   public BigInteger extractWide(Direction side, BigInteger amount, boolean simulate) {
      return this.route(side, amount, simulate, true);
   }

   public long receiveLong(Direction side, long amount, boolean simulate) {
      return this.receiveWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   public long extractLong(Direction side, long amount, boolean simulate) {
      return this.extractWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   private boolean hasTerminal(Direction side) {
      return side != null && this.has(side, 0);
   }

   private final java.util.Map<Object,LazyOptional<?>> ports=new java.util.IdentityHashMap<>();
   @Override public void invalidateCaps(){super.invalidateCaps();clearPorts();}
   private void clearPorts(){ports.values().forEach(LazyOptional::invalidate);ports.clear();}
   private <T> LazyOptional<T> portOf(Object obj){return ports.computeIfAbsent(obj,k->LazyOptional.of(()->k)).cast();}
   @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side){
      if(cap==ForgeCapabilities.ENERGY && side!=null && hasTerminal(side)) return portOf(forgePorts[side.ordinal()]);
      return super.getCapability(cap,side);
   }

   static final class BankEndpoint {
      private final BlockEntity tile;
      private final Direction face;

      BankEndpoint(BlockEntity tile, Direction face) {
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
            IEnergyStorage legacy = (IEnergyStorage)this.tile.getCapability(ForgeCapabilities.ENERGY, this.face).orElse(null);
            return legacy != null && legacy.canExtract() && legacy.canReceive();
         }
      }

      @Override
      public int hashCode() {
         return 31 * System.identityHashCode(this.tile) + (this.face == null ? 0 : this.face.get3DDataValue() + 1);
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
      final Direction mount;

      Contact(WireTile tile, Direction mount) {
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
      private final Direction side;

      private ForgePort(Direction side) {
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
         return (System.identityHashCode(this.contact.tile) * 31 + this.contact.mount.get3DDataValue()) * 31 + this.channel;
      }
   }
}
