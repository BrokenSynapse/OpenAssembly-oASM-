package dev.powertransport.wire;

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
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

public final class CapacitorTile extends TileEntity implements WideEnergyPort, ITickable {
   private static final BigInteger INT_MAX = BigInteger.valueOf(2147483647L);
   private static final BigInteger[] BLOCK_CAPACITY = new BigInteger[]{
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(9)),
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(12)),
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(15)),
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(18)),
      BigInteger.valueOf(5L).multiply(BigInteger.TEN.pow(21))
   };
   private static final Map<World, Set<CapacitorTile>> GAUGES = new WeakHashMap<>();
   private static final Comparator<CapacitorTile> POSITION_ORDER = Comparator.<CapacitorTile>comparingInt(tile -> tile.field_174879_c.func_177956_o())
      .thenComparingInt(tile -> tile.field_174879_c.func_177958_n())
      .thenComparingInt(tile -> tile.field_174879_c.func_177952_p());
   private static final Comparator<CapacitorTile> PLACEMENT_ORDER = Comparator.<CapacitorTile>comparingLong(tile -> tile.placedAt)
      .thenComparing(POSITION_ORDER);
   private final IEnergyStorage[] forge = new IEnergyStorage[6];
   private BigInteger charge = BigInteger.ZERO;
   private int tier;
   private long placedAt;
   private EnumFacing front = EnumFacing.NORTH;
   private EnumFacing stripDirection;
   private CapacitorTile.Group group;
   private long servicedAt = Long.MIN_VALUE;
   int gaugeFace = -1;
   int gaugeIndex;
   int gaugeHeight;
   int gaugeDirection = EnumFacing.UP.func_176745_a();
   double gaugeFill;
   List<CapacitorTile.GaugePart> gaugeParts = Collections.emptyList();

   public CapacitorTile() {
      this(0);
   }

   CapacitorTile(int tier) {
      this.tier = tier;

      for (EnumFacing face : EnumFacing.field_82609_l) {
         this.forge[face.func_176745_a()] = new CapacitorTile.ForgePort(face);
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
      this.func_70296_d();
   }

   void recordPlacement(EnumFacing look) {
      long order = this.field_145850_b.func_82737_E() * 1024L;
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
      this.func_70296_d();
   }

   private CapacitorTile member(BlockPos position) {
      if (this.field_145850_b != null && this.field_145850_b.func_175667_e(position)) {
         TileEntity tile = this.field_145850_b.func_175625_s(position);
         return tile instanceof CapacitorTile && !tile.func_145837_r() && ((CapacitorTile)tile).tier == this.tier ? (CapacitorTile)tile : null;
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
      if (!this.field_145850_b.field_72995_K) {
         this.invalidateGroup();

         for (EnumFacing face : EnumFacing.field_82609_l) {
            if (this.field_145850_b.func_175667_e(this.field_174879_c.func_177972_a(face))) {
               TileEntity neighbor = this.field_145850_b.func_175625_s(this.field_174879_c.func_177972_a(face));
               if (neighbor instanceof CapacitorTile) {
                  ((CapacitorTile)neighbor).invalidateGroup();
               }
            }
         }
      }
   }

   public void func_145843_s() {
      this.invalidateGroup();
      super.func_145843_s();
   }

   public void onChunkUnload() {
      this.invalidateGroup();
      super.onChunkUnload();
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

            for (EnumFacing face : EnumFacing.field_82609_l) {
               CapacitorTile next = this.member(current.field_174879_c.func_177972_a(face));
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

   public long receiveLong(EnumFacing side, long amount, boolean simulate) {
      return amount <= 0L ? 0L : this.receiveWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   public long extractLong(EnumFacing side, long amount, boolean simulate) {
      return amount <= 0L ? 0L : this.extractWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   BigInteger extractLocal(BigInteger amount, boolean simulate) {
      if (this.field_145850_b != null && !this.field_145850_b.field_72995_K && amount.signum() > 0) {
         CapacitorTile.Group bank = this.group();
         return bank.change(amount.min(MAX_TRANSFER), simulate, true);
      } else {
         return BigInteger.ZERO;
      }
   }

   public BigInteger receiveWide(EnumFacing side, BigInteger amount, boolean simulate) {
      if (this.field_145850_b != null && !this.field_145850_b.field_72995_K && amount.signum() > 0) {
         CapacitorTile.Group bank = this.group();
         return bank.change(amount.min(MAX_TRANSFER), simulate, false);
      } else {
         return BigInteger.ZERO;
      }
   }

   public BigInteger extractWide(EnumFacing side, BigInteger amount, boolean simulate) {
      if (this.field_145850_b != null && !this.field_145850_b.field_72995_K && amount.signum() > 0) {
         CapacitorTile.Group bank = this.group();
         BigInteger requested = amount.min(MAX_TRANSFER);
         BigInteger drawn = bank.change(requested, simulate, true);
         BigInteger remaining = requested.subtract(drawn);
         if (remaining.signum() == 0) {
            return drawn;
         } else {
            BlockPos requester = side == null ? this.field_174879_c : this.field_174879_c.func_177972_a(side);
            List<WireTile.Contact> entries = new ArrayList<>();
            List<CapacitorTile> closest = new ArrayList<>(bank.members);
            closest.sort(Comparator.comparingDouble(tilex -> tilex.field_174879_c.func_177951_i(this.field_174879_c)));
            ArrayDeque<CapacitorTile> pending = new ArrayDeque<>(closest);
            Set<CapacitorTile> visited = new HashSet<>();
            visited.add(bank.members.get(0));

            while (!pending.isEmpty()) {
               CapacitorTile member = pending.removeFirst();

               for (EnumFacing face : EnumFacing.field_82609_l) {
                  BlockPos next = member.field_174879_c.func_177972_a(face);
                  if (!next.equals(requester) && this.field_145850_b.func_175667_e(next)) {
                     TileEntity tile = this.field_145850_b.func_175625_s(next);
                     if (tile instanceof WireTile) {
                        entries.add(new WireTile.Contact((WireTile)tile, face.func_176734_d()));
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

            return requested.subtract(remaining).add(WireTile.pullBeyondBank(this.field_145850_b, requester, visited, entries, remaining, simulate));
         }
      } else {
         return BigInteger.ZERO;
      }
   }

   public void func_73660_a() {
      if (!this.field_145850_b.field_72995_K) {
         CapacitorTile.Group bank = this.group();
         if (bank.members.get(0) == this) {
            this.serviceWires(this.field_145850_b.func_82737_E());
            this.queueGauge();
         }
      }
   }

   private void queueGauge() {
      GAUGES.computeIfAbsent(this.field_145850_b, ignored -> new LinkedHashSet<>()).add(this);
   }

   static void flushGauges(World world) {
      Set<CapacitorTile> pending = GAUGES.remove(world);
      if (pending != null) {
         Set<CapacitorTile.Group> groups = new HashSet<>();

         for (CapacitorTile tile : pending) {
            if (!tile.func_145837_r() && world.func_175667_e(tile.field_174879_c) && world.func_175625_s(tile.field_174879_c) == tile) {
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
               for (EnumFacing face : EnumFacing.field_82609_l) {
                  if (this.field_145850_b.func_175667_e(tile.field_174879_c.func_177972_a(face))) {
                     TileEntity adjacent = this.field_145850_b.func_175625_s(tile.field_174879_c.func_177972_a(face));
                     if (adjacent instanceof WireTile) {
                        ((WireTile)adjacent).collectBankConnections(face.func_176734_d(), neighbors, endpoints);
                     } else if (adjacent instanceof CapacitorTile) {
                        neighbors.add(((CapacitorTile)adjacent).leader());
                     } else if (adjacent != null && !(adjacent instanceof ItemTransfuserTile)) {
                        endpoints.add(new WireTile.BankEndpoint(adjacent, face.func_176734_d()));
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

   public boolean hasCapability(Capability<?> capability, EnumFacing side) {
      return capability == CapabilityEnergy.ENERGY || super.hasCapability(capability, side);
   }

   public <T> T getCapability(Capability<T> capability, EnumFacing side) {
      return (T)(capability == CapabilityEnergy.ENERGY
         ? CapabilityEnergy.ENERGY.cast(this.forge[side == null ? 0 : side.func_176745_a()])
         : super.getCapability(capability, side));
   }

   public NBTTagCompound func_189515_b(NBTTagCompound tag) {
      super.func_189515_b(tag);
      tag.func_74773_a("ChargeWords", this.charge.toByteArray());
      tag.func_74774_a("Tier", (byte)this.tier);
      tag.func_74772_a("PlacedAt", this.placedAt);
      tag.func_74774_a("Front", (byte)this.front.func_176745_a());
      if (this.stripDirection != null) {
         tag.func_74774_a("StripDirection", (byte)this.stripDirection.func_176745_a());
      }

      return tag;
   }

   public void func_145839_a(NBTTagCompound tag) {
      super.func_145839_a(tag);
      this.tier = Math.max(0, Math.min(4, tag.func_74771_c("Tier")));
      byte[] words = tag.func_74770_j("ChargeWords");
      this.charge = (words.length == 0 ? BigInteger.valueOf(tag.func_74763_f("Charge")) : new BigInteger(words)).max(BigInteger.ZERO).min(perBlock(this.tier));
      this.placedAt = tag.func_74763_f("PlacedAt");
      this.front = tag.func_74764_b("Front") ? EnumFacing.func_82600_a(tag.func_74771_c("Front")) : EnumFacing.NORTH;
      this.stripDirection = tag.func_74764_b("StripDirection") ? EnumFacing.func_82600_a(tag.func_74771_c("StripDirection")) : null;
      this.invalidateGroup();
   }

   public NBTTagCompound func_189517_E_() {
      NBTTagCompound tag = super.func_189517_E_();
      tag.func_74774_a("Tier", (byte)this.tier);
      tag.func_74768_a("GaugeFace", this.gaugeFace);
      tag.func_74768_a("GaugeIndex", this.gaugeIndex);
      tag.func_74768_a("GaugeHeight", this.gaugeHeight);
      tag.func_74768_a("GaugeDirection", this.gaugeDirection);
      tag.func_74780_a("GaugeFill", this.gaugeFill);
      NBTTagList parts = new NBTTagList();

      for (CapacitorTile.GaugePart part : this.gaugeParts) {
         NBTTagCompound entry = new NBTTagCompound();
         entry.func_74774_a("Face", (byte)part.face.func_176745_a());
         entry.func_74774_a("Direction", (byte)part.direction.func_176745_a());
         entry.func_74780_a("From", part.from);
         entry.func_74780_a("To", part.to);
         entry.func_74780_a("Fill", part.fill);
         parts.func_74742_a(entry);
      }

      tag.func_74782_a("GaugeParts", parts);
      return tag;
   }

   public void handleUpdateTag(NBTTagCompound tag) {
      super.handleUpdateTag(tag);
      this.gaugeFace = tag.func_74762_e("GaugeFace");
      this.gaugeIndex = tag.func_74762_e("GaugeIndex");
      this.gaugeHeight = tag.func_74762_e("GaugeHeight");
      this.gaugeDirection = tag.func_74762_e("GaugeDirection");
      this.gaugeFill = tag.func_74769_h("GaugeFill");
      NBTTagList parts = tag.func_150295_c("GaugeParts", 10);
      this.gaugeParts = new ArrayList<>();

      for (int i = 0; i < parts.func_74745_c(); i++) {
         NBTTagCompound entry = parts.func_150305_b(i);
         this.gaugeParts
            .add(
               new CapacitorTile.GaugePart(
                  EnumFacing.func_82600_a(entry.func_74771_c("Face")),
                  EnumFacing.func_82600_a(entry.func_74771_c("Direction")),
                  entry.func_74769_h("From"),
                  entry.func_74769_h("To"),
                  entry.func_74769_h("Fill")
               )
            );
      }
   }

   public SPacketUpdateTileEntity func_189518_D_() {
      return new SPacketUpdateTileEntity(this.field_174879_c, 0, this.func_189517_E_());
   }

   public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
      this.handleUpdateTag(packet.func_148857_g());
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
         if (this.field_145850_b instanceof WorldServer) {
            PlayerChunkMapEntry tracking = ((WorldServer)this.field_145850_b)
               .func_184164_w()
               .func_187301_b(this.field_174879_c.func_177958_n() >> 4, this.field_174879_c.func_177952_p() >> 4);
            if (tracking != null) {
               tracking.func_187267_a(this.func_189518_D_());
            }
         }
      }
   }

   private final class ForgePort implements IEnergyStorage {
      private final EnumFacing face;

      ForgePort(EnumFacing face) {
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
      final EnumFacing face;
      final EnumFacing direction;
      final double from;
      final double to;
      final double fill;

      GaugePart(EnumFacing face, EnumFacing direction, double from, double to, double fill) {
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
      private EnumFacing face = EnumFacing.NORTH;
      private EnumFacing direction = EnumFacing.UP;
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

            for (EnumFacing side : EnumFacing.field_82609_l) {
               CapacitorTile neighbor = anchor.member(anchor.field_174879_c.func_177972_a(side));
               if (neighbor != null && (first == null || CapacitorTile.PLACEMENT_ORDER.compare(neighbor, first) < 0)) {
                  first = neighbor;
                  anchor.stripDirection = side;
               }
            }

            anchor.func_70296_d();
         }

         this.direction = members.size() != 1 && anchor.stripDirection != null ? anchor.stripDirection : EnumFacing.UP;
         this.selectStrip(anchor, anchor.front);
         if (!this.strip.isEmpty()) {
            this.buildSections();
         } else {
            List<CapacitorTile> nearest = new ArrayList<>(members);
            nearest.sort(Comparator.comparingDouble(tile -> tile.field_174879_c.func_177951_i(anchor.field_174879_c)));

            for (CapacitorTile tile : nearest) {
               this.selectStrip(tile, anchor.front);
               if (!this.strip.isEmpty()) {
                  this.buildSections();
                  return;
               }
            }
         }
      }

      private void selectStrip(CapacitorTile start, EnumFacing preferred) {
         EnumFacing[] faces = new EnumFacing[]{preferred, EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};

         for (EnumFacing candidate : faces) {
            if (candidate.func_176740_k() != this.direction.func_176740_k() && exposed(start, candidate)) {
               List<CapacitorTile> run = new ArrayList<>();

               for (CapacitorTile next = start; next != null && exposed(next, candidate); next = next.member(next.field_174879_c.func_177972_a(this.direction))) {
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
         EnumFacing surface = this.face;
         EnumFacing heading = this.direction;
         Set<CapacitorTile> visited = new HashSet<>();
         this.section(current, surface, heading, 0.12, 0.5);
         visited.add(current);

         while (true) {
            CapacitorTile next = current.member(current.field_174879_c.func_177972_a(heading));
            EnumFacing nextHeading = heading;
            EnumFacing nextSurface = next != null && !visited.contains(next) ? this.sharedFace(current, next, heading, surface) : null;
            if (nextSurface == null && visited.size() > 1) {
               CapacitorTile turn = null;

               for (EnumFacing candidate : EnumFacing.field_82609_l) {
                  if (candidate.func_176740_k() != heading.func_176740_k()) {
                     CapacitorTile neighbor = current.member(current.field_174879_c.func_177972_a(candidate));
                     if (neighbor != null
                        && !visited.contains(neighbor)
                        && neighbor.member(neighbor.field_174879_c.func_177972_a(heading.func_176734_d())) == null) {
                        EnumFacing candidateFace = this.sharedFace(current, neighbor, candidate, surface);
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
               this.section(current, nextSurface, surface.func_176734_d(), 0.0, 0.5);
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

      private EnumFacing sharedFace(CapacitorTile from, CapacitorTile to, EnumFacing along, EnumFacing current) {
         if (current.func_176740_k() != along.func_176740_k() && exposed(from, current) && exposed(to, current)) {
            return current;
         } else {
            for (EnumFacing candidate : new EnumFacing[]{EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.UP, EnumFacing.DOWN}) {
               if (candidate.func_176740_k() != along.func_176740_k()
                  && candidate.func_176740_k() != current.func_176740_k()
                  && exposed(from, candidate)
                  && exposed(to, candidate)) {
                  return candidate;
               }
            }

            return null;
         }
      }

      private void section(CapacitorTile tile, EnumFacing side, EnumFacing heading, double from, double to) {
         this.sectionTiles.add(tile);
         this.sections.add(new CapacitorTile.GaugePart(side, heading, from, to, 0.0));
         this.stripLength += to - from;
      }

      private static boolean exposed(CapacitorTile tile, EnumFacing face) {
         return tile.member(tile.field_174879_c.func_177972_a(face)) == null;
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
                  tile.func_70296_d();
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
         long tick = this.members.get(0).field_145850_b.func_82737_E();
         boolean resend = force || this.lastGaugeSync == Long.MIN_VALUE || tick - this.lastGaugeSync >= 20L;
         if (!this.stored.equals(this.displayed) || resend) {
            boolean first = this.displayed == null;
            this.displayed = this.stored;
            this.lastGaugeSync = tick;
            double fill = new BigDecimal(this.stored).divide(new BigDecimal(this.capacity()), MathContext.DECIMAL64).doubleValue();
            if (first) {
               for (CapacitorTile tile : this.members) {
                  if (!this.strip.contains(tile)) {
                     tile.gauge(-1, 0, 0, this.direction.func_176745_a(), 0.0, Collections.emptyList(), false);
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
                  this.face.func_176745_a(),
                  i,
                  this.strip.size(),
                  this.direction.func_176745_a(),
                  fill,
                  parts.getOrDefault(tilex, Collections.emptyList()),
                  resend
               );
            }
         }
      }
   }
}
