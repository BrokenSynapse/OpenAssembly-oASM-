package dev.industrialoc;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.sound.sampled.AudioFormat;

/** A small bank of resonators on the decoded stream. Keep only delayed
 * per-tick levels, since the sound engine reads several buffers ahead. */
final class DiscMeter {
    private final double[] coeff=new double[16],a=new double[16],b=new double[16];
    private final long[] history=new long[256];
    private final int[] peaks=new int[16];
    private int n,rate;
    private long frames;
    private volatile long written;
    void feed(ByteBuffer pcm,AudioFormat f){
        if(f.getSampleSizeInBits()!=16||f.getFrameSize()<2||f.getChannels()<1||
           !AudioFormat.Encoding.PCM_SIGNED.equals(f.getEncoding())||f.getSampleRate()<8000)return;
        if(rate==0){
            rate=(int)f.getSampleRate();
            for(int j=0;j<16;j++){
                double freq=62.5*Math.pow(2,j/2.0);
                coeff[j]=2*Math.cos(2*Math.PI*Math.min(freq,rate*.46)/rate);
            }
        }
        ByteBuffer src=pcm.duplicate().order(f.isBigEndian()?ByteOrder.BIG_ENDIAN:ByteOrder.LITTLE_ENDIAN);
        for(int i=src.position();i+f.getFrameSize()<=src.limit();i+=f.getFrameSize()){
            double x=src.getShort(i)/32768.0;
            if(f.getFrameSize()>=4&&f.getChannels()>1)x=.5*(x+src.getShort(i+2)/32768.0);
            for(int j=0;j<16;j++){
                double next=x+coeff[j]*a[j]-b[j];b[j]=a[j];a[j]=next;
            }
            n++;
            if(++frames*20>=(written+1)*rate){
                long packed=0;
                for(int j=0;j<16;j++){
                    double power=(a[j]*a[j]+b[j]*b[j]-coeff[j]*a[j]*b[j])/(n*(double)n);
                    int level=Bounds.clamp((int)(14+2.25*Math.log10(Math.max(1e-10,power))+j*.12),0,12);
                    peaks[j]=Math.max(peaks[j]-1,level);
                    packed|=(long)peaks[j]<<(j*4);
                    a[j]=b[j]=0;
                }
                n=0;
                history[(int)(written&255)]=packed;
                written++;
            }
        }
    }
    long at(long tick){
        long end=written;
        return end==0||tick<0||tick<end-256?0:history[(int)(Math.min(tick,end-1)&255)];
    }
    static int color(int index,long levels,int[] palette){
        int band=(index-48)/12,row=(index-48)%12;
        int level=(int)(levels>>>(4*band))&15;
        return palette[row<level?240+row:47];
    }
}
