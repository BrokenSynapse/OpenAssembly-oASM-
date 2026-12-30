package dev.industrialoc;

/** Logical desktop units. Moving a border pins the opposite edge. */
final class WindowGesture {
    record Box(int x,int y,int w,int h) {}
    private final Box original;
    private final int minW,minH,width,height,startX,startY;
    private final int side,vertical;
    private WindowGesture(Box b,int mw,int mh,int w,int h,int x,int y){
        original=b;minW=mw;minH=mh;width=w;height=h;startX=x;startY=y;
        side=x-b.x<5?-1:x>=b.x+b.w-5?1:0;
        vertical=y-b.y<5?-1:y>=b.y+b.h-5?1:0;
    }
    static WindowGesture begin(Box b,int mw,int mh,int w,int h,int x,int y,int buttons){
        if(b.x<34||b.y<0||mw<1||mh<1||b.w<mw||b.h<mh||b.x+b.w>w||b.y+b.h>h||
           x<b.x||y<b.y||x>=b.x+b.w||y>=b.y+b.h)return null;
        var g=new WindowGesture(b,mw,mh,w,h,x,y);
        return g.side!=0||g.vertical!=0||(y-b.y<22&&x-b.x<b.w-buttons)?g:null;
    }
    static WindowGesture preview(PixelDisplay p,int px,int py){
        if(p.palette.length!=256||(p.palette[207]&0xffffff)!=0x4b3902)return null;
        int w=K9Icons.logicalWidth(p),h=K9Icons.logicalHeight(p);
        int pos=p.palette[208]&0xffffff,size=p.palette[209]&0xffffff,min=p.palette[210]&0xffffff;
        return begin(new Box(pos>>12,pos&4095,size>>12,size&4095),min>>12,min&4095,
                     w,h,px*w/p.w,py*h/p.h,60);
    }
    Box at(int x,int y){
        Box b=original;
        int dx=x-startX,dy=y-startY,l=b.x,r=l+b.w,t=b.y,d=t+b.h;
        if(side==0&&vertical==0)return new Box(Bounds.clamp(l+dx,34,width-b.w),
                Bounds.clamp(t+dy,0,height-b.h),b.w,b.h);
        if(side<0)l=Bounds.clamp(l+dx,34,r-minW);
        if(side>0)r=Bounds.clamp(r+dx,l+minW,width);
        if(vertical<0)t=Bounds.clamp(t+dy,0,d-minH);
        if(vertical>0)d=Bounds.clamp(d+dy,t+minH,height);
        return new Box(l,t,r-l,d-t);
    }
    void draw(int x,int y,int w,int h,int px,int py,int pw,int ph){
        Box b=at(px*width/pw,py*height/ph);
        int l=x+b.x*w/width,r=x+(b.x+b.w)*w/width,t=y+b.y*h/height,d=y+(b.y+b.h)*h/height;
        for(int i=0;i<2;i++){
            int c=i==0?0xff15151a:0xfff8f6ec;
            MonitorState.panel(l,t,r,t+1,c);MonitorState.panel(l,d-1,r,d,c);
            MonitorState.panel(l,t,l+1,d,c);MonitorState.panel(r-1,t,r,d,c);
            l++;r--;t++;d--;
        }
    }
}
