package dev.industrialoc;


/** Case-owned setup navigation. The pending field value is volatile until Enter. */
final class BiosSetup {
    enum Field {
        RAID("Create RAID 0 with"), DRIVE("Hard disk"), ENTRY("Boot partition"), DISK("Boot selected HDD"),
        OPTICAL("Boot optical drive"), EEPROM("Boot Assembly EEPROM"),
        FSB("Front-side bus"), CLOCK("CPU multiplier"), BOARD_RF("  FSB supply",0), CPU_A("  CPU A supply",1), CPU_B("  CPU B supply",2), GPU("GPU core"), GPU_MEMORY("GPU memory"), DRAM("DDR2 clock"), GPU0("  GPU 1 supply",5), GPU1("  GPU 2 supply",6), GPU2("  GPU 3 supply",7), GPU3("  GPU 4 supply",8), DIMM0("  DIMM 1 supply",3), DIMM1("  DIMM 2 supply",4), DIMM2("  DIMM 3 supply",17), DIMM3("  DIMM 4 supply",18), OFF("Power off"), DEFAULTS("Restore setup defaults");
        final String label;
        final int rail;
        Field(String label){this(label,-1);}
        Field(String label,int rail){this.label=label;this.rail=rail;}
    }
    interface Hardware {
        int value(Field field);
        int choices(Field field);
        String describe(Field field,int index);
        void apply(Field field,int index);
    }
    static final int BLUE=0x001575, WHITE=0xe4e8f2;
    private final Field[][] fields;
    private final String[] tabs={"Main","Boot","Recovery"};
    private int page,row,pending=-1;
    BiosSetup(boolean eepromBoot){
        this(eepromBoot,false);
    }
    BiosSetup(boolean eepromBoot,boolean raid){
        fields=new Field[][]{{Field.FSB,Field.BOARD_RF,Field.CLOCK,Field.CPU_A,Field.CPU_B,Field.GPU,Field.GPU_MEMORY,Field.GPU0,Field.GPU1,Field.GPU2,Field.GPU3,Field.DRAM,Field.DIMM0,Field.DIMM1,Field.DIMM2,Field.DIMM3},raid?new Field[]{Field.DRIVE,Field.RAID,Field.ENTRY,Field.DISK,Field.OPTICAL,Field.EEPROM}:eepromBoot?
            new Field[]{Field.DRIVE,Field.ENTRY,Field.DISK,Field.OPTICAL,Field.EEPROM}:
            new Field[]{Field.DRIVE,Field.ENTRY,Field.DISK,Field.OPTICAL},
            {Field.DEFAULTS,Field.OFF}};
    }
    void open(){page=0;row=0;pending=-1;}
    void key(int key,Hardware hw){
        boolean enter=key==28 || key==156;
        if(pending>=0){
            Field f=fields[page][row];
            if(enter){int v=pending;pending=-1;if(f!=Field.DEFAULTS || v==1)hw.apply(f,v);}
            else if(key==1 || key==14)pending=-1;
            else if(key==203||key==200||key==205||key==208)
                if(hw.choices(f)==Integer.MAX_VALUE) pending=(int)Math.max(0,Math.min(Integer.MAX_VALUE-1L,(long)pending+((key==203||key==208)?-1:1)));
                else pending=Math.floorMod(pending+((key==203||key==208)?-1:1),hw.choices(f));
        }else if(key==203||key==205||key==15){
            page=Math.floorMod(page+(key==203?-1:1),tabs.length);row=0;
        }else if(fields[page].length>0){
            if(key==200||key==208){do{row=Math.floorMod(row+(key==200?-1:1),fields[page].length);}while(hw.choices(fields[page][row])<0);}
            else if(enter){
                Field f=fields[page][row];
                if(hw.choices(f)>0)pending=hw.value(f);else hw.apply(f,0);
            }
        }
    }
    static final int WIDTH=80, HEIGHT=25;
    private static final int SIDEBAR=38;

    private static void put(char[][] canvas,int y,int x,int limit,String text){
        int length=Math.min(limit-x,text.length());
        text.getChars(0,length,canvas[y],x);
    }

    String[] lines(Hardware hw,String[] hardware,String status){
        char[][] canvas=new char[HEIGHT][WIDTH];
        for(char[] line:canvas)java.util.Arrays.fill(line,' ');
        put(canvas,0,1,WIDTH,"OpenAssembly BIOS Setup Utility");
        StringBuilder bar=new StringBuilder();
        for(int i=0;i<tabs.length;i++)bar.append(i==page?"[":" ").append(tabs[i]).append(i==page?"]  ":"   ");
        put(canvas,1,1,WIDTH,bar.toString());
        put(canvas,3,1,WIDTH,new String[]{"Clocks and power","Boot configuration","Recovery"}[page]);
        int right=page==0?SIDEBAR:WIDTH;
        for(int i=0;i<fields[page].length;i++){
            Field field=fields[page][i];
            int choices=hw.choices(field);
            if(choices<0)continue;
            boolean selected=i==row;
            String value=choices>0 && (field!=Field.DEFAULTS || pending>=0)
                    ?" ["+hw.describe(field,selected && pending>=0?pending:hw.value(field))+"]":"";
            put(canvas,5+i,0,right,(selected?"> ":"  ")+field.label+value);
        }
        if(page==0){
            put(canvas,3,SIDEBAR+2,WIDTH,"System information");
            int y=5;
            for(String item:hardware){
                for(int start=0;start<item.length() && y<HEIGHT-3;start+=WIDTH-SIDEBAR-2)
                    put(canvas,y++,SIDEBAR+2,WIDTH,item.substring(start));
            }
        }
        put(canvas,HEIGHT-3,1,WIDTH,status);
        put(canvas,HEIGHT-1,1,WIDTH,pending>=0?"Arrows: change   Enter: confirm   Backspace: cancel":"Left/Right: page   Up/Down: select   Enter: open");
        String[] lines=new String[HEIGHT];
        for(int y=0;y<HEIGHT;y++)lines[y]=new String(canvas[y]);
        return lines;
    }
    static long color(String line,int y,int x){
        int fg=WHITE,bg=BLUE;
        if(y==0 || y==3){fg=0xffffff;bg=0x090e21;}
        if(y==1){fg=0x0c1645;bg=WHITE;
            if(x>=line.indexOf('[')&&x<=line.indexOf(']')){fg=0xffffff;bg=BLUE;}}
        if(line.startsWith("> ") && x<SIDEBAR){fg=0x050916;bg=WHITE;}
        return ((long)fg<<24)|bg;
    }
}
