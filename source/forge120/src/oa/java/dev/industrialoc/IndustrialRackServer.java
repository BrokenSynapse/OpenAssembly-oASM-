package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.EnumSet;
import li.cil.oc.api.component.RackBusConnectable;
import li.cil.oc.api.component.RackMountable;
import li.cil.oc.api.internal.Rack;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.util.StateAware.State;

final class IndustrialRackServer implements RackMountable {
   final IndustrialCase computer;
   private final Rack rack;
   private final int slot;
   private int status = -1;

   IndustrialRackServer(Rack rack, int slot, ItemStack board) {
      this.rack = rack;
      this.slot = slot;
      this.computer=new IndustrialCase(((BlockEntity)rack).getBlockPos(),IndustrialOC.CASE.defaultBlockState());
      this.computer.setLevel(rack.getEnvironmentLevel());

      this.computer.inventory().setStackInSlot(0, board);
   }

   boolean accessible(Player player) {
      return this.rack.stillValid(player) && this.rack.getMountable(this.slot) == this;
   }

   public boolean onActivate(Player player, InteractionHand hand, ItemStack held, float x, float y) {
      if (!this.rack.getEnvironmentLevel().isClientSide && this.accessible(player)) {
         BlockPos pos = this.computer.getBlockPos();
         ComputerMenus.open(player, this.slot + 1, this.rack.getEnvironmentLevel(), pos.getX(), pos.getY(), pos.getZ());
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
      if (!this.rack.getEnvironmentLevel().isClientSide && this.node().network() != null) {
         this.computer.updateHardware();
         int now = this.computer.statusBits();
         if (now != this.status) {
            this.status = now;
            this.rack.markChanged(this.slot);
         }
      }
   }

   public void loadData(CompoundTag tag) {
      this.computer.loadMachines(tag);
   }

   public void saveData(CompoundTag tag) {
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

   public CompoundTag getData() {
      CompoundTag tag = new CompoundTag();
      tag.putBoolean("isRunning", this.computer.running());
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
            for (int i = 0; i < rack.getContainerSize(); i++) {
               if (rack.getItem(i) == stack) {
                  return new IndustrialRackServer(rack, i, stack);
               }
            }

            return null;
         }
      }
   }
}
