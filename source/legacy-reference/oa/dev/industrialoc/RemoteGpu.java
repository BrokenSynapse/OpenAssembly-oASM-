package dev.industrialoc;

import li.cil.oc.api.Network;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.Component;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.network.ManagedPeripheral;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;
import net.minecraft.nbt.NBTTagCompound;

public final class RemoteGpu implements ManagedEnvironment, ManagedPeripheral {
   private final ManagedEnvironment card;
   private final Component original;
   private final Component proxy;

   RemoteGpu(ManagedEnvironment card) {
      this.card = card;
      this.original = (Component)card.node();
      this.proxy = (Component)Network.newNode(this, Visibility.Network).withComponent("gpu", Visibility.Network).create();
   }

   void connectCard() {
      this.proxy.connect(this.original);
   }

   public Node node() {
      return this.proxy;
   }

   public void onConnect(Node node) {
   }

   public void onDisconnect(Node node) {
      if (node == this.proxy) {
         this.original.remove();
      }
   }

   public void onMessage(Message message) {
   }

   public boolean canUpdate() {
      return this.card.canUpdate();
   }

   public void update() {
      this.card.update();
   }

   public String[] methods() {
      return this.original.methods().toArray(new String[0]);
   }

   public Object[] invoke(String method, Context context, Arguments args) throws Exception {
      return this.original.invoke(method, context, args.toArray());
   }

   public void load(NBTTagCompound tag) {
      this.card.load(tag);
      if (tag.func_150297_b("IndustrialProxy", 10)) {
         this.proxy.load(tag.func_74775_l("IndustrialProxy"));
      }
   }

   public void save(NBTTagCompound tag) {
      this.card.save(tag);
      NBTTagCompound address = new NBTTagCompound();
      this.proxy.save(address);
      tag.func_74782_a("IndustrialProxy", address);
   }
}
