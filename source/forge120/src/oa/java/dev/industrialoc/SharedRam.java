package dev.industrialoc;

import net.minecraft.nbt.CompoundTag;

import java.util.Arrays;
import li.cil.oc.api.Network;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.Environment;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;

public final class SharedRam implements Environment {
   private final IndustrialCase parent;
   private final Node node;
   private byte[] memory = new byte[0];
   private byte[] job;
   private byte[] result;
   private boolean claimed;
   private int ticket;

   SharedRam(IndustrialCase parent) {
      this.parent = parent;
      this.node = Network.newNode(this, Visibility.Network).withComponent("shared_ram", Visibility.Neighbors).create();
   }

   void resize(int bytes) {
      if (bytes != this.memory.length) {
         this.memory = Arrays.copyOf(this.memory, bytes);
      }
   }

   CompoundTag saveMailbox() {
      CompoundTag tag = new CompoundTag();
      if (this.job != null) {
         tag.putByteArray("Job", (byte[])this.job.clone());
      }

      if (this.result != null) {
         tag.putByteArray("Result", (byte[])this.result.clone());
      }

      tag.putBoolean("Claimed", this.claimed);
      tag.putInt("Ticket", this.ticket);
      return tag;
   }

   void loadMailbox(CompoundTag tag) {
      this.job = tag.contains("Job", 7) ? tag.getByteArray("Job") : null;
      this.result = tag.contains("Result", 7) ? tag.getByteArray("Result") : null;
      this.claimed = this.job != null && tag.getBoolean("Claimed");
      this.ticket = tag.getInt("Ticket");
   }

   byte[] save() {
      return (byte[])this.memory.clone();
   }

   void load(byte[] data) {
      this.memory = Arrays.copyOf(data, Math.min(data.length, 2097152));
   }

   public Node node() {
      return this.node;
   }

   public void onConnect(Node neighbor) {
   }

   public void onDisconnect(Node neighbor) {
   }

   public void onMessage(Message message) {
   }

   private void checkOwner(Context context) {
      if (this.parent.vmIndex(context) < 0) {
         throw new IllegalArgumentException("This VM does not own the memory pool.");
      }
   }

   @Callback(doc = "function():number -- Size of the shared byte region.")
   public Object[] size(Context context, Arguments args) {
      this.checkOwner(context);
      return new Object[]{this.memory.length};
   }

   @Callback(doc = "function(offset:number, length:number):string")
   public Object[] read(Context context, Arguments args) {
      this.checkOwner(context);
      int offset = args.checkInteger(0);
      int length = args.checkInteger(1);
      this.checkRange(offset, length);
      return new Object[]{Arrays.copyOfRange(this.memory, offset, offset + length)};
   }

   @Callback(doc = "function(offset:number, bytes:string):boolean")
   public Object[] write(Context context, Arguments args) {
      this.checkOwner(context);
      int offset = args.checkInteger(0);
      byte[] data = args.checkByteArray(1);
      this.checkRange(offset, data.length);
      System.arraycopy(data, 0, this.memory, offset, data.length);
      this.parent.setChanged();
      return new Object[]{true};
   }

   private void checkRange(int offset, int length) {
      if (offset < 0 || length < 0 || length > 65536 || offset > this.memory.length - length) {
         throw new IllegalArgumentException("Shared RAM access out of range.");
      }
   }

   @Callback(doc = "function(payload:string):boolean -- VM A posts one job.")
   public Object[] submit(Context context, Arguments args) {
      if (this.parent.vmIndex(context) == 0 && this.memory.length != 0 && this.job == null && !this.claimed && this.result == null) {
         byte[] data = args.checkByteArray(0);
         this.checkRange(0, data.length);
         this.job = (byte[])data.clone();
         this.ticket = this.ticket == Integer.MAX_VALUE ? 1 : this.ticket + 1;
         return new Object[]{true};
      } else {
         return new Object[]{false};
      }
   }

   @Callback(doc = "function():string,number -- VM B claims the next job.")
   public Object[] take(Context context, Arguments args) {
      if (this.parent.vmIndex(context) == 1 && this.job != null && !this.claimed) {
         this.claimed = true;
         return new Object[]{this.job.clone(), this.ticket};
      } else {
         return new Object[]{null};
      }
   }

   @Callback(doc = "function(ticket:number, result:string):boolean -- VM B posts a job result.")
   public Object[] complete(Context context, Arguments args) {
      if (this.parent.vmIndex(context) == 1 && this.claimed && args.checkInteger(0) == this.ticket) {
         byte[] data = args.checkByteArray(1);
         this.checkRange(0, data.length);
         this.result = (byte[])data.clone();
         this.claimed = false;
         this.job = null;
         return new Object[]{true};
      } else {
         return new Object[]{false};
      }
   }

   @Callback(doc = "function():string -- VM A collects a completed job.")
   public Object[] poll(Context context, Arguments args) {
      if (this.parent.vmIndex(context) == 0 && this.result != null) {
         byte[] data = this.result;
         this.result = null;
         return new Object[]{data};
      } else {
         return new Object[]{null};
      }
   }

   @Callback(doc = "function():boolean -- VM A clears the job and any unread result.")
   public Object[] cancel(Context context, Arguments args) {
      if (this.parent.vmIndex(context) != 0) {
         return new Object[]{false};
      } else {
         this.job = null;
         this.result = null;
         this.claimed = false;
         return new Object[]{true};
      }
   }
}
