package dev.industrialoc;

import java.net.URL;
import java.util.*;
import javax.sound.sampled.AudioFormat;
import net.minecraft.util.ResourceLocation;
import paulscode.sound.SoundBuffer;
import paulscode.sound.codecs.CodecJOrbis;

/** Monophonic matching against the installed resource pack's note-block samples. */
final class NoteApproximation {
    interface Samples {URL url(ResourceLocation name)throws Exception;}
    private static final int N=512,RATE=8000,BINS=96;
    private static final class Tone {
        float[] wave,shape;float rate,rms;
    }
    private static volatile List<Tone> bank;
    static void reload(){bank=null;}
    private static double sample(float[] wave,double index){
        int i=(int)index;if(i+1>=wave.length)return 0;
        return wave[i]+(wave[i+1]-wave[i])*(index-i);
    }
    // Hann-windowed power spectrum, compressed to limit the influence of loud harmonics.
    private static float[] spectrum(float[] x){
        double[] re=new double[N],im=new double[N];
        for(int i=0;i<N;i++)re[Integer.reverse(i)>>>23]=x[i]*(.5-.5*Math.cos(2*Math.PI*i/(N-1)));
        for(int len=2;len<=N;len*=2)for(int j=0;j<len/2;j++){
            double c=Math.cos(-2*Math.PI*j/len),s=Math.sin(-2*Math.PI*j/len);
            for(int a=j;a<N;a+=len){int b=a+len/2;
                double r=re[b]*c-im[b]*s,q=re[b]*s+im[b]*c;
                re[b]=re[a]-r;im[b]=im[a]-q;re[a]+=r;im[a]+=q;}
        }
        float[] result=new float[BINS];double norm=0;
        for(int i=0;i<BINS;i++){result[i]=(float)Math.sqrt(Math.hypot(re[i+2],im[i+2]));norm+=result[i]*result[i];}
        norm=Math.sqrt(norm);if(norm>0)for(int i=0;i<BINS;i++)result[i]/=norm;
        return result;
    }
    private static int pcm(byte[] data,int at,boolean big){
        return (short)((data[at+(big?0:1)]<<8)|(data[at+(big?1:0)]&255));
    }
    private static synchronized List<Tone> tones(Samples source){
        if(bank!=null)return bank;
        List<Tone> result=new ArrayList<>();
        for(String instrument:new String[]{"harp","bass","bell","flute","guitar","xylobone","snare","hat","bd"}){
            CodecJOrbis codec=new CodecJOrbis();
            try{
                if(!codec.initialize(source.url(new ResourceLocation("minecraft","sounds/note/"+instrument+".ogg"))))continue;
                AudioFormat fmt=codec.getAudioFormat();if(fmt.getSampleSizeInBits()!=16)continue;
                float[] wave=new float[(int)(fmt.getFrameRate()*.65)];int used=0;
                SoundBuffer buf;
                while(used<wave.length && (buf=codec.read())!=null){
                    for(int at=0;at+fmt.getFrameSize()<=buf.audioData.length && used<wave.length;at+=fmt.getFrameSize())
                        wave[used++]=pcm(buf.audioData,at,fmt.isBigEndian())/32768f;
                    buf.cleanup();
                }
                for(int k=0;k<=24;k++){
                    Tone t=new Tone();t.wave=wave;t.rate=(float)(fmt.getFrameRate()*Math.pow(2,(k-12)/12.0));
                    float[] x=new float[N];double power=0;
                    for(int i=0;i<N;i++){x[i]=(float)sample(wave,(i+32)*t.rate/RATE);power+=x[i]*x[i];}
                    t.rms=(float)Math.sqrt(power/N);if(t.rms<.001)continue;t.shape=spectrum(x);result.add(t);
                }
            }catch(Exception ignored){/* A resource pack may omit a particular instrument. */}finally{codec.cleanup();}
        }
        bank=result;return result;
    }
    private final float[] window=new float[N];
    private final List<Tone> tones;
    private Tone tone;private int frame;private double gain;
    NoteApproximation(Samples samples){tones=tones(samples);}
    void render(SoundBuffer b){
        AudioFormat f=b.audioFormat;int size=f.getFrameSize(),channels=f.getChannels();
        if(f.getSampleSizeInBits()!=16 || size!=2*channels){Arrays.fill(b.audioData,(byte)0);return;}
        int period=Math.max(N,(int)(f.getFrameRate()/8));
        for(int at=0;at+size<=b.audioData.length;at+=size){
            int index=(int)((long)frame*RATE/f.getFrameRate());
            if(index<N){double v=0;for(int c=0;c<channels;c++)v+=pcm(b.audioData,at+2*c,f.isBigEndian());
                window[index]=(float)(v/(channels*32768));}
            int out=tone==null?0:(int)Math.max(-32768,Math.min(32767,32768*gain*sample(tone.wave,frame*tone.rate/f.getFrameRate())));
            for(int c=0;c<channels;c++){b.audioData[at+2*c+(f.isBigEndian()?0:1)]=(byte)(out>>8);b.audioData[at+2*c+(f.isBigEndian()?1:0)]=(byte)out;}
            if(++frame==period){
                float[] shape=spectrum(window);double power=0,best=-1;for(float v:window)power+=v*v;
                tone=null;if(power>N*.000012)for(Tone candidate:tones){double score=0;
                    for(int i=0;i<BINS;i++)score+=shape[i]*candidate.shape[i];
                    if(score>best){tone=candidate;best=score;}}
                gain=tone==null?0:Math.min(3,Math.sqrt(power/N)/tone.rms);frame=0;
            }
        }
    }
}
