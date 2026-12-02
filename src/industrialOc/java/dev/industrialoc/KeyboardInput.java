package dev.industrialoc;

import java.util.BitSet;

/** Ordered keys with clipboard boundaries for guests using the text-input ABI. */
final class KeyboardInput implements CharSequence {
    private final StringBuilder keys;
    private BitSet pasted;
    private BitSet starts;
    private int[] events;
    KeyboardInput(String text, byte[] flags, byte[] boundaries) {
        this(text,flags,boundaries,new int[0]);
    }
    KeyboardInput(String text,byte[] flags,byte[] boundaries,int[] saved) {
        keys=new StringBuilder(text);
        events=java.util.Arrays.copyOf(saved,Math.max(text.length(),16));
        pasted=BitSet.valueOf(flags);
        starts=BitSet.valueOf(boundaries);
    }
    KeyboardInput() { this("",new byte[0],new byte[0]); }
    synchronized KeyboardInput copy() { return new KeyboardInput(keys.toString(),flags(),boundaries(),eventData()); }
    synchronized int[] eventData(){return java.util.Arrays.copyOf(events,keys.length());}
    synchronized int event(int offset){return events[offset];}
    synchronized void appendEvent(char fallback,int code){
        append(String.valueOf(fallback),false);events[keys.length()-1]=code;
    }
    synchronized byte[] flags() { return pasted.toByteArray(); }
    synchronized byte[] boundaries() { return starts.toByteArray(); }
    synchronized void append(String text,boolean clipboard) {
        int start=keys.length();
        keys.append(text);
        if(events.length<keys.length())events=java.util.Arrays.copyOf(events,Math.max(keys.length(),2*events.length));
        java.util.Arrays.fill(events,start,keys.length(),0);
        if(clipboard && !text.isEmpty()) {
            pasted.set(start,keys.length());
            starts.set(start);
        }
    }
    synchronized void consume(int count) {
        if(count==0) return;
        pasted=pasted.get(count,keys.length());
        starts=starts.get(count,keys.length());
        System.arraycopy(events,count,events,0,keys.length()-count);
        keys.delete(0,count);
    }
    synchronized int pasteLength(int offset) {
        int end=offset;
        while(end<keys.length() && pasted.get(end) && (end==offset || !starts.get(end))) {
            char key=keys.charAt(end);
            if(key!=10 && (key<32 || key>126)) break;
            end++;
        }
        return end-offset;
    }
    public synchronized int length() { return keys.length(); }
    public synchronized char charAt(int i) { return keys.charAt(i); }
    public synchronized CharSequence subSequence(int start,int end) { return keys.substring(start,end); }
    public synchronized String toString() { return keys.toString(); }
}
