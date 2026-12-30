package dev.industrialoc;

/** Client-only frame around the private scanout. Coordinates are in a
 * 480-high desktop, independent of Minecraft GUI scale or game resolution. */
final class GameWindow {
    private static final int TOP=22;
    private int W=456,H=362;
    private WindowGesture gesture;
    private int x=108,y=59,dx,dy,logicalHeight=480,logicalWidth=640;
    boolean captured,fullscreen,dragging,maximized;
    private WindowGesture.Box restored;
    void fit(int width,int height){
        if(width==logicalWidth&&height==logicalHeight)return;
        boolean wasMax=maximized;
        if(wasMax)maximize();
        W=Math.min(W,width-34);H=Math.min(H,height);dragging=false;
        x=Bounds.clamp(x+(width-logicalWidth)/2,34,width-W);
        y=Bounds.clamp(y+(height-logicalHeight)/2,0,height-H);
        logicalWidth=width;logicalHeight=height;
        if(wasMax)maximize();
    }
    void maximize(){
        if(!maximized){
            restored=new WindowGesture.Box(x,y,W,H);
            x=34;y=0;W=logicalWidth-34;H=logicalHeight;
        }else{
            x=restored.x();y=restored.y();W=restored.w();H=restored.h();
            restored=null;
        }
        maximized=!maximized;dragging=false;
    }
    WindowGesture.Box bounds(){return new WindowGesture.Box(x,y,W,H);}
    private boolean captureOnRelease;

    void toggle() {
        fullscreen=!fullscreen;
        captured=fullscreen;
        dragging=captureOnRelease=false;
    }
    void release() { fullscreen=captured=dragging=captureOnRelease=false; }

    boolean pointer(int kind,int px,int py,int button,int w,int h){
        if(captured||button!=0||h<=0||w<=0)return false;
        int u=px*logicalWidth/w,v=py*logicalHeight/h;
        if((kind==1||kind==2)&&dragging){
            var box=gesture.at(u,v);
            x=box.x();y=box.y();W=box.w();H=box.h();
        }
        if(kind==2){
            dragging=false;
            captured=captureOnRelease;
            captureOnRelease=false;

        }else if(kind==0){
            dx=u-x;dy=v-y;
            captureOnRelease=dragging=false;
            if(dx<0||dx>=W||dy<0||dy>=H)return false;
            gesture=maximized?null:WindowGesture.begin(new WindowGesture.Box(x,y,W,H),252,163,logicalWidth,logicalHeight,u,v,60);
            if(gesture!=null)dragging=true;
            else if(dy>=TOP)captureOnRelease=true;
            else if(dx>=W-22)return true;
            else if(dx>=W-41)maximize();

        }
        return false;
    }

    void draw(PixelDisplay game,String title,int slot,boolean active){
        if(fullscreen){
            MonitorState.panel(0,0,logicalWidth,logicalHeight,0xff000000);
            if(game!=null)PixelRenderer.layer(slot,game,0,0,logicalWidth,logicalHeight);
            return;
        }
        MonitorState.pushMatrix();
        try{
            MonitorState.translate(x,y,0);
            MonitorState.panel(0,0,W,H,0xff101010);
            MonitorState.panel(0,0,W-1,H-1,0xffffffff);
            MonitorState.panel(2,2,W-2,H-2,0xffc0c0c0);
            MonitorState.panel(3,3,W-3,TOP,active?0xff80000e:0xff444650);
            MonitorState.panel(4,TOP,W-4,H-4,0xff000000);
            MonitorState.panel(W-59,5,W-43,20,0xffe0e0e0);
            MonitorState.panel(W-56,15,W-46,17,0xff000000);
            MonitorState.panel(W-40,5,W-24,20,0xffe0e0e0);
            MonitorState.panel(W-21,5,W-5,20,0xffe0e0e0);
            MonitorState.panel(W-37,8,W-27,17,0xff000000);
            MonitorState.panel(W-36,10,W-28,16,0xffe0e0e0);
            MonitorState.queueText(title,9,8,0xffffffff);
            if(W>=405&&title.length()<17)MonitorState.queueText(captured?"F12 Release mouse     F10 Fullscreen":"Click to play     F10 Fullscreen",114,8,0xffffffff);
            MonitorState.queueText("X",W-16,8,0xff000000);
            if(game==null)MonitorState.queueText("Starting "+title+"...",W/2-54,H/2,0xffdddddd);
            MonitorState.flushText();
            if(game!=null){
                // The CRT stretches the *monitor* to 4:3. Preserve that aspect
                // inside an arbitrary window without changing the source mode.
                var view=PixelRenderer.fit(W-8,H-TOP-4,MonitorState.crt?4:game.w,MonitorState.crt?3:game.h);
                PixelRenderer.layer(slot,game,4+view.x(),TOP+view.y(),view.width(),view.height());
            }
            for(int n=0;n<3;n++)MonitorState.panel(W-4-3*n,H-3,W-2-3*n,H-1,0xff707070);
        }finally{MonitorState.popMatrix();}
    }
}
