package dev.industrialoc;

import net.minecraft.nbt.NBTTagCompound;

/** The live terminal remains writable while the viewer looks back. Only rows
 * evicted by a whole-screen scroll enter the ring. Checkpoints share immutable
 * arrays until the first eviction of a new turn. */
final class ConsoleHistory {
    private static final int WIDTH=80, LIMIT=256;
    private int[] lines = new int[0];
    private int next, count, offset;
    private boolean owned, dirty;

    void load(NBTTagCompound state) {
        lines=state.func_74759_k("HistoryLines");
        if(lines.length!=LIMIT*WIDTH*2) { lines=new int[0]; return; }
        next=state.func_74762_e("HistoryTail") & (LIMIT-1);
        count=Bounds.clamp(state.func_74762_e("HistoryCount"),0,LIMIT);
        offset=Bounds.clamp(state.func_74762_e("HistoryOffset"),0,count);
    }
    void save(NBTTagCompound state) {
        if(count==0)return;
        state.func_74783_a("HistoryLines",lines);
        state.func_74768_a("HistoryTail",next);
        state.func_74768_a("HistoryCount",count);
        state.func_74768_a("HistoryOffset",offset);
        owned=false;
    }
    void clear() { seek(0); count=next=0; }
    private void seek(int rows) {
        int target=Bounds.clamp(rows,0,count);
        dirty |= target!=offset;
        offset=target;
    }
    void input(int event) {
        if((event&0xff030000)==0x10030000)seek(offset+((event&0x40000)!=0?4:-4));
        else if(event==0x40c90000)seek(offset+24);
        else if(event==0x40d10000)seek(offset-24);
    }
    void bottom() {seek(0);}
    void append(char[] chars,int[] fg,int[] bg) {
        if(!owned) {
            lines=lines.length==0?new int[LIMIT*WIDTH*2]:lines.clone();
            owned=true;
        }
        int p=next*WIDTH*2;
        for(int i=0;i<WIDTH;i++){
            lines[p++]=(chars[i]<<24)|(fg[i]&0xffffff);
            lines[p++]=bg[i];
        }
        next=(next+1)%LIMIT;
        count=Math.min(count+1,LIMIT);
        if(offset>0)seek(offset+1);
    }
    int offset(){return offset;}
    boolean changed(){return dirty;}
    void project(char[] chars,int[] fg,int[] bg) {
        int shift=Math.min(chars.length,offset*WIDTH), keep=chars.length-shift;
        System.arraycopy(chars,0,chars,shift,keep);
        System.arraycopy(fg,0,fg,shift,keep);
        System.arraycopy(bg,0,bg,shift,keep);
        int src=((next+LIMIT-offset)%LIMIT)*WIDTH*2;
        for(int i=0;i<shift;i++){
            int pair=lines[src++];
            chars[i]=(char)(pair>>>24);
            fg[i]=pair&0xffffff;
            bg[i]=lines[src++];
            if(src==lines.length)src=0;
        }
    }
}
