package dev.industrialoc;

public final class BiosSetupTest {
    static final class Hardware implements BiosSetup.Hardware {
        int clock=1, changes;
        public int choices(BiosSetup.Field f){return f==BiosSetup.Field.CLOCK?4:f==BiosSetup.Field.DEFAULTS?2:0;}
        public int value(BiosSetup.Field f){return f==BiosSetup.Field.CLOCK?clock:0;}
        public String describe(BiosSetup.Field f,int i){return Integer.toString(i);}
        public void apply(BiosSetup.Field f,int i){changes++;if(f==BiosSetup.Field.CLOCK)clock=i;}
    }
    public static void main(String[] args){
        for(boolean oc:new boolean[]{false,true}){
            BiosSetup bios=new BiosSetup(oc);
            Hardware hw=new Hardware();
            bios.key(205,hw);bios.key(205,hw);bios.key(28,hw);bios.key(205,hw);
            check(hw.clock==1 && bios.lines(hw,new String[0],"")[5].contains("[2]"));
            bios.key(14,hw);check(hw.changes==0);
            bios.key(28,hw);bios.key(200,hw);bios.key(156,hw);check(hw.clock==0 && hw.changes==1);
            bios.key(205,hw);bios.key(28,hw);bios.key(28,hw);check(hw.changes==1);
            bios.key(28,hw);bios.key(205,hw);bios.key(28,hw);check(hw.changes==2);
            bios.open();check(bios.lines(hw,new String[0],"")[1].contains("[Main]"));
        }
        System.out.println("BIOS page navigation, edit, cancel, commit and recovery confirmation passed.");
    }
    static void check(boolean b){if(!b)throw new AssertionError();}
}
