package dev.industrialoc;
final class Bounds {
    static int clamp(long n,int min,int max){return (int)Math.max(min,Math.min(max,n));}
    static long clamp(long n,long min,long max){return Math.max(min,Math.min(max,n));}
    static float clamp(float n,float min,float max){return Math.max(min,Math.min(max,n));}
    static double clamp(double n,double min,double max){return Math.max(min,Math.min(max,n));}
}
