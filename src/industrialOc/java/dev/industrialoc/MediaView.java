package dev.industrialoc;

class MediaView {
    static final MediaView NONE=new MediaView(false,false,null,new byte[0]);
    final MDisc usage;
    final byte[] bytes;
    final boolean drive,present,open;
    MediaView(boolean drive,boolean open,MDisc usage,byte[] bytes) {
        this.drive=drive;this.open=open;this.usage=usage;this.bytes=bytes;present=!open && usage!=null;
    }
    int query(int op) {
        if(op==10)return !drive?0:open?2:1;
        if(!present)return 0;
        return op==0?1:op==1?usage.logicalFree():op==2?usage.recordable():usage.capacity;
    }
}
