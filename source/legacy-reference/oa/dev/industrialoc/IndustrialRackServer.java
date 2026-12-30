package dev.industrialoc;

import java.util.EnumSet;
import li.cil.oc.api.component.RackBusConnectable;
import li.cil.oc.api.component.RackMountable;
import li.cil.oc.api.internal.Rack;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.util.StateAware.State;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;

final class IndustrialRackServer implements RackMountable {
   final IndustrialCase computer = new IndustrialCase();
   private final Rack rack;
   private final int slot;
   private int status = -1;

   IndustrialRackServer(Rack rack, int slot, ItemStack board) {
      this.rack = rack;
      this.slot = slot;
      this.computer.func_145834_a(rack.world());
      this.computer.func_174878_a(((TileEntity)rack).func_174877_v());
      this.computer.inventory().setStackInSlot(0, board);
   }

   boolean accessible(EntityPlayer player) {
      return this.rack.func_70300_a(player) && this.rack.getMountable(this.slot) == this;
   }

   public boolean onActivate(EntityPlayer player, EnumHand hand, ItemStack held, float x, float y) {
      if (!this.rack.world().field_72995_K && this.accessible(player)) {
         BlockPos pos = this.computer.func_174877_v();
         player.openGui(IndustrialOC.instance, this.slot + 1, this.rack.world(), pos.func_177958_n(), pos.func_177956_o(), pos.func_177952_p());
      }

      return true;
   }

   public Node node() {
      return this.computer.node();
   }

   public boolean canUpdate() {
      return true;
   }

   public void update() {
      if (!this.rack.world().field_72995_K && this.node().network() != null) {
         this.computer.updateHardware();
         int now = this.computer.statusBits();
         if (now != this.status) {
            this.status = now;
            this.rack.markChanged(this.slot);
         }
      }
   }

   public void load(NBTTagCompound tag) {
      this.computer.loadMachines(tag);
   }

   public void save(NBTTagCompound tag) {
      this.computer.populateBoard();
      this.computer.saveMachines(tag);
   }

   public void onConnect(Node node) {
   }

   public void onDisconnect(Node node) {
   }

   public void onMessage(Message message) {
   }

   public int getConnectableCount() {
      return this.computer.rackPorts().size();
   }

   public RackBusConnectable getConnectableAt(int index) {
      return this.computer.rackPorts().get(index);
   }

   public EnumSet<State> getCurrentState() {
      return EnumSet.of(this.computer.running() ? State.IsWorking : State.CanWork);
   }

   public NBTTagCompound getData() {
      NBTTagCompound tag = new NBTTagCompound();
      tag.func_74757_a("isRunning", this.computer.running());
      return tag;
   }

   static final class BoardDriver extends HardwareDrivers.PartDriver {
      BoardDriver() {
         super(IndustrialOC.BOARD, "rack_mountable");
      }

      @Override
      public ManagedEnvironment createEnvironment(ItemStack stack, EnvironmentHost host) {
         if (!(host instanceof Rack rack)) {
            return null;
         } else {
            for (int i = 0; i < rack.func_70302_i_(); i++) {
               if (rack.func_70301_a(i) == stack) {
                  return new IndustrialRackServer(rack, i, stack);
               }
            }

            return null;
         }
      }
   }
}
