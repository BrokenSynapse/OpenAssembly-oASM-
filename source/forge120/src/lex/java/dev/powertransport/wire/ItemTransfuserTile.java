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

import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;

import dev.powertransport.api.WideEnergyPort;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;

public final class ItemTransfuserTile extends BlockEntity implements WideEnergyPort {
   public ItemTransfuserTile(BlockPos pos,BlockState state){super(SuperconductingWire.PORT.get(),pos,state);}
   private static final BigInteger COST_SCALE = BigInteger.valueOf(10000L);
   static final int FILTER_SLOTS = 32;
   private static final int MAX_PULLS_PER_TICK = 256;
   private static Method getEmcProxy;
   private static Method getEmcValue;
   private static boolean emcUnavailable;
   private final List<ItemStack> rules = new ArrayList<>();
   private final Set<ItemTransfuserTile> linkedIntakes = new LinkedHashSet<>();
   private final ItemStackHandler items = new ItemStackHandler(9) {
      protected void onContentsChanged(int slot) {
         ItemTransfuserTile.this.setChanged();
      }
   };
   private final IItemHandler automation = new IItemHandler() {
      public boolean isItemValid(int slot,ItemStack stack){return sending() && allows(stack);}
      public int getSlots() {
         return ItemTransfuserTile.this.items.getSlots();
      }

      public ItemStack getStackInSlot(int slot) {
         return ItemTransfuserTile.this.items.getStackInSlot(slot);
      }

      public int getSlotLimit(int slot) {
         return ItemTransfuserTile.this.items.getSlotLimit(slot);
      }

      public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
         return ItemTransfuserTile.this.sending() && ItemTransfuserTile.this.allows(stack)
            ? ItemTransfuserTile.this.items.insertItem(slot, stack, simulate)
            : stack;
      }

