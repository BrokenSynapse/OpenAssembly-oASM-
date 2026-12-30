package dev.industrialoc;

import java.io.IOException;
import li.cil.oc.api.Network;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.prefab.TileEntityEnvironment;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.ITickable;

public final class OpticalTray extends TileEntityEnvironment implements RecordDeck.Port, ITickable {
   private final RecordDeck audio = new RecordDeck();
   boolean trayOpen;
   ItemStack disc = ItemStack.field_190927_a;

   @Override
   public RecordDeck deck() {
      return this.audio;
   }

   @Override
   public void setDoorOpen(boolean value) {
      this.trayOpen = value;
      this.func_70296_d();
   }

   @Override
   public boolean doorOpen() {
      return this.trayOpen;
   }

   public void func_73660_a() {
      this.audio.tick(this);
   }

   public void onChunkUnload() {
      if (this.field_145850_b != null && !this.field_145850_b.field_72995_K) {
         AudioWire.silence(this, this.audio);
      }

      super.onChunkUnload();
   }

   public void func_145843_s() {
      if (this.field_145850_b != null && !this.field_145850_b.field_72995_K) {
         AudioWire.silence(this, this.audio);
      }

      super.func_145843_s();
   }

   public SPacketUpdateTileEntity func_189518_D_() {
      return new SPacketUpdateTileEntity(this.field_174879_c, 0, this.audio.save());
   }

   public void onDataPacket(NetworkManager manager, SPacketUpdateTileEntity pkt) {
      this.audio.load(pkt.func_148857_g());
   }

   @Override
   public ItemStack medium() {
      return this.disc;
   }

   @Override
   public void medium(ItemStack stack) {
      this.audio.reset();
      this.disc = stack;
      this.trayOpen = false;
      this.audio.sync(this);
   }

   public OpticalTray() {
      this.node = Network.newNode(this, Visibility.Network).withComponent("cdrom").create();
   }

   @Callback(doc = "function():number,number,number -- Logical free bytes, remaining recordable bytes, total bytes.")
   public Object[] space(Context context, Arguments args) {
      try {
         MDisc state = MDisc.inspect(this.disc);
         return new Object[]{state.logicalFree(), state.recordable(), state.capacity};
      } catch (IOException var4) {
         return new Object[]{null, var4.getMessage()};
      }
   }

   public void func_145839_a(NBTTagCompound tag) {
      super.func_145839_a(tag);
      this.audio.load(tag.func_74775_l("Audio"));
      this.trayOpen = tag.func_74767_n("TrayOpen");
      this.disc = new ItemStack(tag.func_74775_l("Disc"));
   }

   public NBTTagCompound func_189515_b(NBTTagCompound tag) {
      super.func_189515_b(tag);
      tag.func_74782_a("Audio", this.audio.save());
      tag.func_74757_a("TrayOpen", this.trayOpen);
      tag.func_74782_a("Disc", this.disc.func_77955_b(new NBTTagCompound()));
      return tag;
   }
}
