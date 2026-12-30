package dev.industrialoc;

import java.net.URL;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sound.sampled.AudioFormat;
import paulscode.sound.ICodec;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.SoundSystemException;

public final class PrivateEffectCodec implements ICodec {
   private static volatile Map<Integer, PlayerAssets.Clip> clips = Map.of();
   private PlayerAssets.Clip clip;
   private boolean done;

   static boolean open(Map<Integer, PlayerAssets.Clip> var0) {
      if (var0.isEmpty()) {
         return false;
      } else if (clips == var0) {
         return true;
      } else {
         try {
            if (SoundSystemConfig.getCodec("sound.oasmfx") == null) {
               SoundSystemConfig.setCodec("oasmfx", PrivateEffectCodec.class);
            }

            clips = var0;
            return true;
         } catch (SoundSystemException var2) {
            return false;
         }
      }
   }

   static void clear() {
      clips = Map.of();
   }

   public boolean initialize(URL var1) {
      Matcher var2 = Pattern.compile("private/([0-9a-f]{1,8})\\.oasmfx$").matcher(var1.getPath());
      this.done = false;
      this.clip = var2.find() ? clips.get(Integer.parseUnsignedInt(var2.group(1), 16)) : null;
      return this.clip != null;
   }

   public void reverseByteOrder(boolean var1) {
   }

   public boolean initialized() {
      return this.clip != null;
   }

   public AudioFormat getAudioFormat() {
      return this.clip == null ? null : new AudioFormat(this.clip.rate(), 8, 1, false, false);
   }

   public SoundBuffer read() {
      return this.readAll();
   }

   public SoundBuffer readAll() {
      if (this.clip != null && !this.done) {
         this.done = true;
         return new SoundBuffer((byte[])this.clip.samples().clone(), this.getAudioFormat());
      } else {
         return null;
      }
   }

   public boolean endOfStream() {
      return this.done;
   }

   public void cleanup() {
      this.clip = null;
   }
}