      public ItemStack extractItem(int slot, int amount, boolean simulate) {
         return ItemTransfuserTile.this.sending() ? ItemStack.EMPTY : ItemTransfuserTile.this.items.extractItem(slot, amount, simulate);
      }
   };
   private BigInteger energy = BigInteger.ZERO;
   private BigInteger requestedEnergy = BigInteger.ZERO;
   private BlockPos destination;
   private Direction destinationMount;
   private boolean intake;
   private ItemTransfuserTile opposite;
   private boolean secondary;
   private int filterMode;
   private String state = "Idle";

   boolean sending() {
      return this.intake;
   }

   IItemHandler buffer() {
      return this.items;
   }

   void setDestination(ItemTransfuserTile destination) {
      this.destination = destination == null ? null : destination.getBlockPos();
      this.intake = destination != null;
      this.destinationMount = destination == null ? null : destination.mountedFace();
      this.requestedEnergy = BigInteger.ZERO;
      this.state = "Idle";
      this.setChanged();
   }

   void selectIntake() {
      this.intake = true;
      this.setChanged();
   }

   int statusCode() {
      if (!this.sending()) {
         return 0;
      } else if (this.destination == null) {
         return 1;
      } else if (this.state.equals("Receiver unavailable")) {
         return 2;
      } else if (this.state.equals("No continuous wire route")) {
         return 3;
      } else if (this.state.equals("Awaiting wire power")) {
         return 4;
      } else if (this.state.equals("Item has no EMC value")) {
         return 5;
      } else if (this.state.equals("Item rejected by filter")) {
         return 6;
      } else if (!this.state.equals("Destination full") && !this.state.equals("Receiver buffer full")) {
         return this.state.startsWith("Sent ") ? 9 : 8;
      } else {
         return 7;
      }
   }

   ItemTransfuserTile port(Direction mount) {
      if (this.mountedFace() == mount) {
         return this;
      } else {
         return this.opposite != null && this.opposite.mountedFace() == mount ? this.opposite : null;
      }
   }

   ItemTransfuserTile opposite() {
      return this.opposite;
   }

   ItemTransfuserTile directPort(Direction outward) {
      return this.opposite == null ? this : this.port(outward.getOpposite());
   }

   void addOpposite() {
      if (this.opposite == null) {
         this.opposite = new ItemTransfuserTile(worldPosition,getBlockState());
         this.opposite.secondary = true;
         if (this.level != null) {
            this.opposite.setLevel(this.level);
         }

         clearPorts();
         this.setChanged();
      }
   }

   void removeOpposite() {
      this.opposite = null; clearPorts();
      this.setChanged();
   }

   void promoteOpposite() {
      CompoundTag data = this.opposite.writeData(new CompoundTag());
      this.opposite = null; clearPorts();
      this.load(data);
      this.setChanged();
   }

   public void setLevel(Level world) {
      super.setLevel(world);
      if (this.opposite != null) {
         this.opposite.setLevel(world);
      }
   }

   String status() {
      return (this.sending() ? "Send" : "Receive") + " | " + this.filterName() + " (" + this.rules.size() + ") | " + this.energy + " RF | " + this.state;
   }

   void setFilterMode(int mode) {
      this.filterMode = mode;
      this.setChanged();
   }

   int filterMode() {
      return this.filterMode;
   }

   ItemStack rule(int slot) {
      return slot < this.rules.size() ? this.rules.get(slot) : ItemStack.EMPTY;
   }

   void setRule(int slot, ItemStack stack) {
      while (this.rules.size() <= slot) {
         this.rules.add(ItemStack.EMPTY);
      }

      ItemStack copy = stack.copy();
      if (!copy.isEmpty()) {
         copy.setCount(1);
      }

      this.rules.set(slot, copy);
      this.setChanged();
   }

   private String filterName() {
      return this.filterMode == 1 ? "Whitelist" : (this.filterMode == 2 ? "Blacklist" : "Filter off");
   }

   private boolean allows(ItemStack stack) {
      if (this.filterMode == 0) {
         return true;
      } else {
         for (ItemStack rule : this.rules) {
            if (!rule.isEmpty() && ItemStack.isSameItem(rule, stack)) {
               return this.filterMode == 1;
            }
         }

         return this.filterMode == 2;
      }
   }

   public void tick() {
      if (!this.level.isClientSide) {
         this.updatePort();
         if (this.opposite != null) {
            this.opposite.updatePort();
         }
      }
   }

   private void updatePort() {
      this.requestedEnergy = BigInteger.ZERO;
      if (!this.sending()) {
         this.eject();
      } else {
         ItemTransfuserTile target = this.loadedReceiver();
         if (target == null) {
            this.state = "Receiver unavailable";
         } else {
            List<WireTile.Contact> routes = this.wireContacts();
            routes.removeIf(route -> !route.tile.connectsItemPort(route.mount, target));
            if (routes.isEmpty()) {
               this.state = "No continuous wire route";
            } else {
               target.linkedIntakes.add(this);
               this.send(target);
               this.pullMountedItems(target);
               this.storeWirePower(this.pullWirePower(routes, this.requestedEnergy.subtract(this.energy)), false);
               BigInteger missing = this.requestedEnergy.subtract(this.energy);
               if (missing.signum() > 0) {
                  this.storeWirePower(target.pullWirePower(target.wireContacts(), missing), false);
               }
            }
         }
      }
   }

   private ItemTransfuserTile loadedReceiver() {
      if (this.destination != null && this.level.hasChunkAt(this.destination)) {
         BlockEntity tile = this.level.getBlockEntity(this.destination);
         if (!(tile instanceof ItemTransfuserTile)) {
            return null;
         } else {
            ItemTransfuserTile host = (ItemTransfuserTile)tile;
            ItemTransfuserTile target = this.destinationMount == null ? host : host.port(this.destinationMount);
            return target != null && target != this && !target.sending() ? target : null;
         }
      } else {
         return null;
      }
   }

   private List<WireTile.Contact> wireContacts() {
      List<WireTile.Contact> routes = new ArrayList<>();

      for (Direction face : Direction.values()) {
         WireTile wire = this.adjacentWire(face);
         if (wire != null) {
            routes.add(new WireTile.Contact(wire, face.getOpposite()));
         }
      }

      Direction mount = this.mountedFace();

      for (Direction tangent : Direction.values()) {
         if (tangent.getAxis() != mount.getAxis()) {
            BlockPos planePos = this.worldPosition.relative(tangent);
            if (this.level.hasChunkAt(planePos)) {
               BlockEntity plane = this.level.getBlockEntity(planePos);
               if (plane instanceof WireTile && ((WireTile)plane).planePort(mount, tangent.getOpposite()) == this && ((WireTile)plane).mask(mount) != 0) {
                  routes.add(new WireTile.Contact((WireTile)plane, mount));
               }
            }

            BlockPos cornerPos = this.worldPosition.relative(mount).relative(tangent);
            if (this.level.hasChunkAt(cornerPos)) {
               BlockEntity tile = this.level.getBlockEntity(cornerPos);
               if (tile instanceof WireTile) {
                  WireTile wire = (WireTile)tile;
                  Direction wireMount = tangent.getOpposite();
                  if (wire.cornerPort(wireMount, mount.getOpposite()) == this && wire.mask(wireMount) != 0) {
                     routes.add(new WireTile.Contact(wire, wireMount));
                  }
               }
            }
         }
      }

      return routes;
   }

   private BigInteger pullWirePower(List<WireTile.Contact> routes, BigInteger missing) {
      BigInteger pulled = BigInteger.ZERO;

      for (WireTile.Contact route : routes) {
         if (missing.signum() <= 0) {
            break;
         }

         BigInteger draw = route.tile.pullItemPortPower(route.mount, this.worldPosition, missing);
         pulled = pulled.add(draw);
         missing = missing.subtract(draw);
      }

      return pulled;
   }

   private WireTile adjacentWire(Direction face) {
      if (face != null && this.level != null && this.level.hasChunkAt(this.worldPosition.relative(face))) {
         BlockEntity tile = this.level.getBlockEntity(this.worldPosition.relative(face));
         BlockEntity host = this.level.getBlockEntity(this.worldPosition);
         return host instanceof ItemTransfuserTile
               && ((ItemTransfuserTile)host).directPort(face) == this
               && tile instanceof WireTile
               && ((WireTile)tile).mask(face.getOpposite()) != 0
            ? (WireTile)tile
            : null;
      } else {
         return null;
      }
   }

   private void send(ItemTransfuserTile target) {
      this.state = "Awaiting items";
      int delivered = 0;

      for (int slot = 0; slot < this.items.getSlots(); slot++) {
         ItemStack stack = this.items.getStackInSlot(slot);
         if (!stack.isEmpty()) {
            if (this.allows(stack) && target.allows(stack)) {
               BigInteger unitCost = unitCost(stack);
               if (unitCost.signum() <= 0) {
                  this.state = "Item has no EMC value";
               } else {
                  int space = target.insertDelivery(stack.copy(), true);
                  if (space <= 0) {
                     this.state = "Receiver buffer full";
                  } else {
                     this.requestedEnergy = this.requestedEnergy.add(unitCost.multiply(BigInteger.valueOf(space)));
                     int count = this.energy.divide(unitCost).min(BigInteger.valueOf(space)).intValueExact();
                     if (count == 0) {
                        this.state = "Awaiting wire power";
                     } else {
                        ItemStack packet = stack.copy();
                        packet.setCount(count);
                        int sent = target.insertDelivery(packet, false);
                        if (sent > 0) {
                           this.items.extractItem(slot, sent, false);
                           BigInteger paid = unitCost.multiply(BigInteger.valueOf(sent));
                           this.energy = this.energy.subtract(paid);
                           this.requestedEnergy = this.requestedEnergy.subtract(paid);
                           this.setChanged();
                           delivered += sent;
                        }
                     }
                  }
               }
            } else {
               this.state = "Item rejected by filter";
            }
         }
      }

      if (delivered > 0) {
         this.state = "Sent " + delivered + " item(s)";
         target.state = "Received " + delivered + " item(s)";
         this.pulse();
         target.pulse();
      }
   }

   private int insertDelivery(ItemStack stack, boolean simulate) {
      Direction mount = this.mountedFace();
      IItemHandler inventory = this.inventoryAt(mount);
      BlockPos support = this.worldPosition.relative(mount);
      if (inventory == null && this.level.hasChunkAt(support) && this.level.getBlockEntity(support) != null) {
         return 0;
      } else {
         if (inventory == null && mount != Direction.DOWN) {
            inventory = this.inventoryAt(Direction.DOWN);
         }

         if (inventory == null) {
            inventory = this.items;
         }

         return stack.getCount() - ItemHandlerHelper.insertItemStacked(inventory, stack, simulate).getCount();
      }
   }

   private void eject() {
      Direction mount = this.mountedFace();
      if (!this.ejectTo(mount) && mount != Direction.DOWN) {
         this.ejectTo(Direction.DOWN);
      }
   }

   private boolean ejectTo(Direction face) {
      IItemHandler handler = this.inventoryAt(face);
      if (handler == null) {
         return false;
      } else {
         boolean moved = false;

         for (int slot = 0; slot < this.items.getSlots(); slot++) {
            ItemStack stack = this.items.getStackInSlot(slot);
            if (!stack.isEmpty()) {
               int sent = stack.getCount() - ItemHandlerHelper.insertItemStacked(handler, stack.copy(), false).getCount();
               if (sent > 0) {
                  this.items.extractItem(slot, sent, false);
                  moved = true;
               }
            }
         }

         return moved;
      }
   }

   void pullMountedItems(ItemTransfuserTile target) {
      IItemHandler source = this.inventoryAt(this.mountedFace());
      if (source != null) {
         int batches = 256;
         int delivered = 0;
         BigInteger spent = BigInteger.ZERO;

         for (int slot = 0; slot < source.getSlots() && batches > 0; slot++) {
            while (batches > 0) {
               ItemStack offered = source.extractItem(slot, 64, true);
               if (!offered.isEmpty()) {
                  if (this.allows(offered) && target.allows(offered)) {
                     BigInteger cost = unitCost(offered);
                     if (cost.signum() <= 0) {
                        this.state = "Item has no EMC value";
                     } else {
                        int space = target.insertDelivery(offered.copy(), true);
                        if (space == 0) {
                           this.state = "Destination full";
                        } else {
                           int count = this.energy.divide(cost).min(BigInteger.valueOf(space)).intValueExact();
                           if (count == 0) {
                              this.requestedEnergy = this.requestedEnergy.max(cost.multiply(BigInteger.valueOf((long)space * batches)));
                              this.state = "Awaiting wire power";
                           } else {
                              ItemStack pulled = source.extractItem(slot, count, false);
                              if (!pulled.isEmpty()) {
                                 batches--;
                                 int sent = target.insertDelivery(pulled.copy(), false);
                                 BigInteger paid = cost.multiply(BigInteger.valueOf(sent));
                                 this.energy = this.energy.subtract(paid);
                                 this.requestedEnergy = this.requestedEnergy.subtract(paid).max(BigInteger.ZERO);
                                 spent = spent.add(paid);
                                 delivered += sent;
                                 this.setChanged();
                                 ItemStack remaining = pulled.copy();
                                 remaining.shrink(sent);
                                 if (remaining.isEmpty()) {
                                    continue;
                                 }

                                 remaining = source.insertItem(slot, remaining, false);
                                 remaining = ItemHandlerHelper.insertItemStacked(this.items, remaining, false);
                                 if (!remaining.isEmpty()) {
                                    ItemTransfuserBlock.popResource(this.level, this.worldPosition, remaining);
                                 }
                              }
                           }
                        }
                     }
                  } else {
                     this.state = "Item rejected by filter";
                  }
               }
            }
         }

         if (batches == 0) {
            this.requestedEnergy = this.requestedEnergy.max(spent);
         }

         if (delivered > 0) {
            this.state = "Sent " + delivered + " item(s)";
            target.state = "Received " + delivered + " item(s)";
            this.pulse();
            target.pulse();
         }
      }
   }

   Direction mountedFace() {
      Direction mount = (Direction)this.level.getBlockState(this.worldPosition).getValue(ItemTransfuserBlock.MOUNT);
      return this.secondary ? mount.getOpposite() : mount;
   }

   private IItemHandler inventoryAt(Direction face) {
      BlockPos next = this.worldPosition.relative(face);
      if (!this.level.hasChunkAt(next)) {
         return null;
      } else {
         BlockEntity tile = this.level.getBlockEntity(next);
         if (tile != null && !(tile instanceof ItemTransfuserTile)) {
            IItemHandler handler = (IItemHandler)tile.getCapability(ForgeCapabilities.ITEM_HANDLER, face.getOpposite()).orElse(null);
            if (handler != null) {
               return handler;
            } else if (tile instanceof WorldlyContainer) {
               return new SidedInvWrapper((WorldlyContainer)tile, face.getOpposite());
            } else {
               return tile instanceof Container ? new InvWrapper((Container)tile) : null;
            }
         } else {
            return null;
         }
      }
   }

   private void pulse() {
      if (this.level instanceof ServerLevel) {
         ((ServerLevel)this.level)
            .sendParticles(
               net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT,
               this.worldPosition.getX() + 0.5,
               this.worldPosition.getY() + 0.5,
               this.worldPosition.getZ() + 0.5,
               9,
               0.18,
               0.18,
               0.18,
               0.12
            );
      }
   }

   private static BigInteger unitCost(ItemStack stack) {
      if (!emcUnavailable && (getEmcValue != null || ModList.get().isLoaded("projecte"))) {
         try {
            if (getEmcValue == null) {
               getEmcProxy = Class.forName("moze_intel.projecte.api.ProjectEAPI").getMethod("getEMCProxy");
               getEmcValue = Class.forName("moze_intel.projecte.api.proxy.IEMCProxy").getMethod("getValue", ItemStack.class);
            }

            ItemStack unit = stack.copy();
            unit.setCount(1);
            long emc = ((Number)getEmcValue.invoke(getEmcProxy.invoke(null), unit)).longValue();
            return BigInteger.valueOf(Math.max(0L, emc)).multiply(COST_SCALE);
         } catch (LinkageError | ReflectiveOperationException var4) {
            emcUnavailable = true;
            LogManager.getLogger("superconductingwire").warn("ProjectE EMC lookup unavailable", var4);
            return BigInteger.ZERO;
         }
      } else {
         return BigInteger.ZERO;
      }
   }

   public BigInteger receiveWide(Direction side, BigInteger amount, boolean simulate) {
      if (side == null) {
         return BigInteger.ZERO;
      } else {
         ItemTransfuserTile port = this.directPort(side);
         return port != null && port.adjacentWire(side) != null ? port.acceptWirePower(amount, simulate) : BigInteger.ZERO;
      }
   }

   BigInteger acceptWirePower(BigInteger amount, boolean simulate) {
      if (this.level == null || this.level.isClientSide || amount.signum() <= 0) {
         return BigInteger.ZERO;
      } else if (this.sending()) {
         return this.storeWirePower(amount, simulate);
      } else {
         if (!simulate) {
            this.linkedIntakes.removeIf(intakex -> !this.isLinkedIntake(intakex));
         }

         BigInteger remaining = amount;

         for (ItemTransfuserTile intake : this.linkedIntakes) {
            if (remaining.signum() == 0) {
               break;
            }

            if (this.isLinkedIntake(intake)
               && intake.requestedEnergy.compareTo(intake.energy) > 0
               && intake.wireContacts().stream().anyMatch(wire -> wire.tile.connectsItemPort(wire.mount, this))) {
               remaining = remaining.subtract(intake.storeWirePower(remaining, simulate));
            }
         }

         return amount.subtract(remaining);
      }
   }

   private boolean isLinkedIntake(ItemTransfuserTile intake) {
      return intake.isMountedPort() && intake.sending() && intake.loadedReceiver() == this;
   }

   private boolean isMountedPort() {
      if (!this.isRemoved() && this.level != null && this.level.hasChunkAt(this.worldPosition)) {
         BlockEntity host = this.level.getBlockEntity(this.worldPosition);
         return host == this || host instanceof ItemTransfuserTile && ((ItemTransfuserTile)host).opposite == this;
      } else {
         return false;
      }
   }

   private BigInteger storeWirePower(BigInteger amount, boolean simulate) {
      BigInteger accepted = amount.min(this.requestedEnergy.subtract(this.energy)).max(BigInteger.ZERO);
      if (!simulate && accepted.signum() > 0) {
         this.energy = this.energy.add(accepted);
         this.setChanged();
      }

      return accepted;
   }

   public long receiveLong(Direction side, long amount, boolean simulate) {
      return this.receiveWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   public long extractLong(Direction side, long amount, boolean simulate) {
      return 0L;
   }

   public BigInteger extractWide(Direction side, BigInteger amount, boolean simulate) {
      return BigInteger.ZERO;
   }

   private final java.util.Map<Object,LazyOptional<?>> ports=new java.util.IdentityHashMap<>();
   @Override public void invalidateCaps(){super.invalidateCaps();clearPorts();}
   private void clearPorts(){ports.values().forEach(LazyOptional::invalidate);ports.clear();}
   private <T> LazyOptional<T> portOf(Object obj){return ports.computeIfAbsent(obj,k->LazyOptional.of(()->k)).cast();}
   @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side){
      if(cap==ForgeCapabilities.ITEM_HANDLER){
         ItemTransfuserTile port=opposite==null?this:side==null?null:directPort(side);
         return port==null?LazyOptional.empty():portOf(port.automation);
      }
      return super.getCapability(cap,side);
   }

   public void saveAdditional(CompoundTag data){ writeData(data); }
   public CompoundTag writeData(CompoundTag tag) {
      super.saveAdditional(tag);
      tag.put("Items", this.items.serializeNBT());
      tag.putByteArray("Energy", this.energy.toByteArray());
      if (this.destination != null) {
         tag.putLong("Receiver", this.destination.asLong());
      }

      tag.putBoolean("Intake", this.intake);
      if (this.destinationMount != null) {
         tag.putByte("ReceiverMount", (byte)this.destinationMount.get3DDataValue());
      }

      if (this.opposite != null) {
         tag.put("Opposite", this.opposite.writeData(new CompoundTag()));
      }

      tag.putByte("Filter", (byte)this.filterMode);
      ListTag filters = new ListTag();

      for (ItemStack rule : this.rules) {
         filters.add(rule.save(new CompoundTag()));
      }

      tag.put("Rules", filters);
      return tag;
   }

   public void load(CompoundTag tag) {
      super.load(tag);
      this.items.deserializeNBT(tag.getCompound("Items"));
      byte[] charge = tag.getByteArray("Energy");
      this.energy = charge.length == 0 ? BigInteger.ZERO : new BigInteger(charge).max(BigInteger.ZERO).min(MAX_TRANSFER);
      this.destination = tag.contains("Receiver") ? BlockPos.of(tag.getLong("Receiver")) : null;
      this.intake = tag.contains("Intake") ? tag.getBoolean("Intake") : this.destination != null;
      this.destinationMount = tag.contains("ReceiverMount") ? Direction.from3DDataValue(tag.getByte("ReceiverMount")) : null;
      if (tag.contains("Opposite")) {
         if (this.opposite == null) {
            this.opposite = new ItemTransfuserTile(worldPosition,getBlockState());
            this.opposite.secondary = true;
         }

         this.opposite.load(tag.getCompound("Opposite"));
         if (this.level != null) {
            this.opposite.setLevel(this.level);
         }
      } else {
         this.opposite = null; clearPorts();
      }

      this.filterMode = Math.max(0, Math.min(2, tag.getByte("Filter")));
      this.rules.clear();
      ListTag filters = tag.getList("Rules", 10);

      for (int i = 0; i < Math.min(32, filters.size()); i++) {
         ItemStack rule = ItemStack.of(filters.getCompound(i));
         this.rules.add(rule);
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
}
