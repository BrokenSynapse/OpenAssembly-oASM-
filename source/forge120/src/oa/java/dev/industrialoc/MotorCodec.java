package dev.industrialoc;
import java.nio.ByteBuffer;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.AudioStream;

final class MotorCodec implements AudioStream {
   private final MotorMixer mixer;
   MotorCodec(MotorMixer mixer){this.mixer=mixer;}
   public AudioFormat getFormat(){return new AudioFormat(32000,16,2,true,false);}
   public ByteBuffer read(int request){
      byte[] samples=mixer.render();
      return ByteBuffer.allocateDirect(samples.length).put(samples).flip();
   }
   public void close(){}
}
