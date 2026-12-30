package dev.industrialoc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Compose K9 application frames in stacking order without changing the
 * monitor mode or any process's framebuffer. Only F10 hides the rail. */
final class AppWindows {
    // Positive keys identify ordinary processes, negative keys identify local
    // game grants. A focus change raises a frame and never minimizes a sibling.
    private static final Map<PixelDisplay,Stack> windows=new WeakHashMap<>();
    private WindowGesture.Box frame;
    private WindowGesture gesture;
    private boolean maximized,captured,minimized,fullscreen;
    private PrivateDesktop game;
    private int w,h;
    private static final int TOP=22;
    private static final int[] BARS={14,8,12,5,16};
    static final class Stack {
        final Map<Integer,AppWindows> byId=new LinkedHashMap<>();
        final ArrayList<Integer> order=new ArrayList<>();
        int current,pressed;
        private static final int SWALLOW=Integer.MAX_VALUE;
        private static boolean live(int id,int mask,int[] tasks){
            if(id<0)return (mask&(1<<-id))!=0;
            for(int task:tasks)if(Math.abs(task)==id)return true;
            return false;
        }
        void sync(PixelDisplay p,int mask){
            int[] tasks=p.guiText.func_74759_k("K9Apps");
            order.removeIf(id->!live(id,mask,tasks));
            byId.keySet().removeIf(id->!live(id,mask,tasks));
            for(int task:tasks)add(Math.abs(task),null,p);
            for(int i=1;i<=6;i++)if((mask&(1<<i))!=0){
                var worker=PrivateDesktop.game(p,i);
                if(worker!=null)add(-i,worker,p);
            }
            int focus=mask>>8;
            raise(focus==0?p.guiText.func_74762_e("K9Active"):-focus);
        }
        private void add(int id,PrivateDesktop game,PixelDisplay p){
            AppWindows a=byId.get(id);
            if(a==null||a.game!=game){
                a=new AppWindows();a.game=game;
                byId.put(id,a);order.remove((Integer)id);order.add(id);
            }
            if(game==null)a.fit(K9Icons.logicalWidth(p),K9Icons.logicalHeight(p));
            else game.window.fit(K9Icons.logicalWidth(p),K9Icons.logicalHeight(p));
        }
        void raise(int id){
            if(current==id)return;
            var last=byId.get(current);
            if(last!=null)last.release();
            current=id;
            var a=byId.get(id);
            if(a!=null){
                a.minimized=false;
                order.remove((Integer)id);order.add(id);
            }
        }
        void focus(RackDisplayScreen screen,int target){
            if(current==target)return;
            GameInput.close(screen);
            if(current>0)command(screen,current,1);
            if(current<0||target<0)PrivateDesktop.focus(screen,Math.max(0,-current),Math.max(0,-target));
            if(target>0)command(screen,target,0);
        }
        void minimize(RackDisplayScreen screen,int id){
            var a=byId.get(id);
            if(a!=null){a.minimized=true;a.release();}
            if(id==current){
                // Hand control to the next visible process in stacking order.
                for(int j=order.size()-1;j>=0;j--){
                    int next=order.get(j);
                    if(!byId.get(next).minimized){focus(screen,next);return;}
                }
                focus(screen,0);
            }
        }
    }
    private void release(){
        fullscreen=captured=false;gesture=null;
        if(game!=null)game.window.release();
    }
    private boolean full(){return game==null?fullscreen:game.window.fullscreen;}
    private static Stack stack(PixelDisplay p,int mask){
        Stack s=windows.computeIfAbsent(p,ignored->new Stack());
        s.sync(p,mask);
        return s;
    }
    private static AppWindows active(PixelDisplay p){
        if(p==null||p.guiText.func_74762_e("K9Active")==0)return null;
        var s=stack(p,PrivateDesktop.buttons(p));
        return s.byId.get(s.current);
    }
    void fit(int width,int height){
        if(w==width&&h==height)return;
        w=width;h=height;gesture=null;
        int bw=Math.min(frame==null?568:frame.w(),w-50);
        int bh=Math.min(frame==null?446:frame.h(),h-16);
        int l=frame==null?(w+34-bw)/2:Bounds.clamp(frame.x(),34,w-bw);
        int t=frame==null?(h-bh)/2:Bounds.clamp(frame.y(),0,h-bh);
        frame=new WindowGesture.Box(l,t,bw,bh);
    }
    WindowGesture.Box bounds(){return game!=null?game.window.bounds():maximized?new WindowGesture.Box(34,0,w-34,h):frame;}
    PixelRenderer.View viewport(int width,int height){
        if(fullscreen)return PixelRenderer.fit(w,h,width,height);
        var b=bounds();
        var fit=PixelRenderer.fit(b.w()-8,b.h()-TOP-4,width,height);
        return new PixelRenderer.View(b.x()+4+fit.x(),b.y()+TOP+fit.y(),fit.width(),fit.height());
    }
    boolean drag(int kind,int x,int y){
        if(kind==0&&!maximized)gesture=WindowGesture.begin(frame,244,164,w,h,x,y,60);
        if(gesture==null)return false;
        frame=gesture.at(x,y);
        if(kind==2)gesture=null;
        return true;
    }
    void maximize(){gesture=null;maximized=!maximized;}
    static boolean key(RackDisplayScreen screen,int code){
        if(code!=68&&code!=88)return false;
        var video=RackVideo.at(net.minecraft.client.Minecraft.func_71410_x().field_71441_e,screen.panel);
        var a=active(video==null?null:video.pixels);
        if(a==null)return false;
        if(!org.lwjgl.input.Keyboard.isRepeatEvent()){
            if(code==68){a.fullscreen=!a.fullscreen;a.captured=false;GameInput.close(screen);}
            if(code==88){a.fullscreen=a.captured=false;GameInput.close(screen);}
        }
        return true;
    }
    static PixelDisplay controls(PixelDisplay p){
        var a=active(p);
        return a!=null&&a.captured?p.layers.getOrDefault(p.guiText.func_74762_e("K9Active"),p):p;
    }
    private static void command(RackDisplayScreen screen,int id,int op){
        RackInteractions.NET.sendToServer(new RackDisplayPointer(screen.panel,RackDisplayPointer.K9_APP,id>>>16,id&65535,op));
    }
    private static boolean contains(WindowGesture.Box b,int x,int y){
        return b!=null&&x>=b.x()&&y>=b.y()&&x<b.x()+b.w()&&y<b.y()+b.h();
    }
    private static int tag(PixelDisplay p){
        return p.palette.length==256&&(p.palette[207]&0xffff00)==0x4b3900?p.palette[207]&255:0;
    }
    private static WindowGesture.Box guest(PixelDisplay p){
        if(tag(p)<2)return null;
        int pos=p.palette[208]&0xffffff,size=p.palette[209]&0xffffff;
        return new WindowGesture.Box(pos>>>12,pos&4095,size>>>12,size&4095);
    }
    private static WindowGesture.Box popup(PixelDisplay p){
        int tag=tag(p);
        if(tag<3)return null;
        int pos=p.palette[210]&0xffffff;
        return switch(tag){
            case 3->new WindowGesture.Box(34,3,149,217);
            case 4->new WindowGesture.Box(160,171,354,132);
            case 5->new WindowGesture.Box(pos>>>12,pos&4095,364,124);
            default->new WindowGesture.Box(pos>>>12,pos&4095,154,(tag-16)*20+8);
        };
    }
    static int taskAt(PixelDisplay p,int mask,int x,int y){
        if(x<2||x>=32)return 0;
        int index=0,extent=Math.min(30,K9Icons.spacing(p,mask));
        for(int id=1;id<=6;id++)if((mask&(1<<id))!=0){
            int top=K9Icons.buttonY(p,mask,index++);
            if(y>=top&&y<top+extent)return -id;
        }
        for(int task:p.guiText.func_74759_k("K9Apps")){
            int top=K9Icons.buttonY(p,mask,index++);
            if(y>=top&&y<top+extent)return Math.abs(task);
        }
        return 0;
    }
    static boolean pointer(RackDisplayScreen screen,PixelDisplay p,int kind,int px,int py,int button){
        int mask=PrivateDesktop.buttons(p);
        Stack s=stack(p,mask);
        int w=K9Icons.logicalWidth(p),h=K9Icons.logicalHeight(p);
        int x=px*w/p.w,y=py*h/p.h;
        var active=s.byId.get(s.current);
        if(kind==0)s.pressed=0;
        if(active!=null&&(active.captured||active.game!=null&&active.game.window.captured))return true;
        if(kind==1||kind==2){
            int owner=s.pressed;
            if(kind==2)s.pressed=0;
            if(owner==0)return false;
            var a=s.byId.get(owner);
            if(a!=null)a.route(screen,p,s,owner,kind,x,y,button);
            return true;
        }
        if(active!=null&&active.full()){
            if(kind==0)s.pressed=s.current;
            active.route(screen,p,s,s.current,kind,x,y,button);
            return true;
        }
        if(s.current==0&&tag(p)>=3)return false;
        if(kind==0&&button==0&&x<34){
            int id=taskAt(p,mask,x,y);
            if(id!=0){
                s.pressed=Stack.SWALLOW;
                if(s.current==id)s.minimize(screen,id);
                else s.focus(screen,id);
                return true;
            }
            int slot=K9Icons.guestRail(p)>>4,top=h-37-33*slot;
            if(s.current!=0&&slot>0&&y>=top&&y<top+30){
                s.pressed=Stack.SWALLOW;s.focus(screen,0);return true;
            }
        }
        if(s.current==0&&contains(guest(p),x,y))return false;
        for(int j=s.order.size()-1;j>=0;j--){
            int id=s.order.get(j);
            var a=s.byId.get(id);
            if(a.minimized||!contains(a.bounds(),x,y))continue;
            if(kind==0){
                // Minimize a background window without first activating it.
                var b=a.bounds();
                int u=x-b.x(),v=y-b.y();
                if(button==0&&v>=5&&v<TOP&&u>=b.w()-60&&u<b.w()-41){
                    s.pressed=Stack.SWALLOW;s.minimize(screen,id);return true;
                }
                s.pressed=id;
                s.focus(screen,id);
            }else if(id!=s.current)return true;
            a.route(screen,p,s,id,kind,x,y,button);
            return true;
        }
        if(kind==0)s.focus(screen,0);
        return false;
    }
    private void route(RackDisplayScreen screen,PixelDisplay p,Stack s,int id,int kind,int x,int y,int button){
        if(game!=null){
            if(!game.acceptsPointer())return;
            int width=K9Icons.logicalWidth(p),height=K9Icons.logicalHeight(p);
            if(game.window.pointer(kind,x,y,button,width,height))game.closeWindow(screen);
            return;
        }
        if(!fullscreen&&button==0&&drag(kind,x,y))return;
        var b=bounds();
        int u=x-b.x(),v=y-b.y();
        if(!fullscreen&&kind==0&&button==0&&v<TOP){
            if(u>=b.w()-22)command(screen,id,2);
            else if(u>=b.w()-41)maximize();
            else if(u>=b.w()-60&&v>=5)s.minimize(screen,id);
            s.pressed=Stack.SWALLOW;
            return;
        }
        var child=p.layers.get(id);
        if(child==null||child.w<=0||child.h<=0)return;
        if(child.guiText.func_74767_n("GameInput")){
            if(kind==0)captured=true;
            return;
        }
        var view=viewport(child.w,child.h);
        int cx=Math.floorDiv((x-view.x())*child.w,view.width());
        int cy=Math.floorDiv((y-view.y())*child.h,view.height());
        if((kind==0||kind==3)&&(cx<0||cy<0||cx>=child.w||cy>=child.h))return;
        RackInteractions.NET.sendToServer(new RackDisplayPointer(screen.panel,kind+4,
            Bounds.clamp(cx,0,child.w-1),Bounds.clamp(cy,0,child.h-1),button));
    }
    static void draw(PixelDisplay p,int width,int height,boolean departing){
        if(p.w<=0||p.h<=0)return;
        int mask=PrivateDesktop.buttons(p);
        Stack s=stack(p,mask);
        if(s.order.isEmpty())return;
        var fit=MonitorState.crt?new PixelRenderer.View(0,0,width,height):PixelRenderer.fit(width,height,p.w,p.h);
        MonitorState.pushMatrix();
        try{
            MonitorState.translate(fit.x(),fit.y(),0);
            MonitorState.scale(fit.width()/(double)K9Icons.logicalWidth(p),fit.height()/(double)K9Icons.logicalHeight(p),1);
            // A maximized opaque frame covers every lower application.
            int start=0;
            for(int j=s.order.size()-1;j>=0;j--){
                var a=s.byId.get(s.order.get(j));
                if(!a.minimized&&(a.full()||(a.game==null?a.maximized:a.game.window.maximized))){start=j;break;}
            }
            for(int j=start;j<s.order.size();j++){
                int id=s.order.get(j);
                var a=s.byId.get(id);
                if(a.minimized)continue;
                if(a.game!=null)a.game.drawWindow(p,id==s.current);
                else a.drawFrame(LiveScanout.view(p.layers.get(id)),id,id==s.current);
                if(a.full())return;
            }
            if(s.current==0){
                PixelRenderer.foreground(p,guest(p),departing);
                PixelRenderer.foreground(p,popup(p),departing);
            }
            int index=Integer.bitCount(mask&255);
            int extent=Math.min(30,K9Icons.spacing(p,mask));
            for(int task:p.guiText.func_74759_k("K9Apps")){
                int top=K9Icons.buttonY(p,mask,index++);
                boolean on=Math.abs(task)==s.current;
                MonitorState.pushMatrix();
                try{
                    MonitorState.translate(0,top,0);
                    MonitorState.scale(1,extent/30.0,1);
                    MonitorState.panel(2,0,32,30,on?0xff19191d:0xff606066);
                    MonitorState.panel(4,2,30,28,0xff27282c);
                    if(on)MonitorState.panel(2,2,4,28,0xffe7341a);
                    if(task<0){
                        for(int j=0;j<5;j++)MonitorState.panel(8+j*4,BARS[j],10+j*4,23,0xffa1ec4b);
                    }else MonitorState.queueText(""+task,10,10,0xffffffff);
                    MonitorState.flushText();
                }finally{MonitorState.popMatrix();}
            }
        }finally{MonitorState.popMatrix();}
    }
    private void drawFrame(PixelDisplay child,int id,boolean focused){
        if(fullscreen){
            MonitorState.panel(0,0,w,h,0xff000000);
            if(child!=null)PixelRenderer.layer(7+id%8,child,0,0,w,h);
            return;
        }
        var b=bounds();
        int l=b.x(),t=b.y(),r=l+b.w(),d=t+b.h();
        MonitorState.panel(l,t,r,d,0xff141416);
        MonitorState.panel(l,t,r-1,d-1,0xffeeeeee);
        MonitorState.panel(l+2,t+2,r-2,d-2,0xffbcbcbc);
        MonitorState.panel(l+3,t+3,r-3,t+TOP,focused?0xff80000e:0xff444650);
        MonitorState.panel(l+4,t+TOP,r-4,d-4,0xff000000);
        for(int n=0;n<3;n++)MonitorState.panel(r-59+19*n,t+5,r-43+19*n,t+20,0xffd4d4d4);
        MonitorState.panel(r-56,t+15,r-46,t+17,0xff000000);
        MonitorState.panel(r-37,t+8,r-27,t+17,0xff000000);
        MonitorState.panel(r-36,t+10,r-28,t+16,0xffd4d4d4);
        MonitorState.queueText("X",r-16,t+8,0xff000000);
        String title=child!=null&&RecordTracks.player(child.palette)?"HOWL":"Application "+id;
        MonitorState.queueText(title,l+9,t+8,0xffffffff);
        if(captured)MonitorState.queueText("F12 Release",l+107,t+8,0xffffffff);
        MonitorState.flushText();
        if(child==null)return;
        if(child.w>0&&child.h>0){
            var v=viewport(child.w,child.h);
            PixelRenderer.layer(7+id%8,child,v.x(),v.y(),v.width(),v.height());
        }else RackDisplayScreen.drawAt(child,l+4,t+TOP,b.w()-8,b.h()-TOP-4,false);
    }
}
