package dev.industrialoc;

import java.net.URL;
import javax.sound.sampled.AudioFormat;
import paulscode.sound.ICodec;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.SoundSystemException;

public final class MotorCodec implements ICodec {
   private static final AudioFormat FORMAT = new AudioFormat(32000.0F, 16, 2, true, false);
   private static volatile MotorMixer current;
   private MotorMixer mix;

   static boolean open(MotorMixer var0) {
      try {
         if (SoundSystemConfig.getCodec("room.oasmmotor") == null) {
            SoundSystemConfig.setCodec("oasmmotor", MotorCodec.class);
         }

         current = var0;
         return true;
      } catch (SoundSystemException var2) {
         System.err.println("OpenAssembly motor stream unavailable: " + var2);
         return false;
      }
   }

   public void reverseByteOrder(boolean var1) {
   }

   public boolean initialize(URL var1) {
      this.mix = current;
      return this.mix != null;
   }

   public boolean initialized() {
      return this.mix != null;
   }

   public SoundBuffer read() {
      return this.mix == null ? null : new SoundBuffer(this.mix.render(), FORMAT);
   }

   public SoundBuffer readAll() {
      return null;
   }

   public boolean endOfStream() {
      return this.mix == null || current != this.mix;
   }

   public void cleanup() {
      this.mix = null;
   }

   public AudioFormat getAudioFormat() {
      return FORMAT;
   }
}
