package dev.industrialoc;

import java.io.*;
import java.util.Properties;
final class Configuration {
    private final File file;
    private final Properties values=new Properties();
    private boolean changed;
    Configuration(File file){this.file=file;}
    void load(){
        if(file.isFile())try(var in=new FileInputStream(file)){values.load(in);}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    boolean hasChanged(){return changed;}
    String getString(String key,String group,String def,String comment){
        String name=group+"."+key;
        if(!values.containsKey(name)){changed=true;values.setProperty(name,def);}
        return values.getProperty(name);
    }
    int getInt(String key,String group,int def,int min,int max,String comment){
        try{return Math.max(min,Math.min(max,Integer.parseInt(getString(key,group,String.valueOf(def),comment).trim())));}
        catch(NumberFormatException bad){return def;}
    }
    void save(){
        try(var out=new FileOutputStream(file)){values.store(out,"OpenAssembly 1.20.1 - restart Minecraft after editing");}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
}
