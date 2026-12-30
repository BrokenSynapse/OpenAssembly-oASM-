package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;

public final class NativePanel extends TileEntity implements ITickable, RackVideo.Receiver {
   final RackVideo signal = new RackVideo();

   @Override
   public RackVideo video() {
      return this.signal;
   }

   public void func_73660_a() {
      if (!this.field_145850_b.field_72995_K) {
         this.signal.tick(this);
      }
   }

   public NBTTagCompound func_189517_E_() {
      NBTTagCompound n = super.func_189517_E_();
      n.func_74782_a("Video", this.signal.pixels.packet());
      return CrtDesk.update(n, this);
   }

   public void handleUpdateTag(NBTTagCompound n) {
      CrtDesk.receive(this, n);
      super.handleUpdateTag(n);
      this.signal.pixels.receive(n.func_74775_l("Video"));
   }

   public void onDataPacket(NetworkManager m, SPacketUpdateTileEntity p) {
      if (!CrtDesk.receive(this, p.func_148857_g())) {
         this.signal.pixels.receive(p.func_148857_g());
      }
   }

   public SPacketUpdateTileEntity func_189518_D_() {
      return new SPacketUpdateTileEntity(this.func_174877_v(), 0, this.func_189517_E_());
   }
}
