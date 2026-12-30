package dev.industrialoc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;

import li.cil.oc.api.network.Node;
import li.cil.oc.server.component.FileSystem;

import scala.Option;

final class RackFloppy {
   final FloppyVolume volume = new FloppyVolume();

   Node media(RackBlade blade) {
      for (BlockPos p : FireWire.devices(blade)) {
         BlockEntity tile = blade.rack.getLevel().getBlockEntity(p);
         if (tile instanceof OcFloppyTray var10000) {
            DriveSounds.source(blade.vm, (OcFloppyTray)tile, true);
            Option<Node> medium = var10000.filesystemNode();
            if (medium.isDefined()) {
               return (Node)medium.get();
            }
         }
      }

      return null;
   }

   byte[] refresh(RackBlade b) {
      return this.volume.snapshot(this.media(b));
   }

   int commit(RackBlade b, int cmd, byte[] data) {
      Node expected = this.volume.identity();
      Node now = this.media(b);
      if (cmd == 1 && now != null && now == expected && this.volume.writable()) {
         try {
            FloppyVolume.writeFile(((FileSystem)now.host()).fileSystem(), data);
         } catch (Exception var7) {
            return -2;
         }
      } else if (cmd != 6) {
         return -1;
      }

      this.volume.invalidate();
      b.vm.floppy = this.refresh(b);
      return 1;
   }
}
