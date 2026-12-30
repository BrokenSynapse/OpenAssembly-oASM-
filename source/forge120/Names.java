import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;
import static org.objectweb.asm.Opcodes.*;

public class Names {
 static Map<String,String> names=new HashMap<>();
 static Map<String,byte[]> classes=new LinkedHashMap<>();
 static Map<String,List<String>> parents=new HashMap<>();
 static Map<String,String> reverse=new HashMap<>();
 static boolean production;
 static void index(byte[] b,boolean own) {
  var c=new ClassReader(b);
  String cls=c.getClassName();
  List<String> sup=new ArrayList<>();
  if(c.getSuperName()!=null)sup.add(c.getSuperName());
  sup.addAll(Arrays.asList(c.getInterfaces()));
  parents.put(cls,sup);
  if(!own)c.accept(new ClassVisitor(ASM9) {
   public MethodVisitor visitMethod(int access,String name,String desc,String sign,String[] ex){
    reverse.put(cls+" "+names.getOrDefault(name,name)+desc,name);
    return null;
   }
   public FieldVisitor visitField(int access,String name,String desc,String sign,Object v){
    reverse.put(cls+" "+names.getOrDefault(name,name)+":"+desc,name); return null;
   }
  },ClassReader.SKIP_CODE);
 }
 static String lookup(String cls,String key){
  String hit=reverse.get(cls+" "+key); if(hit!=null)return hit;
  for(String p:parents.getOrDefault(cls,List.of())){String found=lookup(p,key);if(found!=null)return found;}
  return null;
 }
 static byte[] convert(byte[] b){
  ClassReader c=new ClassReader(b); ClassWriter w=new ClassWriter(0);
  ClassVisitor output=production?w:new ClassVisitor(ASM9,w){
    public void visitInnerClass(String n,String outer,String inner,int access){
     if(n.endsWith("BlockEntityType$BlockEntitySupplier")||n.endsWith("MenuScreens$ScreenConstructor"))access=(access & ~6)|1;
     super.visitInnerClass(n,outer,inner,access);
    }
    public MethodVisitor visitMethod(int access,String n,String d,String s,String[] e){
     if(c.getClassName().endsWith("/MenuScreens") && n.equals("register"))access=(access & ~6)|1;
     return super.visitMethod(access,n,d,s,e);
    }
  };
  c.accept(new ClassRemapper(output,new Remapper(ASM9){
   public String mapMethodName(String owner,String name,String desc){
    if(!production)return names.getOrDefault(name,name);
    if(name.startsWith("<"))return name;
    String key=lookup(owner,name+desc);
    return key==null?name:key;
   }
   public String mapFieldName(String owner,String name,String desc){
    if(!production)return names.getOrDefault(name,name);
    String key=lookup(owner,name+":"+desc);
    return key==null?name:key;
   }
  }),production?0:ClassReader.SKIP_DEBUG);
  return w.toByteArray();
 }
 public static void main(String[] args)throws Exception{
  production=args.length>0;
  for(String line:Files.readAllLines(Path.of("work/map.txt"))){String[] kv=line.split(" ");names.put(kv[0],kv[1]);}
  for(String file:Files.readAllLines(Path.of("work/inputs"))){
   try(ZipFile z=new ZipFile(file)){
    var e=z.entries();while(e.hasMoreElements()){
     ZipEntry item=e.nextElement();String n=item.getName();
     if(!n.endsWith(".class")||n.startsWith("META-INF/")||n.equals("module-info.class")||classes.containsKey(n))continue;
     byte[] b=z.getInputStream(item).readAllBytes();
     classes.put(n,b); if(production)index(b,false);
    }
   }
  }
  if(!production){
   try(ZipOutputStream o=new ZipOutputStream(new FileOutputStream("work/dev.jar"))){
    o.setLevel(1);
    for(var e:classes.entrySet()){o.putNextEntry(new ZipEntry(e.getKey()));o.write(convert(e.getValue()));o.closeEntry();}
   }
  }else{
   Path src=Path.of(args[0]),dst=Path.of(args[1]);classes.clear();
   for(Path f:Files.walk(src).filter(f->f.toString().endsWith(".class")).toList()){
    byte[] b=Files.readAllBytes(f);index(b,true);classes.put(src.relativize(f).toString(),b);
   }
   for(var e:classes.entrySet()){
    Path path=dst.resolve(e.getKey());Files.createDirectories(path.getParent());Files.write(path,convert(e.getValue()));
   }
  }
  System.out.println(classes.size()+" classes mapped");
 }
}
