package dev.industrialoc;

import net.minecraft.resources.ResourceLocation;

import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.sound.sampled.AudioFormat;




final class NoteApproximation {
   private static final int N = 512;
   private static final int RATE = 8000;
   private static final int BINS = 96;
   private static volatile List<NoteApproximation.Tone> bank;
   private final float[] window = new float[512];
   private final List<NoteApproximation.Tone> tones;
   private NoteApproximation.Tone tone;
   private int frame;
   private double gain;

   static void reload() {
      bank = null;
   }

   private static double sample(float[] wave, double index) {
      int i = (int)index;
      return i + 1 >= wave.length ? 0.0 : wave[i] + (wave[i + 1] - wave[i]) * (index - i);
   }

   private static float[] spectrum(float[] x) {
      double[] re = new double[512];
      double[] im = new double[512];

      for (int i = 0; i < 512; i++) {
         re[Integer.reverse(i) >>> 23] = x[i] * (0.5 - 0.5 * Math.cos((Math.PI * 2) * i / 511.0));
      }

      for (int len = 2; len <= 512; len *= 2) {
         for (int j = 0; j < len / 2; j++) {
            double c = Math.cos((-Math.PI * 2) * j / len);
            double s = Math.sin((-Math.PI * 2) * j / len);

            for (int a = j; a < 512; a += len) {
               int b = a + len / 2;
               double r = re[b] * c - im[b] * s;
               double q = re[b] * s + im[b] * c;
               re[b] = re[a] - r;
               im[b] = im[a] - q;
               re[a] += r;
               im[a] += q;
            }
         }
      }

      float[] result = new float[96];
      double norm = 0.0;

      for (int i = 0; i < 96; i++) {
         result[i] = (float)Math.sqrt(Math.hypot(re[i + 2], im[i + 2]));
         norm += result[i] * result[i];
      }

      norm = Math.sqrt(norm);
      if (norm > 0.0) {
         for (int i = 0; i < 96; i++) {
            result[i] = (float)(result[i] / norm);
         }
      }

      return result;
   }

   private static int pcm(byte[] data, int at, boolean big) {
      return (short)(data[at + (big ? 0 : 1)] << 8 | data[at + (big ? 1 : 0)] & 0xFF);
   }

   private static synchronized List<NoteApproximation.Tone> tones(NoteApproximation.Samples source) {
      if (bank != null) {
         return bank;
      } else {
         List<NoteApproximation.Tone> result = new ArrayList<>();

         for (String instrument : new String[]{"harp", "bass", "bell", "flute", "guitar", "xylobone", "snare", "hat", "bd"}) {
            

            try(var codec=new com.mojang.blaze3d.audio.OggAudioStream(source.open(new ResourceLocation("minecraft", "sounds/note/" + instrument + ".ogg")))) { {
                  AudioFormat fmt = codec.getFormat();
                  if (fmt.getSampleSizeInBits() == 16) {
                     float[] wave = new float[(int)(fmt.getFrameRate() * 0.65)];
                     int used = 0;

                     java.nio.ByteBuffer raw;
                     while (used < wave.length && (raw=codec.read(8192)).hasRemaining()) {
                        var buf=new SoundBuffer(raw,fmt);
                        for (int at = 0; at + fmt.getFrameSize() <= buf.audioData.length && used < wave.length; at += fmt.getFrameSize()) {
                           wave[used++] = pcm(buf.audioData, at, fmt.isBigEndian()) / 32768.0F;
                        }

                        
                     }

                     for (int k = 0; k <= 24; k++) {
                        NoteApproximation.Tone t = new NoteApproximation.Tone();
                        t.wave = wave;
                        t.rate = (float)(fmt.getFrameRate() * Math.pow(2.0, (k - 12) / 12.0));
                        float[] x = new float[512];
                        double power = 0.0;

                        for (int i = 0; i < 512; i++) {
                           x[i] = (float)sample(wave, (i + 32) * t.rate / 8000.0F);
                           power += x[i] * x[i];
                        }

                        t.rms = (float)Math.sqrt(power / 512.0);
                        if (!(t.rms < 0.001)) {
                           t.shape = spectrum(x);
                           result.add(t);
                        }
                     }
                  }
               }
            } catch (Exception var20) {
            }
         }

         bank = result;
         return result;
      }
   }

   NoteApproximation(NoteApproximation.Samples samples) {
      this.tones = tones(samples);
   }

   void render(SoundBuffer b) {
      AudioFormat f = b.audioFormat;
      int size = f.getFrameSize();
      int channels = f.getChannels();
      if (f.getSampleSizeInBits() == 16 && size == 2 * channels) {
         int period = Math.max(512, (int)(f.getFrameRate() / 8.0F));

         for (int at = 0; at + size <= b.audioData.length; at += size) {
            int index = (int)((float)(this.frame * 8000L) / f.getFrameRate());
            if (index < 512) {
               double v = 0.0;

               for (int c = 0; c < channels; c++) {
                  v += pcm(b.audioData, at + 2 * c, f.isBigEndian());
               }

               this.window[index] = (float)(v / (channels * 32768));
            }

            int out = this.tone == null
               ? 0
               : (int)Math.max(-32768.0, Math.min(32767.0, 32768.0 * this.gain * sample(this.tone.wave, this.frame * this.tone.rate / f.getFrameRate())));

            for (int c = 0; c < channels; c++) {
               b.audioData[at + 2 * c + (f.isBigEndian() ? 0 : 1)] = (byte)(out >> 8);
               b.audioData[at + 2 * c + (f.isBigEndian() ? 1 : 0)] = (byte)out;
            }

            if (++this.frame == period) {
               float[] shape = spectrum(this.window);
               double power = 0.0;
               double best = -1.0;

               for (float v : this.window) {
                  power += v * v;
               }

               this.tone = null;
               if (power > 0.006144) {
                  for (NoteApproximation.Tone candidate : this.tones) {
                     double score = 0.0;

                     for (int i = 0; i < 96; i++) {
                        score += shape[i] * candidate.shape[i];
                     }

                     if (score > best) {
                        this.tone = candidate;
                        best = score;
                     }
                  }
               }

               this.gain = this.tone == null ? 0.0 : Math.min(3.0, Math.sqrt(power / 512.0) / this.tone.rms);
               this.frame = 0;
            }
         }
      } else {
         Arrays.fill(b.audioData, (byte)0);
      }
   }

   static final class SoundBuffer {
      final byte[] audioData;
      final AudioFormat audioFormat;
      SoundBuffer(java.nio.ByteBuffer data,AudioFormat format){audioFormat=format; audioData=new byte[data.remaining()];data.duplicate().get(audioData);}
   }
   interface Samples {
      java.io.InputStream open(ResourceLocation var1) throws Exception;
   }

   private static final class Tone {
      float[] wave;
      float[] shape;
      float rate;
      float rms;
   }
}
