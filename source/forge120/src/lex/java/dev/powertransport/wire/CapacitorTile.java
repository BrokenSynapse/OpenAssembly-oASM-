package dev.powertransport.wire;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.LazyOptional;


import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;

import dev.powertransport.api.WideEnergyPort;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

public final class CapacitorTile extends BlockEntity implements WideEnergyPort {
   private static final BigInteger INT_MAX = BigInteger.valueOf(2147483647L);
   private static final BigInteger[] BLOCK_CAPACITY = new BigInteger[]{
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(9)),
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(12)),
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(15)),
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(18)),
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(21))
   };
   private static final Map<Level, Set<CapacitorTile>> GAUGES = new WeakHashMap<>();
   private static final Comparator<CapacitorTile> POSITION_ORDER = Comparator.<CapacitorTile>comparingInt(tile -> tile.worldPosition.getY())
      .thenComparingInt(tile -> tile.worldPosition.getX())
      .thenComparingInt(tile -> tile.worldPosition.getZ());
   private static final Comparator<CapacitorTile> PLACEMENT_ORDER = Comparator.<CapacitorTile>comparingLong(tile -> tile.placedAt)
      .thenComparing(POSITION_ORDER);
   private final IEnergyStorage[] forge = new IEnergyStorage[6];
   private BigInteger charge = BigInteger.ZERO;
   private int tier;
   private long placedAt;
   private Direction front = Direction.NORTH;
   private Direction stripDirection;
   private CapacitorTile.Group group;
   private long servicedAt = Long.MIN_VALUE;
   int gaugeFace = -1;
   int gaugeIndex;
   int gaugeHeight;
   int gaugeDirection = Direction.UP.get3DDataValue();
   double gaugeFill;
   List<CapacitorTile.GaugePart> gaugeParts = Collections.emptyList();

   public CapacitorTile(BlockPos pos, BlockState state){
      super(SuperconductingWire.BANK.get(),pos,state);
      this.tier=((CapacitorBlock)state.getBlock()).tier;
      for (Direction face : Direction.values()) {
         this.forge[face.get3DDataValue()] = new CapacitorTile.ForgePort(face);
      }
   }

   static BigInteger perBlock(int tier) {
      return BLOCK_CAPACITY[tier];
   }

   int tier() {
      return this.tier;
   }

   BigInteger localCharge() {
      return this.charge;
   }

   BigInteger stored() {
      return this.group().stored;
   }

   BigInteger capacity() {
      return this.group().capacity();
   }

   void refreshGauge() {
      this.group().publishGauge(true);
   }

   CapacitorTile leader() {
      return this.group().members.get(0);
   }

   void restoreCharge(BigInteger amount) {
      this.charge = amount.max(BigInteger.ZERO).min(perBlock(this.tier));
      this.invalidateGroup();
      this.setChanged();
   }

   void recordPlacement(Direction look) {
      long order = this.level.getGameTime() * 1024L;
      this.placedAt = Long.MAX_VALUE;
      this.invalidateGroup();

      for (CapacitorTile tile : this.group().members) {
         if (tile != this) {
            order = Math.max(order, tile.placedAt + 1L);
         }
      }

      this.placedAt = order;
      this.front = look;
      this.invalidateGroup();
      this.setChanged();
   }

   private CapacitorTile member(BlockPos position) {
      if (this.level != null && this.level.hasChunkAt(position)) {
         BlockEntity tile = this.level.getBlockEntity(position);
         return tile instanceof CapacitorTile && !tile.isRemoved() && ((CapacitorTile)tile).tier == this.tier ? (CapacitorTile)tile : null;
      } else {
         return null;
      }
   }

   void invalidateGroup() {
      if (this.group != null) {
         this.group.valid = false;
      }

      this.group = null;
   }

   public void onLoad() {
      super.onLoad();
      if (!this.level.isClientSide) {
         this.invalidateGroup();

         for (Direction face : Direction.values()) {
            if (this.level.hasChunkAt(this.worldPosition.relative(face))) {
               BlockEntity neighbor = this.level.getBlockEntity(this.worldPosition.relative(face));
               if (neighbor instanceof CapacitorTile) {
                  ((CapacitorTile)neighbor).invalidateGroup();
               }
            }
         }
      }
   }

   public void setRemoved() {
      this.invalidateGroup();
      super.setRemoved();
   }

   public void onChunkUnloaded() {
      this.invalidateGroup();
      super.onChunkUnloaded();
   }

   private CapacitorTile.Group group() {
      if (this.group != null && this.group.valid) {
         return this.group;
      } else {
         List<CapacitorTile> members = new ArrayList<>();
         Set<CapacitorTile> seen = new HashSet<>();
         ArrayDeque<CapacitorTile> todo = new ArrayDeque<>();
         todo.add(this);
         seen.add(this);

         while (!todo.isEmpty()) {
            CapacitorTile current = todo.removeFirst();
            members.add(current);

            for (Direction face : Direction.values()) {
               CapacitorTile next = this.member(current.worldPosition.relative(face));
               if (next != null && seen.add(next)) {
                  todo.addLast(next);
               }
            }
         }

         members.sort(POSITION_ORDER);
         CapacitorTile.Group rebuilt = new CapacitorTile.Group(members);

         for (CapacitorTile member : members) {
            if (member.group != null) {
               member.group.valid = false;
            }

            member.group = rebuilt;
         }

         return rebuilt;
      }
   }

   public long receiveLong(Direction side, long amount, boolean simulate) {
      return amount <= 0L ? 0L : this.receiveWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   public long extractLong(Direction side, long amount, boolean simulate) {
      return amount <= 0L ? 0L : this.extractWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   BigInteger extractLocal(BigInteger amount, boolean simulate) {
      if (this.level != null && !this.level.isClientSide && amount.signum() > 0) {
         CapacitorTile.Group bank = this.group();
         return bank.change(amount.min(MAX_TRANSFER), simulate, true);
      } else {
         return BigInteger.ZERO;
      }
   }

   public BigInteger receiveWide(Direction side, BigInteger amount, boolean simulate) {
      if (this.level != null && !this.level.isClientSide && amount.signum() > 0) {
         CapacitorTile.Group bank = this.group();
         return bank.change(amount.min(MAX_TRANSFER), simulate, false);
      } else {
         return BigInteger.ZERO;
      }
   }

   public BigInteger extractWide(Direction side, BigInteger amount, boolean simulate) {
      if (this.level != null && !this.level.isClientSide && amount.signum() > 0) {
         CapacitorTile.Group bank = this.group();
         BigInteger requested = amount.min(MAX_TRANSFER);
         BigInteger drawn = bank.change(requested, simulate, true);
         BigInteger remaining = requested.subtract(drawn);
         if (remaining.signum() == 0) {
            return drawn;
         } else {
            BlockPos requester = side == null ? this.worldPosition : this.worldPosition.relative(side);
            List<WireTile.Contact> entries = new ArrayList<>();
            List<CapacitorTile> closest = new ArrayList<>(bank.members);
            closest.sort(Comparator.comparingDouble(tilex -> tilex.worldPosition.distSqr(this.worldPosition)));
            ArrayDeque<CapacitorTile> pending = new ArrayDeque<>(closest);
            Set<CapacitorTile> visited = new HashSet<>();
            visited.add(bank.members.get(0));

            while (!pending.isEmpty()) {
               CapacitorTile member = pending.removeFirst();

               for (Direction face : Direction.values()) {
                  BlockPos next = member.worldPosition.relative(face);
                  if (!next.equals(requester) && this.level.hasChunkAt(next)) {
                     BlockEntity tile = this.level.getBlockEntity(next);
                     if (tile instanceof WireTile) {
                        entries.add(new WireTile.Contact((WireTile)tile, face.getOpposite()));
                     } else if (tile instanceof CapacitorTile) {
                        CapacitorTile.Group adjacent = ((CapacitorTile)tile).group();
                        if (visited.add(adjacent.members.get(0))) {
                           remaining = remaining.subtract(adjacent.change(remaining, simulate, true));
                           if (remaining.signum() == 0) {
                              return requested;
                           }

                           pending.addAll(adjacent.members);
                        }
                     }
                  }
               }
            }

            return requested.subtract(remaining).add(WireTile.pullBeyondBank(this.level, requester, visited, entries, remaining, simulate));
         }
      } else {
         return BigInteger.ZERO;
      }
   }

   public void tick() {
      if (!this.level.isClientSide) {
         CapacitorTile.Group bank = this.group();
         if (bank.members.get(0) == this) {
            this.serviceWires(this.level.getGameTime());
            this.queueGauge();
         }
      }
   }

   private void queueGauge() {
      GAUGES.computeIfAbsent(this.level, ignored -> new LinkedHashSet<>()).add(this);
   }

   static void flushGauges(Level world) {
      Set<CapacitorTile> pending = GAUGES.remove(world);
      if (pending != null) {
         Set<CapacitorTile.Group> groups = new HashSet<>();

         for (CapacitorTile tile : pending) {
            if (!tile.isRemoved() && world.hasChunkAt(tile.worldPosition) && world.getBlockEntity(tile.worldPosition) == tile) {
               CapacitorTile.Group bank = tile.group();
               if (groups.add(bank)) {
                  bank.publishGauge(false);
               }
            }
         }
      }
   }

   private void serviceWires(long tick) {
      if (this.servicedAt != tick) {
         Set<CapacitorTile> banks = new LinkedHashSet<>();
         Set<WireTile.BankEndpoint> endpoints = new LinkedHashSet<>();
         ArrayDeque<CapacitorTile> pending = new ArrayDeque<>();
         banks.add(this);
         pending.add(this);

         while (!pending.isEmpty()) {
            CapacitorTile leader = pending.removeFirst();
            Set<CapacitorTile> neighbors = new LinkedHashSet<>();

            for (CapacitorTile tile : leader.group().members) {
               for (Direction face : Direction.values()) {
                  if (this.level.hasChunkAt(tile.worldPosition.relative(face))) {
                     BlockEntity adjacent = this.level.getBlockEntity(tile.worldPosition.relative(face));
                     if (adjacent instanceof WireTile) {
                        ((WireTile)adjacent).collectBankConnections(face.getOpposite(), neighbors, endpoints);
                     } else if (adjacent instanceof CapacitorTile) {
                        neighbors.add(((CapacitorTile)adjacent).leader());
                     } else if (adjacent != null && !(adjacent instanceof ItemTransfuserTile)) {
                        endpoints.add(new WireTile.BankEndpoint(adjacent, face.getOpposite()));
                     }
                  }
               }
            }

            for (CapacitorTile neighbor : neighbors) {
               if (banks.add(neighbor)) {
                  pending.add(neighbor);
               }
            }
         }

         if (!banks.stream().anyMatch(bankx -> bankx.servicedAt == tick)) {
            List<CapacitorTile.Group> groups = new ArrayList<>();
            BigInteger total = BigInteger.ZERO;
            BigInteger capacity = BigInteger.ZERO;

            for (CapacitorTile leader : banks) {
               leader.servicedAt = tick;
               CapacitorTile.Group bank = leader.group();
               groups.add(bank);
               total = total.add(bank.stored);
               capacity = capacity.add(bank.capacity());
            }

            for (WireTile.BankEndpoint endpoint : endpoints) {
               BigInteger room = capacity.subtract(total).min(MAX_TRANSFER);
               if (room.signum() <= 0) {
                  break;
               }

               if (!endpoint.bidirectional() && endpoint.move(room, true, false).signum() == 0) {
                  BigInteger incoming = endpoint.move(room, false, true);

                  for (CapacitorTile.Group bank : groups) {
                     BigInteger accepted = bank.change(incoming, false, false);
                     total = total.add(accepted);
                     incoming = incoming.subtract(accepted);
                     if (incoming.signum() == 0) {
                        break;
                     }
                  }
               }
            }

            for (WireTile.BankEndpoint endpoint : endpoints) {
               if (total.signum() == 0) {
                  break;
               }

               BigInteger available = total.min(MAX_TRANSFER);
               if (!endpoint.bidirectional() && endpoint.move(available, true, true).signum() <= 0) {
                  BigInteger demand = endpoint.move(available, true, false);
                  if (demand.signum() != 0) {
                     BigInteger sent = endpoint.move(demand, false, false).min(demand);
                     total = total.subtract(sent);

                     for (CapacitorTile.Group bankx : groups) {
                        sent = sent.subtract(bankx.change(sent, false, true));
                        if (sent.signum() == 0) {
                           break;
                        }
                     }
                  }
               }
            }

            balance(groups, total, capacity);
         }
      }
   }

   private static void balance(List<CapacitorTile.Group> groups, BigInteger total, BigInteger capacity) {
      BigInteger allocated = BigInteger.ZERO;
      BigInteger prefix = BigInteger.ZERO;

      for (CapacitorTile.Group bank : groups) {
         prefix = prefix.add(bank.capacity());
         BigInteger next = total.multiply(prefix).divide(capacity);
         BigInteger delta = next.subtract(allocated).subtract(bank.stored);
         if (delta.signum() != 0) {
            bank.change(delta.abs(), false, delta.signum() < 0);
         }

         allocated = next;
      }
   }

   private final java.util.Map<Object,LazyOptional<?>> ports=new java.util.IdentityHashMap<>();
   @Override public void invalidateCaps(){super.invalidateCaps();clearPorts();}
   private void clearPorts(){ports.values().forEach(LazyOptional::invalidate);ports.clear();}
   private <T> LazyOptional<T> portOf(Object obj){return ports.computeIfAbsent(obj,k->LazyOptional.of(()->k)).cast();}
   @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side){
      if(cap==ForgeCapabilities.ENERGY) return portOf(forge[side==null?0:side.ordinal()]);
      return super.getCapability(cap,side);
   }

   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
      super.saveAdditional(tag);
      tag.putByteArray("ChargeWords", this.charge.toByteArray());
      tag.putByte("Tier", (byte)this.tier);
      tag.putLong("PlacedAt", this.placedAt);
      tag.putByte("Front", (byte)this.front.get3DDataValue());
      if (this.stripDirection != null) {
         tag.putByte("StripDirection", (byte)this.stripDirection.get3DDataValue());
      }

      return tag;
   }

   public void load(CompoundTag tag) {
      super.load(tag);
      this.tier = Math.max(0, Math.min(4, tag.getByte("Tier")));
      byte[] words = tag.getByteArray("ChargeWords");
      this.charge = (words.length == 0 ? BigInteger.valueOf(tag.getLong("Charge")) : new BigInteger(words)).max(BigInteger.ZERO).min(perBlock(this.tier));
      this.placedAt = tag.getLong("PlacedAt");
      this.front = tag.contains("Front") ? Direction.from3DDataValue(tag.getByte("Front")) : Direction.NORTH;
      this.stripDirection = tag.contains("StripDirection") ? Direction.from3DDataValue(tag.getByte("StripDirection")) : null;
      this.invalidateGroup();
   }

   public CompoundTag getUpdateTag() {
      CompoundTag tag = super.getUpdateTag();
      tag.putByte("Tier", (byte)this.tier);
      tag.putInt("GaugeFace", this.gaugeFace);
      tag.putInt("GaugeIndex", this.gaugeIndex);
      tag.putInt("GaugeHeight", this.gaugeHeight);
      tag.putInt("GaugeDirection", this.gaugeDirection);
      tag.putDouble("GaugeFill", this.gaugeFill);
      ListTag parts = new ListTag();

      for (CapacitorTile.GaugePart part : this.gaugeParts) {
         CompoundTag entry = new CompoundTag();
         entry.putByte("Face", (byte)part.face.get3DDataValue());
         entry.putByte("Direction", (byte)part.direction.get3DDataValue());
         entry.putDouble("From", part.from);
         entry.putDouble("To", part.to);
         entry.putDouble("Fill", part.fill);
         parts.add(entry);
      }

      tag.put("GaugeParts", parts);
      return tag;
   }

   public void handleUpdateTag(CompoundTag tag) {
      super.handleUpdateTag(tag);
      this.gaugeFace = tag.getInt("GaugeFace");
      this.gaugeIndex = tag.getInt("GaugeIndex");
      this.gaugeHeight = tag.getInt("GaugeHeight");
      this.gaugeDirection = tag.getInt("GaugeDirection");
      this.gaugeFill = tag.getDouble("GaugeFill");
      ListTag parts = tag.getList("GaugeParts", 10);
      this.gaugeParts = new ArrayList<>();

      for (int i = 0; i < parts.size(); i++) {
         CompoundTag entry = parts.getCompound(i);
         this.gaugeParts
            .add(
               new CapacitorTile.GaugePart(
                  Direction.from3DDataValue(entry.getByte("Face")),
                  Direction.from3DDataValue(entry.getByte("Direction")),
                  entry.getDouble("From"),
                  entry.getDouble("To"),
                  entry.getDouble("Fill")
               )
            );
      }
   }

   public ClientboundBlockEntityDataPacket getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket packet) {
      this.handleUpdateTag(packet.getTag());
   }

   private void gauge(int face, int index, int height, int direction, double fill, List<CapacitorTile.GaugePart> parts, boolean resend) {
      if (resend
         || this.gaugeFace != face
         || this.gaugeIndex != index
         || this.gaugeHeight != height
         || this.gaugeDirection != direction
         || this.gaugeFill != fill
         || !this.gaugeParts.equals(parts)) {
         this.gaugeFace = face;
         this.gaugeIndex = index;
         this.gaugeHeight = height;
         this.gaugeDirection = direction;
         this.gaugeFill = fill;
         this.gaugeParts = parts;
         if (this.level instanceof ServerLevel) {
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
         }
      }
   }

   private final class ForgePort implements IEnergyStorage {
      private final Direction face;

      ForgePort(Direction face) {
         this.face = face;
      }

      public int receiveEnergy(int amount, boolean simulate) {
         return (int)CapacitorTile.this.receiveLong(this.face, amount, simulate);
      }

      public int extractEnergy(int amount, boolean simulate) {
         return (int)CapacitorTile.this.extractLong(this.face, amount, simulate);
      }

      public int getEnergyStored() {
         return (int)CapacitorTile.this.extractLong(this.face, 2147483647L, true);
      }

      public int getMaxEnergyStored() {
         return CapacitorTile.this.capacity().min(CapacitorTile.INT_MAX).intValueExact();
      }

      public boolean canExtract() {
         return true;
      }

      public boolean canReceive() {
         return true;
      }
   }

   static final class GaugePart {
      final Direction face;
      final Direction direction;
      final double from;
      final double to;
      final double fill;

      GaugePart(Direction face, Direction direction, double from, double to, double fill) {
         this.face = face;
         this.direction = direction;
         this.from = from;
         this.to = to;
         this.fill = fill;
      }

      @Override
      public boolean equals(Object other) {
         if (!(other instanceof CapacitorTile.GaugePart)) {
            return false;
         } else {
            CapacitorTile.GaugePart part = (CapacitorTile.GaugePart)other;
            return this.face == part.face && this.direction == part.direction && this.from == part.from && this.to == part.to && this.fill == part.fill;
         }
      }

      @Override
      public int hashCode() {
         return Objects.hash(this.face, this.direction, this.from, this.to, this.fill);
      }
   }

   private static final class Group {
      private final List<CapacitorTile> members;
      private List<CapacitorTile> strip = new ArrayList<>();
      private final List<CapacitorTile> sectionTiles = new ArrayList<>();
      private final List<CapacitorTile.GaugePart> sections = new ArrayList<>();
      private double stripLength;
      private Direction face = Direction.NORTH;
      private Direction direction = Direction.UP;
      private BigInteger stored = BigInteger.ZERO;
      private boolean valid = true;
      private BigInteger displayed;
      private long lastGaugeSync = Long.MIN_VALUE;

      Group(List<CapacitorTile> members) {
         this.members = members;

         for (CapacitorTile tile : members) {
            this.stored = this.stored.add(tile.charge);
         }

         CapacitorTile anchor = members.stream().min(CapacitorTile.PLACEMENT_ORDER).get();
         if (members.size() > 1 && anchor.stripDirection == null) {
            CapacitorTile first = null;

            for (Direction side : Direction.values()) {
               CapacitorTile neighbor = anchor.member(anchor.worldPosition.relative(side));
               if (neighbor != null && (first == null || CapacitorTile.PLACEMENT_ORDER.compare(neighbor, first) < 0)) {
                  first = neighbor;
                  anchor.stripDirection = side;
               }
            }

            anchor.setChanged();
         }

         this.direction = members.size() != 1 && anchor.stripDirection != null ? anchor.stripDirection : Direction.UP;
         this.selectStrip(anchor, anchor.front);
         if (!this.strip.isEmpty()) {
            this.buildSections();
         } else {
            List<CapacitorTile> nearest = new ArrayList<>(members);
            nearest.sort(Comparator.comparingDouble(tile -> tile.worldPosition.distSqr(anchor.worldPosition)));

            for (CapacitorTile tile : nearest) {
               this.selectStrip(tile, anchor.front);
               if (!this.strip.isEmpty()) {
                  this.buildSections();
                  return;
               }
            }
         }
      }

      private void selectStrip(CapacitorTile start, Direction preferred) {
         Direction[] faces = new Direction[]{preferred, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

         for (Direction candidate : faces) {
            if (candidate.getAxis() != this.direction.getAxis() && exposed(start, candidate)) {
               List<CapacitorTile> run = new ArrayList<>();

               for (CapacitorTile next = start; next != null && exposed(next, candidate); next = next.member(next.worldPosition.relative(this.direction))) {
                  run.add(next);
               }

               if (run.size() > this.strip.size()) {
                  this.strip = run;
                  this.face = candidate;
               }
            }
         }
      }

      private void buildSections() {
         CapacitorTile current = this.strip.get(0);
         Direction surface = this.face;
         Direction heading = this.direction;
         Set<CapacitorTile> visited = new HashSet<>();
         this.section(current, surface, heading, 0.12, 0.5);
         visited.add(current);

         while (true) {
            CapacitorTile next = current.member(current.worldPosition.relative(heading));
            Direction nextHeading = heading;
            Direction nextSurface = next != null && !visited.contains(next) ? this.sharedFace(current, next, heading, surface) : null;
            if (nextSurface == null && visited.size() > 1) {
               CapacitorTile turn = null;

               for (Direction candidate : Direction.values()) {
                  if (candidate.getAxis() != heading.getAxis()) {
                     CapacitorTile neighbor = current.member(current.worldPosition.relative(candidate));
                     if (neighbor != null
                        && !visited.contains(neighbor)
                        && neighbor.member(neighbor.worldPosition.relative(heading.getOpposite())) == null) {
                        Direction candidateFace = this.sharedFace(current, neighbor, candidate, surface);
                        if (candidateFace != null && (turn == null || CapacitorTile.PLACEMENT_ORDER.compare(neighbor, turn) < 0)) {
                           turn = neighbor;
                           nextHeading = candidate;
                           nextSurface = candidateFace;
                        }
                     }
                  }
               }

               if (turn != null) {
                  next = turn;
               }
            }

            if (nextSurface == null) {
               this.section(current, surface, heading, 0.5, 0.88);
               return;
            }

            if (nextSurface != surface) {
               this.section(current, surface, nextSurface, 0.5, 1.0);
               this.section(current, nextSurface, surface.getOpposite(), 0.0, 0.5);
               surface = nextSurface;
            }

            this.section(current, surface, nextHeading, 0.5, 1.0);
            this.section(next, surface, nextHeading, 0.0, 0.5);
            if (!this.strip.contains(next)) {
               this.strip.add(next);
            }

            visited.add(next);
            current = next;
            heading = nextHeading;
         }
      }

      private Direction sharedFace(CapacitorTile from, CapacitorTile to, Direction along, Direction current) {
         if (current.getAxis() != along.getAxis() && exposed(from, current) && exposed(to, current)) {
            return current;
         } else {
            for (Direction candidate : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN}) {
               if (candidate.getAxis() != along.getAxis()
                  && candidate.getAxis() != current.getAxis()
                  && exposed(from, candidate)
                  && exposed(to, candidate)) {
                  return candidate;
               }
            }

            return null;
         }
      }

      private void section(CapacitorTile tile, Direction side, Direction heading, double from, double to) {
         this.sectionTiles.add(tile);
         this.sections.add(new CapacitorTile.GaugePart(side, heading, from, to, 0.0));
         this.stripLength += to - from;
      }

      private static boolean exposed(CapacitorTile tile, Direction face) {
         return tile.member(tile.worldPosition.relative(face)) == null;
      }

      BigInteger capacity() {
         return CapacitorTile.perBlock(this.members.get(0).tier).multiply(BigInteger.valueOf(this.members.size()));
      }

      BigInteger change(BigInteger amount, boolean simulate, boolean extract) {
         BigInteger accepted = amount.min(extract ? this.stored : this.capacity().subtract(this.stored)).max(BigInteger.ZERO);
         if (!simulate && accepted.signum() != 0) {
            BigInteger remaining = accepted;
            BigInteger perBlock = CapacitorTile.perBlock(this.members.get(0).tier);

            for (CapacitorTile tile : this.members) {
               BigInteger changed = remaining.min(extract ? tile.charge : perBlock.subtract(tile.charge));
               if (changed.signum() != 0) {
                  tile.charge = extract ? tile.charge.subtract(changed) : tile.charge.add(changed);
                  tile.setChanged();
                  remaining = remaining.subtract(changed);
                  if (remaining.signum() == 0) {
                     break;
                  }
               }
            }

            this.stored = extract ? this.stored.subtract(accepted) : this.stored.add(accepted);
            this.members.get(0).queueGauge();
            return accepted;
         } else {
            return accepted;
         }
      }

      void publishGauge(boolean force) {
         long tick = this.members.get(0).level.getGameTime();
         boolean resend = force || this.lastGaugeSync == Long.MIN_VALUE || tick - this.lastGaugeSync >= 20L;
         if (!this.stored.equals(this.displayed) || resend) {
            boolean first = this.displayed == null;
            this.displayed = this.stored;
            this.lastGaugeSync = tick;
            double fill = new BigDecimal(this.stored).divide(new BigDecimal(this.capacity()), MathContext.DECIMAL64).doubleValue();
            if (first) {
               for (CapacitorTile tile : this.members) {
                  if (!this.strip.contains(tile)) {
                     tile.gauge(-1, 0, 0, this.direction.get3DDataValue(), 0.0, Collections.emptyList(), false);
                  }
               }
            }

            Map<CapacitorTile, List<CapacitorTile.GaugePart>> parts = new HashMap<>();
            double remaining = fill * this.stripLength;

            for (int i = 0; i < this.sections.size(); i++) {
               CapacitorTile.GaugePart part = this.sections.get(i);
               double length = part.to - part.from;
               double lit = Math.max(0.0, Math.min(length, remaining));
               parts.computeIfAbsent(this.sectionTiles.get(i), ignored -> new ArrayList<>())
                  .add(new CapacitorTile.GaugePart(part.face, part.direction, part.from, part.to, part.from + lit));
               remaining -= length;
            }

            for (int i = 0; i < this.strip.size(); i++) {
               CapacitorTile tilex = this.strip.get(i);
               tilex.gauge(
                  this.face.get3DDataValue(),
                  i,
                  this.strip.size(),
                  this.direction.get3DDataValue(),
                  fill,
                  parts.getOrDefault(tilex, Collections.emptyList()),
                  resend
               );
            }
         }
      }
   }
}
