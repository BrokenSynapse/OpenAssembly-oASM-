package dev.industrialoc;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

final class TerminalGlyphs {
    static final int W=16,H=28,REVISION=7;
    static int width(int scale){return 8+2*scale;}
    static int height(int scale){if(scale==-1)return 10;if(scale==0)return 13;return 12+4*scale-(scale==4?1:0);}
    private static final Font FONT=font();
    private static Font font(){
        Font f=new Font("Consolas",Font.PLAIN,25);
        return f.getFamily().equalsIgnoreCase("Consolas")?f:new Font(Font.MONOSPACED,Font.PLAIN,24);
    }
    private static final Map<Integer,byte[]> cache=new LinkedHashMap<Integer,byte[]>(256,0.75f,true){
        protected boolean removeEldestEntry(Map.Entry<Integer,byte[]> e){return size()>2048;}
    };
    static synchronized byte[] mask(char c,int scale){
        return mask(c,scale,1);
    }
    static synchronized byte[] mask(char c,int scale,int density){
        return sizedMask(c,width(scale)*density,height(scale)*density);
    }
    static synchronized byte[] sizedMask(char c,int cw,int ch){
        int key=(cw<<24)|(ch<<16)|c;
        byte[] result=cache.get(key);
        if(result!=null)return result;
        BufferedImage image=new BufferedImage(cw,ch,BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g=image.createGraphics();
        try{

            g.setColor(Color.WHITE);
            String chars="\u2500\u2502\u250c\u2510\u2514\u2518\u251c\u2524\u252c\u2534\u253c\u2550\u2551\u2554\u2557\u255a\u255d\u2560\u2563\u2566\u2569\u256c";
            int i=chars.indexOf(c);
            if(c==0x2552 || c==0x2555){
                g.scale(cw/(double)W,ch/(double)H);
                int x=c==0x2552?7:0;
                g.fillRect(x,11,c==0x2552?W-7:9,2);
                g.fillRect(x,15,c==0x2552?W-7:9,2);
                g.fillRect(7,11,2,H-11);
            }else if(i>=0){
                g.scale(cw/(double)W,ch/(double)H);
                int[] arms={3,12,10,9,6,5,14,13,11,7,15};
                int a=arms[i%11];
                for(int d=i<11?0:-2;d<=2;d+=4){
                    int x=7+d,y=13+d;
                    if((a&1)!=0)g.fillRect(0,y,9+(a==5||a==10?d:-d),2);
                    if((a&2)!=0){int left=7+(a==5||a==10?d:-d);g.fillRect(left,y,W-left,2);}
                    if((a&4)!=0)g.fillRect(x,0,2,15+(a==5||a==10?d:-d));
                    if((a&8)!=0){int top=13+(a==5||a==10?d:-d);g.fillRect(x,top,2,H-top);}
                }
            }else{
                g.setFont(FONT.deriveFont(Math.min(ch*0.94f,cw*1.78f)));
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                FontMetrics fm=g.getFontMetrics();
                g.drawString(String.valueOf(c),(cw-fm.charWidth(c))/2,(ch-fm.getAscent()-fm.getDescent())/2+fm.getAscent());
            }
        }finally{g.dispose();}
        result=((java.awt.image.DataBufferByte)image.getRaster().getDataBuffer()).getData();cache.put(key,result);return result;
    }
    static int rgb565(int rgb){return (rgb>>8 & 0xf800)|(rgb>>5 & 0x7e0)|(rgb>>3 & 31);}
    static int blend(int fg,int bg,int a){
        int r=((fg>>>16&255)*a+(bg>>>16&255)*(255-a)+127)/255;
        int g=((fg>>>8&255)*a+(bg>>>8&255)*(255-a)+127)/255;
        int b=((fg&255)*a+(bg&255)*(255-a)+127)/255;
        return rgb565(r<<16|g<<8|b);
    }
}
