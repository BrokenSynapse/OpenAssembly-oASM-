package dev.industrialoc;

/** Fixed OpenCL 1.2 kernels for the indexed VGA command formats. */
final class GameKernels {
    static final String SOURCE="""
        #pragma OPENCL FP_CONTRACT OFF
        // The guest run descriptors are byte-packed and need not be word aligned.
        uint word(global const uchar *p){
            return p[0] | ((uint)p[1]<<8) | ((uint)p[2]<<16) | ((uint)p[3]<<24);
        }
        kernel void spans(global const uint *input, global uint *out){
            uint r=get_group_id(0);
            global const uchar *p=(global const uchar*)input+input[4+r];
            global const uchar *src=(global const uchar*)input+input[1];
            int count=as_int(word(p+8));
            uint first=word(p+4),base=word(p+12),light=word(p+16);
            uint x=word(p+20),y=word(p+24),dx=word(p+28),dy=word(p+32);
            for(uint i=get_local_id(0);i<abs(count);i+=32){
                uint texel=count<0?(((x+i*dx)>>16)&127):
                    ((((y+i*dy)>>10)&4032)|(((x+i*dx)>>16)&63));
                uint pixel=src[light+src[base+texel]];
                atomic_max(out+first+i*(count<0?320:1),((r+1)<<8)|pixel);
            }
        }
        // One workgroup per 16x16 tile. Each pixel walks only its own tile in
        // submission order, including the weapon's depth bias. Keep the same
        // coverage and overdraw counts as the virtual card for hardware timing.
        kernel void raster(global const uint *input,global uint *out){
            const uint w=input[0],h=input[1],pitch=(w+15)>>4;
            const uint tile=get_group_id(0),lane=get_local_id(0);
            const uint x=(tile%pitch)*16+(lane&15), y=(tile/pitch)*16+(lane>>4);
            global const uint *bins=input+input[2];
            global const uchar *data=(global const uchar*)input;
            uint tests=0,hits=0;
            float depth=0;
            uchar color=0;
            if(x<w&&y<h){
                for(uint i=bins[tile];i<bins[tile+1];i++){
                    global const uint *d=input+4+input[i]*20;
                    global const float *t=(global const float*)d;
                    float px=x+0.5f-t[0],py=y+0.5f-t[1];
                    float b=(px*t[11]-py*t[10])*t[15];
                    float c=(py*t[5]-px*t[6])*t[15];
                    float a=1.0f-b-c;
                    if(a<0||b<0||c<0)continue;
                    tests++;
                    float q=a*t[2]+b*t[7]+c*t[12];
                    float z=q+((d[16]&65536)?2.0f:0.0f);
                    if(z<=depth)continue;
                    hits++;depth=z;
                    uint u=convert_int_sat_rtn((a*t[3]+b*t[8]+c*t[13])/q)&63;
                    uint v=convert_int_sat_rtn((a*t[4]+b*t[9]+c*t[14])/q)&63;
                    uint index=d[17]+((u*d[18])>>6)+d[18]*((v*d[19])>>6);
                    color=data[input[3]+(d[16]&16128)+data[index]];
                }
                ((global uchar*)out)[8+y*w+x]=color;
            }
            local uint2 sum[256];
            sum[lane]=(uint2)(tests,hits);
            for(uint n=128;n>0;n>>=1){
                barrier(CLK_LOCAL_MEM_FENCE);
                if(lane<n)sum[lane]+=sum[lane+n];
            }
            if(lane==0){atomic_add(out,sum[0].x);atomic_add(out+1,sum[0].y);}
        }
        """;
}
