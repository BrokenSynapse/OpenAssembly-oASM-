package dev.industrialoc;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;

public final class NativeTray extends TileEntity implements RecordDeck.Port, ITickable {
   private final RecordDeck audio = new RecordDeck();
   ItemStack disc = ItemStack.field_190927_a;
   boolean open;

   @Override
   public RecordDeck deck() {
      return this.audio;
   }

   @Override
   public void setDoorOpen(boolean value) {
      this.open = value;
      this.func_70296_d();
   }

   @Override
   public boolean doorOpen() {
      return this.open;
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
      this.open = false;
      this.audio.sync(this);
   }

   public NBTTagCompound func_189515_b(NBTTagCompound n) {
      super.func_189515_b(n);
      n.func_74782_a("Audio", this.audio.save());
      n.func_74782_a("Disc", this.disc.func_77955_b(new NBTTagCompound()));
      n.func_74757_a("TrayOpen", this.open);
      return n;
   }

   public void func_145839_a(NBTTagCompound n) {
      super.func_145839_a(n);
      this.audio.load(n.func_74775_l("Audio"));
      this.disc = new ItemStack(n.func_74775_l("Disc"));
      this.open = n.func_74767_n("TrayOpen");
   }
}
