package dev.industrialoc;

import java.io.IOException;
import java.nio.file.Path;
import li.cil.oc.api.network.Node;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

final class OpticalPort {
   private OpticalPort.View cached = OpticalPort.View.EMPTY;

   OpticalPort.View view(IndustrialCase host) {
      RecordDeck.Port tray = null;

      for (BlockPos pos : FireWire.devices(host.func_145831_w(), host.func_174877_v())) {
         Object tile = host.func_145831_w().func_175625_s(pos);
         if (tile instanceof RecordDeck.Port) {
            tray = (RecordDeck.Port)tile;
            break;
         }
      }

      if (tray == null) {
         for (EnumFacing face : EnumFacing.values()) {
            TileEntity tile = host.func_145831_w().func_175625_s(host.func_174877_v().func_177972_a(face));
            if (tile instanceof OpticalTray) {
               tray = (OpticalTray)tile;
               break;
            }
         }
      }

      Node node = host.node();
      if (tray == null && node != null && node.network() != null) {
         for (Node n : node.reachableNodes()) {
            if (n.host() instanceof OpticalTray && (tray == null || n.address().compareTo(((OpticalTray)tray).node().address()) < 0)) {
               tray = (OpticalTray)n.host();
            }
         }
      }

      if (tray == null) {
         OpticalPort.View var17 = this.cached = OpticalPort.View.EMPTY;
         DriveSounds.source(host.wasm, var17.tray, false);
         return var17;
      } else if (tray == this.cached.tray && tray.medium() == this.cached.item && tray.doorOpen() == this.cached.open) {
         OpticalPort.View var16 = this.cached;
         DriveSounds.source(host.wasm, this.cached.tray, false);
         return var16;
      } else {
         OpticalPort.View var15;
         try {
            var15 = this.cached = new OpticalPort.View(
               tray,
               tray.medium(),
               !tray.medium().func_190926_b() && !(tray.medium().func_77973_b() instanceof ItemRecord) ? MDisc.inspect(tray.medium()) : null,
               !tray.doorOpen() && MDisc.readable(tray.medium()) ? InstallationCD.imageBytes(IndustrialOC.media(tray.medium())) : new byte[0]
            );
         } catch (IOException var8) {
            var15 = this.cached = OpticalPort.View.EMPTY;
            DriveSounds.source(host.wasm, var15.tray, false);
            return var15;
         }

         DriveSounds.source(host.wasm, var15.tray, false);
         return var15;
      }
   }

   int apply(IndustrialCase host, OpticalPort.View previous, int op, byte[] data) {
      OpticalPort.View now = this.view(host);
      if (now.tray == null || now != previous) {
         return -1;
      } else if (op != 4 && op != 5) {
         if (now.present && now.item.func_77973_b() != IndustrialOC.DEVKIT_CD && now.item.func_77973_b() != IndustrialOC.STITCH_CD) {
            try {
               if (op == 3) {
                  now.tray.medium(MDisc.stack(now.usage.clear(), ""));
               } else {
                  MDisc next = now.usage.append(data.length);
                  Path folder = InstallationCD.mediaFolder().resolve("recordings");
                  now.tray.medium(MDisc.stack(next, MDisc.archive(data, folder)));
               }

               ((TileEntity)now.tray).func_70296_d();
               return 1;
            } catch (IOException var8) {
               return -2;
            }
         } else {
            return -1;
         }
      } else {
         now.tray.setDoorOpen(op == 4);
         ((TileEntity)now.tray).func_70296_d();
         return 1;
      }
   }

   static final class View extends MediaView {
      static final OpticalPort.View EMPTY = new OpticalPort.View(null, ItemStack.field_190927_a, null, new byte[0]);
      final RecordDeck.Port tray;
      final ItemStack item;

      View(RecordDeck.Port tray, ItemStack item, MDisc usage, byte[] bytes) {
         super(tray != null, tray != null && tray.doorOpen(), usage, bytes);
         this.tray = tray;
         this.item = item;
      }
   }
}
