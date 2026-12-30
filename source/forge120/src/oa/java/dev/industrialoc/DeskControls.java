package dev.industrialoc;
import net.minecraft.client.Minecraft;
import static org.lwjgl.glfw.GLFW.*;
final class DeskControls {
    private static final int[] keys=new int[256];
    static {
        keys[1]=GLFW_KEY_ESCAPE;
        row(2,"1234567890-=");row(16,"QWERTYUIOP[]");row(30,"ASDFGHJKL;'`");row(43,"\\ZXCVBNM,./");
        keys[14]=259;keys[15]=258;keys[28]=257;keys[29]=341;keys[42]=340;keys[54]=344;
        keys[56]=342;keys[57]=32;keys[58]=280;keys[69]=282;keys[70]=281;
        for(int i=0;i<10;i++)keys[59+i]=GLFW_KEY_F1+i;
        keys[87]=GLFW_KEY_F11;keys[88]=GLFW_KEY_F12;
        keys[156]=335;keys[157]=345;keys[184]=346;keys[199]=268;keys[200]=265;keys[201]=266;
        keys[203]=263;keys[205]=262;keys[207]=269;keys[208]=264;keys[209]=267;keys[210]=260;keys[211]=261;
        int[] pad={82,79,80,81,75,76,77,71,72,73};
        for(int i=0;i<10;i++)keys[pad[i]]=GLFW_KEY_KP_0+i;
        keys[83]=330;keys[181]=331;keys[55]=332;keys[74]=333;keys[78]=334;
    }
    static void row(int start,String characters){for(int i=0;i<characters.length();i++)keys[start+i]=characters.charAt(i);}
    static long window(){return Minecraft.getInstance().getWindow().getWindow();}
    static int code(int glfw){for(int i=1;i<keys.length;i++)if(keys[i]==glfw)return i;return 0;}
    static boolean isKeyDown(int code){return keys[code]!=0&&glfwGetKey(window(),keys[code])==GLFW_PRESS;}
    static boolean repeating;
    static boolean isRepeatEvent(){return repeating;}
    static boolean isButtonDown(int button){return glfwGetMouseButton(window(),button)==GLFW_PRESS;}
    static boolean isGrabbed(){return glfwGetInputMode(window(),GLFW_CURSOR)==GLFW_CURSOR_DISABLED;}
    static double lastX,lastY;
    static void setGrabbed(boolean grab){
        glfwSetInputMode(window(),GLFW_CURSOR,grab?GLFW_CURSOR_DISABLED:GLFW_CURSOR_NORMAL);
        lastX=Minecraft.getInstance().mouseHandler.xpos();lastY=Minecraft.getInstance().mouseHandler.ypos();
    }
    static int getDX(){double x=Minecraft.getInstance().mouseHandler.xpos();int delta=(int)(x-lastX);lastX+=delta;return delta;}
    static int getDY(){double y=Minecraft.getInstance().mouseHandler.ypos();int delta=(int)(lastY-y);lastY-=delta;return delta;}
}
