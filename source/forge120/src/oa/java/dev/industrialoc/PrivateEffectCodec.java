package dev.industrialoc;
import java.nio.ByteBuffer;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.AudioStream;
final class PrivateEffectCodec implements AudioStream {
   private final PlayerAssets.Clip clip;
   private int pos;
   PrivateEffectCodec(PlayerAssets.Clip clip){this.clip=clip;}
   public AudioFormat getFormat(){return new AudioFormat(clip.rate(),8,1,false,false);}
   public ByteBuffer read(int size){
      int n=Math.min(size,clip.samples().length-pos);
      var data=ByteBuffer.allocateDirect(n).put(clip.samples(),pos,n);
      pos+=n;
      return data.flip();
   }
   public void close(){}
}
