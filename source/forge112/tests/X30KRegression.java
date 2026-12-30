package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;

/** Run with -ea and the packaged resources on the class path. */
public final class X30KRegression {
   static final BootDrive.Model X = BootDrive.Model.X30K;
   static final int K = 1024, PAGE = 4096, CACHE = 64*K;
   static final long NOW = 1_000_000_000L;

   static void profiles() {
      assert BootDrive.Model.SSD.ordinal() == 2 && X.ordinal() == 3;
      assert FastIo.seekNanos(X) == 1_266_667L;
      for (int p = 0; p <= 6; p++) {
         double factor = p == 2 || p == 3 || p == 5 ? 3 : 6;
         assert FastIo.rate(X,p) == factor * FastIo.rate(BootDrive.Model.VELOCIREX,p);
      }
      assert FastIo.writeBurst(X,4) == 4 * CACHE && FastIo.burstRate(X) == 1792;
      long total = 0;
      for (int i = 0; i < 2_000_000; i++) {
         long wait = Math.min(Magtech.rotation(i,512,0), Magtech.rotation(i,512,1));
         assert wait >= 0 && wait < 1_000_000;
         total += wait;
      }
      assert total / 2_000_000.0 == 499999.5;
   }

   static void cache() {
      Magtech drive = new Magtech(1);
      assert !drive.contains(0,1);
      var write = drive.access(0,CACHE,true,1,NOW);
      assert write.nanos() == Magtech.transferTime(CACHE,1792);
      assert drive.contains(0,CACHE);
      var hit = drive.access(0,PAGE,false,2,NOW+write.nanos());
      assert hit.mechanical() == 0 && hit.nanos() == Magtech.transferTime(PAGE,1792);
      var spill = drive.access(CACHE,PAGE,true,6,NOW+write.nanos());
      assert spill.nanos() == Magtech.transferTime(PAGE,FastIo.rate(X,6));
      assert drive.contains(0,PAGE) && !drive.contains(PAGE,1);
      assert !drive.contains(PAGE-1,2);
      assert drive.access(0,512,true,1,2*NOW).nanos() == Magtech.transferTime(512,1792);
      Magtech array = new Magtech(2);
      var read = array.access(0,2*CACHE,false,0,NOW);
      assert read.mechanical() == 2*CACHE && read.nanos() == Magtech.transferTime(CACHE,FastIo.rate(X,0));
      assert array.contains(0,2*CACHE);
      array.access(2*CACHE-1,2,false,2,2*NOW);
      assert !array.contains(0,1) && array.contains(PAGE,PAGE) && array.contains(2*CACHE-1,2);
   }

   static void heads() {
      Magtech drive = new Magtech(1);
      var first = drive.access(0,PAGE,false,2,NOW);
      var second = drive.access(3*PAGE,PAGE,false,2,NOW);
      var third = drive.access(6*PAGE,PAGE,false,2,NOW);
      assert first.seek() && second.seek();
      assert second.nanos() == first.nanos()+Magtech.HALF_TURN;
      assert third.nanos() >= 2*first.nanos()-1_000_000;
      var stream = drive.access(10*PAGE,8*PAGE,false,0,2*NOW);
      assert stream.nanos() == Magtech.transferTime(8*PAGE,FastIo.rate(X,0));
      assert drive.access(21*PAGE,PAGE,false,2,2*NOW).nanos() >= stream.nanos()+Magtech.SEEK;
   }

   static void guest() {
      var bus = new GuestBus(new NBTTagCompound(),new byte[128*K],1,"",null,false,null);
      bus.driveModel = X;
      bus.diskCapacity = 128*K;
      bus.mechanics = new DriveSounds.Activity();
      bus.diskAccess(0,PAGE,true);
      assert bus.mechanics.disks[2].getAndSet(0) == (PAGE<<10 | DriveSounds.WRITE);
      assert bus.mechanics.touched.getAndSet(0) == 1;
      bus.mechanics.arrayCold = true;
      NBTTagCompound next = new NBTTagCompound();
      assert !FastIo.defer(bus,9,15,0,0,next);
      bus.diskAccess(0,PAGE,false);
      assert bus.mechanics.disks[2].get() == 0 && bus.mechanics.touched.get() == 0;
      assert FastIo.defer(bus,9,15,PAGE,0,next);
      assert next.func_74762_e("NasOp") == 15;
      long disc = FastIo.discTime(2*CACHE,true);
      long duration = disc + (long)Math.ceil(CACHE*1e9/(1792*K)) +
         (long)Math.ceil(CACHE*1e9/(FastIo.rate(X,6)*K));
      InstallIo install = new InstallIo(X,1,new byte[0],new byte[2*CACHE],NOW);
      assert !install.advance(NOW+duration-1);
      assert install.advance(NOW+duration);
      assert (install.activity.disks[2].get() >>> 10) == 2*CACHE;
   }

   static void audio() {
      assert DriveSounds.kind(X) == DriveSounds.X30K;
      assert DriveSounds.spinTicks(DriveSounds.X30K) == 160;
      assert DriveSounds.OPTICAL_IDLE_TICKS == 300;
      assert DriveSounds.spinTicks(DriveSounds.REX) == 99;
      assert DriveSounds.playbackGain(DriveSounds.X30K) == .5f;
      assert !DriveSounds.driveEvent(DriveSounds.OPTICAL_EVENT);
      for (int k=2;k<=4;k++) {
         assert DriveSounds.idleTicks(k) == 12000;
         var motor = new DriveSounds.MotorBank.Motor(0, k, 100);
         assert motor.awake(12099) && !motor.awake(12100);
         motor.used = 12099;
         assert motor.awake(12100) && !motor.awake(24099);
         for (boolean hold : new boolean[]{false,true}) {
            int event = DriveSounds.motorEvent(k,hold,true);
            assert DriveSounds.driveEvent(event) && DriveSounds.motorKind(event)==k;
            assert DriveSounds.holding(event)==hold;
            assert DriveSounds.motorEvent(k,hold,false)==DriveSounds.PARK;
         }
      }
      MotorMixer mix = new MotorMixer();
      var voice = mix.add(DriveSounds.X30K,0,false);
      voice.left = voice.right = 1;
      for (int i=0;i<235;++i) mix.render();
      assert voice.cursor == 235*2400-256000;
      mix.stop(voice,true);
      for (int i=0;i<120 && !mix.empty();++i) mix.render();
      assert mix.empty() && voice.down >= 255999;
      var a = mix.add(DriveSounds.X30K,1,false);
      var b = mix.add(DriveSounds.X30K,2,false);
      assert b.start - a.start == 8000 && a.speed != b.speed;
   }

   public static void main(String[] args) {
      if (!X30KRegression.class.desiredAssertionStatus()) throw new IllegalStateException("Run with -ea");
      profiles();
      cache();
      heads();
      guest();
      audio();
      System.out.println("X30K profiles, rotation, cache, RAID, dual arms, guest I/O, installer and motor tests passed.");
   }
}
