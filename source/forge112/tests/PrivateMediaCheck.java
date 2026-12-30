package dev.industrialoc;

import io.netty.buffer.Unpooled;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Optional test with local media. Exercise the game menus and wire format
 * using a simulated server with two floppies or a CD-RW. */
public class PrivateMediaCheck {
   public static void main(String[] args) throws Exception {
      for (boolean cd : new boolean[]{false, true}) {
         if (args.length == 1 || args[1].equals("doom")) play(Path.of(args[0]), true, cd);
         if (args.length == 1 || args[1].equals("quake")) play(Path.of(args[0]), false, cd);
      }
   }

   static void play(Path source, boolean doom, boolean cd) throws Exception {
      GameLaunch game = doom ? DoomLaunch.DEFAULT : QuakeLaunch.ID1;
      var app = game.app();
      var machine = UUID.randomUUID();
      var grant = new ClientGrant(UUID.randomUUID(), machine, 123, app.id(), ClientGrant.START, 3, 768000000, 62000000, 4800000);
      grant.diskReady = true;
      var root = Files.createTempDirectory("oa-media-check");
      PlayerAssets.Image image = doom
         ? DoomWad.load(DoomWad.inputs(source, DoomLaunch.DEFAULT), DoomLaunch.DEFAULT)
         : QuakePak.load(QuakePak.inputs(source, QuakeLaunch.ID1), QuakeLaunch.ID1);
      var disk = PlayerAssets.empty(root, UUID.randomUUID(), machine, game, image);
      disk.copy(image.data(), 0, image.data().length);
      var worker = new ClientWorker(app, null, () -> disk);
      worker.floppy = new GameMedia.Client();
      var assembly = new GameMedia.Assembly();
      String[] ids = {UUID.randomUUID().toString(), UUID.randomUUID().toString()};
      var bays = new ByteArrayOutputStream();
      int first = cd ? 2 : 3;
      for (int i = 0; i < (cd ? 1 : ids.length); i++) {
         bays.write(first+i);
         bays.write(cd ? 3 : i);
         bays.write(2);
         bays.writeBytes(ids[i].getBytes(StandardCharsets.US_ASCII));
      }
      byte[] save = null;
      int loaded = 0, frames = 0, seq = -1;
      try {
         worker.input(3);
         for (int step = 0; step < 1600 && frames < (doom ? 180 : 100); step++) {
            worker.step(grant);
            assert !worker.finished;
            worker.floppy.send(grant.token, part -> {
               var buffer = Unpooled.buffer();
               part.toBytes(buffer);
               var fragment = new GameMedia.Part();
               fragment.fromBytes(buffer);
               buffer.release();
               assembly.accept(fragment);
            });
            if (assembly.complete()) {
               var r = GameMedia.validate(assembly.request, app);
               assembly.request = null;
               var reply = new GameMedia.Result();
               reply.serial = assembly.serial;
               reply.token = grant.token;
               System.out.println(game+" frame "+frames+" op "+r.op()+" /"+r.id()+" size "+r.bytes().length);
               if (r.op() != 6) assert r.path().startsWith(ids[r.id()-first] + "/");
               switch (r.op()) {
                  case 6 -> reply.data = bays.toByteArray();
                  case 7 -> {
                     reply.data = new byte[(doom ? 6 : 21)*64];
                     if (save != null) System.arraycopy(save, 0, reply.data, 0, 64);
                  }
                  case 9 -> {
                     assert r.id() == (cd ? 2 : doom ? 3 : 4);
                     save = r.bytes();
                  }
                  case 8 -> {
                     assert save != null && loaded == r.offset();
                     reply.data = Arrays.copyOfRange(save, loaded, Math.min(loaded+16384, save.length));
                     loaded += reply.data.length;
                  }
                  default -> throw new AssertionError();
               }
               reply.status = reply.data.length;
               var buffer = Unpooled.buffer();
               reply.toBytes(buffer);
               var decoded = new GameMedia.Result();
               decoded.fromBytes(buffer);
               buffer.release();
               worker.floppy.receive(decoded);
            }
            var pixels = worker.view(null);
            if (pixels != null && pixels.revision != seq) {
               seq = pixels.revision;
               frames++;
               int key = doom ? switch (frames) {
                  case 5,45,53,61,106,120,153 -> 28;
                  case 90 -> 60;
                  case 97 -> 205;
                  case 113 -> 30;
                  case 140 -> 61;
                  default -> 0;
               } : switch (frames) {
                  case 22 -> 60;
                  case 29 -> 203;
                  case 36,70 -> 28;
                  case 55 -> 61;
                  default -> 0;
               };
               if (key != 0) worker.key((char)(key == 30 ? 'a' : key == 28 ? 13 : 0), key);
            }
            Thread.sleep(9);
         }
         System.out.println(game+" frames="+frames+" loaded="+loaded+" GPU span batches="+worker.compute.indexedBatches+" GPU triangle frames="+worker.compute.triangleBatches);
         assert save != null && loaded == save.length;
      } finally {
         worker.close();
         try (var files = Files.walk(root)) {
            for (var f : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(f);
         }
      }
   }
}
