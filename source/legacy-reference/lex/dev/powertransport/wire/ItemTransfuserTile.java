package dev.powertransport.wire;

import dev.powertransport.api.WideEnergyPort;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.apache.logging.log4j.LogManager;

public final class ItemTransfuserTile extends TileEntity implements WideEnergyPort, ITickable {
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
         ItemTransfuserTile.this.func_70296_d();
      }
   };
   private final IItemHandler automation = new IItemHandler() {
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
         return ItemTransfuserTile.this.sending() ? ItemStack.field_190927_a : ItemTransfuserTile.this.items.extractItem(slot, amount, simulate);
      }
   };
   private BigInteger energy = BigInteger.ZERO;
   private BigInteger requestedEnergy = BigInteger.ZERO;
   private BlockPos destination;
   private EnumFacing destinationMount;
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
      this.destination = destination == null ? null : destination.func_174877_v();
      this.intake = destination != null;
      this.destinationMount = destination == null ? null : destination.mountedFace();
      this.requestedEnergy = BigInteger.ZERO;
      this.state = "Idle";
      this.func_70296_d();
   }

   void selectIntake() {
      this.intake = true;
      this.func_70296_d();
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

   ItemTransfuserTile port(EnumFacing mount) {
      if (this.mountedFace() == mount) {
         return this;
      } else {
         return this.opposite != null && this.opposite.mountedFace() == mount ? this.opposite : null;
      }
   }

   ItemTransfuserTile opposite() {
      return this.opposite;
   }

   ItemTransfuserTile directPort(EnumFacing outward) {
      return this.opposite == null ? this : this.port(outward.func_176734_d());
   }

   void addOpposite() {
      if (this.opposite == null) {
         this.opposite = new ItemTransfuserTile();
         this.opposite.secondary = true;
         if (this.field_145850_b != null) {
            this.opposite.func_145834_a(this.field_145850_b);
         }

         this.opposite.func_174878_a(this.field_174879_c);
         this.func_70296_d();
      }
   }

   void removeOpposite() {
      this.opposite = null;
      this.func_70296_d();
   }

   void promoteOpposite() {
      NBTTagCompound data = this.opposite.func_189515_b(new NBTTagCompound());
      this.opposite = null;
      this.func_145839_a(data);
      this.func_70296_d();
   }

   public void func_145834_a(World world) {
      super.func_145834_a(world);
      if (this.opposite != null) {
         this.opposite.func_145834_a(world);
      }
   }

   public void func_174878_a(BlockPos pos) {
      super.func_174878_a(pos);
      if (this.opposite != null) {
         this.opposite.func_174878_a(pos);
      }
   }

   String status() {
      return (this.sending() ? "Send" : "Receive") + " | " + this.filterName() + " (" + this.rules.size() + ") | " + this.energy + " RF | " + this.state;
   }

   void setFilterMode(int mode) {
      this.filterMode = mode;
      this.func_70296_d();
   }

   int filterMode() {
      return this.filterMode;
   }

   ItemStack rule(int slot) {
      return slot < this.rules.size() ? this.rules.get(slot) : ItemStack.field_190927_a;
   }

   void setRule(int slot, ItemStack stack) {
      while (this.rules.size() <= slot) {
         this.rules.add(ItemStack.field_190927_a);
      }

      ItemStack copy = stack.func_77946_l();
      if (!copy.func_190926_b()) {
         copy.func_190920_e(1);
      }

      this.rules.set(slot, copy);
      this.func_70296_d();
   }

   private String filterName() {
      return this.filterMode == 1 ? "Whitelist" : (this.filterMode == 2 ? "Blacklist" : "Filter off");
   }

   private boolean allows(ItemStack stack) {
      if (this.filterMode == 0) {
         return true;
      } else {
         for (ItemStack rule : this.rules) {
            if (!rule.func_190926_b() && ItemStack.func_179545_c(rule, stack)) {
               return this.filterMode == 1;
            }
         }

         return this.filterMode == 2;
      }
   }

   public void func_73660_a() {
      if (!this.field_145850_b.field_72995_K) {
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
      if (this.destination != null && this.field_145850_b.func_175667_e(this.destination)) {
         TileEntity tile = this.field_145850_b.func_175625_s(this.destination);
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

      for (EnumFacing face : EnumFacing.field_82609_l) {
         WireTile wire = this.adjacentWire(face);
         if (wire != null) {
            routes.add(new WireTile.Contact(wire, face.func_176734_d()));
         }
      }

      EnumFacing mount = this.mountedFace();

      for (EnumFacing tangent : EnumFacing.field_82609_l) {
         if (tangent.func_176740_k() != mount.func_176740_k()) {
            BlockPos planePos = this.field_174879_c.func_177972_a(tangent);
            if (this.field_145850_b.func_175667_e(planePos)) {
               TileEntity plane = this.field_145850_b.func_175625_s(planePos);
               if (plane instanceof WireTile && ((WireTile)plane).planePort(mount, tangent.func_176734_d()) == this && ((WireTile)plane).mask(mount) != 0) {
                  routes.add(new WireTile.Contact((WireTile)plane, mount));
               }
            }

            BlockPos cornerPos = this.field_174879_c.func_177972_a(mount).func_177972_a(tangent);
            if (this.field_145850_b.func_175667_e(cornerPos)) {
               TileEntity tile = this.field_145850_b.func_175625_s(cornerPos);
               if (tile instanceof WireTile) {
                  WireTile wire = (WireTile)tile;
                  EnumFacing wireMount = tangent.func_176734_d();
                  if (wire.cornerPort(wireMount, mount.func_176734_d()) == this && wire.mask(wireMount) != 0) {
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

         BigInteger draw = route.tile.pullItemPortPower(route.mount, this.field_174879_c, missing);
         pulled = pulled.add(draw);
         missing = missing.subtract(draw);
      }

      return pulled;
   }

   private WireTile adjacentWire(EnumFacing face) {
      if (face != null && this.field_145850_b != null && this.field_145850_b.func_175667_e(this.field_174879_c.func_177972_a(face))) {
         TileEntity tile = this.field_145850_b.func_175625_s(this.field_174879_c.func_177972_a(face));
         TileEntity host = this.field_145850_b.func_175625_s(this.field_174879_c);
         return host instanceof ItemTransfuserTile
               && ((ItemTransfuserTile)host).directPort(face) == this
               && tile instanceof WireTile
               && ((WireTile)tile).mask(face.func_176734_d()) != 0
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
         if (!stack.func_190926_b()) {
            if (this.allows(stack) && target.allows(stack)) {
               BigInteger unitCost = unitCost(stack);
               if (unitCost.signum() <= 0) {
                  this.state = "Item has no EMC value";
               } else {
                  int space = target.insertDelivery(stack.func_77946_l(), true);
                  if (space <= 0) {
                     this.state = "Receiver buffer full";
                  } else {
                     this.requestedEnergy = this.requestedEnergy.add(unitCost.multiply(BigInteger.valueOf(space)));
                     int count = this.energy.divide(unitCost).min(BigInteger.valueOf(space)).intValueExact();
                     if (count == 0) {
                        this.state = "Awaiting wire power";
                     } else {
                        ItemStack packet = stack.func_77946_l();
                        packet.func_190920_e(count);
                        int sent = target.insertDelivery(packet, false);
                        if (sent > 0) {
                           this.items.extractItem(slot, sent, false);
                           BigInteger paid = unitCost.multiply(BigInteger.valueOf(sent));
                           this.energy = this.energy.subtract(paid);
                           this.requestedEnergy = this.requestedEnergy.subtract(paid);
                           this.func_70296_d();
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
      EnumFacing mount = this.mountedFace();
      IItemHandler inventory = this.inventoryAt(mount);
      BlockPos support = this.field_174879_c.func_177972_a(mount);
      if (inventory == null && this.field_145850_b.func_175667_e(support) && this.field_145850_b.func_175625_s(support) != null) {
         return 0;
      } else {
         if (inventory == null && mount != EnumFacing.DOWN) {
            inventory = this.inventoryAt(EnumFacing.DOWN);
         }

         if (inventory == null) {
            inventory = this.items;
         }

         return stack.func_190916_E() - ItemHandlerHelper.insertItemStacked(inventory, stack, simulate).func_190916_E();
      }
   }

   private void eject() {
      EnumFacing mount = this.mountedFace();
      if (!this.ejectTo(mount) && mount != EnumFacing.DOWN) {
         this.ejectTo(EnumFacing.DOWN);
      }
   }

   private boolean ejectTo(EnumFacing face) {
      IItemHandler handler = this.inventoryAt(face);
      if (handler == null) {
         return false;
      } else {
         boolean moved = false;

         for (int slot = 0; slot < this.items.getSlots(); slot++) {
            ItemStack stack = this.items.getStackInSlot(slot);
            if (!stack.func_190926_b()) {
               int sent = stack.func_190916_E() - ItemHandlerHelper.insertItemStacked(handler, stack.func_77946_l(), false).func_190916_E();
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
               if (!offered.func_190926_b()) {
                  if (this.allows(offered) && target.allows(offered)) {
                     BigInteger cost = unitCost(offered);
                     if (cost.signum() <= 0) {
                        this.state = "Item has no EMC value";
                     } else {
                        int space = target.insertDelivery(offered.func_77946_l(), true);
                        if (space == 0) {
                           this.state = "Destination full";
                        } else {
                           int count = this.energy.divide(cost).min(BigInteger.valueOf(space)).intValueExact();
                           if (count == 0) {
                              this.requestedEnergy = this.requestedEnergy.max(cost.multiply(BigInteger.valueOf((long)space * batches)));
                              this.state = "Awaiting wire power";
                           } else {
                              ItemStack pulled = source.extractItem(slot, count, false);
                              if (!pulled.func_190926_b()) {
                                 batches--;
                                 int sent = target.insertDelivery(pulled.func_77946_l(), false);
                                 BigInteger paid = cost.multiply(BigInteger.valueOf(sent));
                                 this.energy = this.energy.subtract(paid);
                                 this.requestedEnergy = this.requestedEnergy.subtract(paid).max(BigInteger.ZERO);
                                 spent = spent.add(paid);
                                 delivered += sent;
                                 this.func_70296_d();
                                 ItemStack remaining = pulled.func_77946_l();
                                 remaining.func_190918_g(sent);
                                 if (remaining.func_190926_b()) {
                                    continue;
                                 }

                                 remaining = source.insertItem(slot, remaining, false);
                                 remaining = ItemHandlerHelper.insertItemStacked(this.items, remaining, false);
                                 if (!remaining.func_190926_b()) {
                                    ItemTransfuserBlock.func_180635_a(this.field_145850_b, this.field_174879_c, remaining);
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

   EnumFacing mountedFace() {
      EnumFacing mount = (EnumFacing)this.field_145850_b.func_180495_p(this.field_174879_c).func_177229_b(ItemTransfuserBlock.MOUNT);
      return this.secondary ? mount.func_176734_d() : mount;
   }

   private IItemHandler inventoryAt(EnumFacing face) {
      BlockPos next = this.field_174879_c.func_177972_a(face);
      if (!this.field_145850_b.func_175667_e(next)) {
         return null;
      } else {
         TileEntity tile = this.field_145850_b.func_175625_s(next);
         if (tile != null && !(tile instanceof ItemTransfuserTile)) {
            IItemHandler handler = (IItemHandler)tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face.func_176734_d());
            if (handler != null) {
               return handler;
            } else if (tile instanceof ISidedInventory) {
               return new SidedInvWrapper((ISidedInventory)tile, face.func_176734_d());
            } else {
               return tile instanceof IInventory ? new InvWrapper((IInventory)tile) : null;
            }
         } else {
            return null;
         }
      }
   }

   private void pulse() {
      if (this.field_145850_b instanceof WorldServer) {
         ((WorldServer)this.field_145850_b)
            .func_175739_a(
               EnumParticleTypes.CRIT_MAGIC,
               this.field_174879_c.func_177958_n() + 0.5,
               this.field_174879_c.func_177956_o() + 0.5,
               this.field_174879_c.func_177952_p() + 0.5,
               9,
               0.18,
               0.18,
               0.18,
               0.12,
               new int[0]
            );
      }
   }

   private static BigInteger unitCost(ItemStack stack) {
      if (!emcUnavailable && (getEmcValue != null || Loader.isModLoaded("projecte"))) {
         try {
            if (getEmcValue == null) {
               getEmcProxy = Class.forName("moze_intel.projecte.api.ProjectEAPI").getMethod("getEMCProxy");
               getEmcValue = Class.forName("moze_intel.projecte.api.proxy.IEMCProxy").getMethod("getValue", ItemStack.class);
            }

            ItemStack unit = stack.func_77946_l();
            unit.func_190920_e(1);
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

   public BigInteger receiveWide(EnumFacing side, BigInteger amount, boolean simulate) {
      if (side == null) {
         return BigInteger.ZERO;
      } else {
         ItemTransfuserTile port = this.directPort(side);
         return port != null && port.adjacentWire(side) != null ? port.acceptWirePower(amount, simulate) : BigInteger.ZERO;
      }
   }

   BigInteger acceptWirePower(BigInteger amount, boolean simulate) {
      if (this.field_145850_b == null || this.field_145850_b.field_72995_K || amount.signum() <= 0) {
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
      if (!this.func_145837_r() && this.field_145850_b != null && this.field_145850_b.func_175667_e(this.field_174879_c)) {
         TileEntity host = this.field_145850_b.func_175625_s(this.field_174879_c);
         return host == this || host instanceof ItemTransfuserTile && ((ItemTransfuserTile)host).opposite == this;
      } else {
         return false;
      }
   }

   private BigInteger storeWirePower(BigInteger amount, boolean simulate) {
      BigInteger accepted = amount.min(this.requestedEnergy.subtract(this.energy)).max(BigInteger.ZERO);
      if (!simulate && accepted.signum() > 0) {
         this.energy = this.energy.add(accepted);
         this.func_70296_d();
      }

      return accepted;
   }

   public long receiveLong(EnumFacing side, long amount, boolean simulate) {
      return this.receiveWide(side, BigInteger.valueOf(amount), simulate).longValueExact();
   }

   public long extractLong(EnumFacing side, long amount, boolean simulate) {
      return 0L;
   }

   public BigInteger extractWide(EnumFacing side, BigInteger amount, boolean simulate) {
      return BigInteger.ZERO;
   }

   public boolean hasCapability(Capability<?> capability, EnumFacing side) {
      return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && (this.opposite == null || side != null && this.directPort(side) != null)
         || super.hasCapability(capability, side);
   }

   public <T> T getCapability(Capability<T> capability, EnumFacing side) {
      if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && !this.secondary && this.opposite != null && side != null) {
         ItemTransfuserTile port = this.directPort(side);
         return (T)(port == null ? null : CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(port.automation));
      } else {
         return (T)(capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && this.opposite == null
            ? CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.automation)
            : super.getCapability(capability, side));
      }
   }

   public NBTTagCompound func_189515_b(NBTTagCompound tag) {
      super.func_189515_b(tag);
      tag.func_74782_a("Items", this.items.serializeNBT());
      tag.func_74773_a("Energy", this.energy.toByteArray());
      if (this.destination != null) {
         tag.func_74772_a("Receiver", this.destination.func_177986_g());
      }

      tag.func_74757_a("Intake", this.intake);
      if (this.destinationMount != null) {
         tag.func_74774_a("ReceiverMount", (byte)this.destinationMount.func_176745_a());
      }

      if (this.opposite != null) {
         tag.func_74782_a("Opposite", this.opposite.func_189515_b(new NBTTagCompound()));
      }

      tag.func_74774_a("Filter", (byte)this.filterMode);
      NBTTagList filters = new NBTTagList();

      for (ItemStack rule : this.rules) {
         filters.func_74742_a(rule.func_77955_b(new NBTTagCompound()));
      }

      tag.func_74782_a("Rules", filters);
      return tag;
   }

   public void func_145839_a(NBTTagCompound tag) {
      super.func_145839_a(tag);
      this.items.deserializeNBT(tag.func_74775_l("Items"));
      byte[] charge = tag.func_74770_j("Energy");
      this.energy = charge.length == 0 ? BigInteger.ZERO : new BigInteger(charge).max(BigInteger.ZERO).min(MAX_TRANSFER);
      this.destination = tag.func_74764_b("Receiver") ? BlockPos.func_177969_a(tag.func_74763_f("Receiver")) : null;
      this.intake = tag.func_74764_b("Intake") ? tag.func_74767_n("Intake") : this.destination != null;
      this.destinationMount = tag.func_74764_b("ReceiverMount") ? EnumFacing.func_82600_a(tag.func_74771_c("ReceiverMount")) : null;
      if (tag.func_74764_b("Opposite")) {
         if (this.opposite == null) {
            this.opposite = new ItemTransfuserTile();
            this.opposite.secondary = true;
         }

         this.opposite.func_145839_a(tag.func_74775_l("Opposite"));
         if (this.field_145850_b != null) {
            this.opposite.func_145834_a(this.field_145850_b);
         }
      } else {
         this.opposite = null;
      }

      this.filterMode = Math.max(0, Math.min(2, tag.func_74771_c("Filter")));
      this.rules.clear();
      NBTTagList filters = tag.func_150295_c("Rules", 10);

      for (int i = 0; i < Math.min(32, filters.func_74745_c()); i++) {
         ItemStack rule = new ItemStack(filters.func_150305_b(i));
         this.rules.add(rule);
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
}
