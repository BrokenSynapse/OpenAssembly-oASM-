import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.util.*;
import java.util.jar.*;

// Check binary contracts between retained Cleanroom classes and recompiled
// services. A successful javac pass alone cannot check existing callers.
public class LinkCheck {
 static Map<String,ClassNode> types=new HashMap<>();
 static Set<String> errors=new TreeSet<>();
 static boolean found(String owner,String name,String desc,boolean field) {
   if(owner.equals("java/lang/Object") && !field && name.equals("equals") && desc.equals("(Ljava/lang/Object;)Z")) return true;
   var node=types.get(owner);
   if(node==null) return !owner.startsWith("dev/industrialoc/")&& !owner.equals("java/lang/Object");
   if(field?node.fields.stream().anyMatch(f->f.name.equals(name)&&f.desc.equals(desc)):
       node.methods.stream().anyMatch(m->m.name.equals(name)&&m.desc.equals(desc)))return true;
   if(name.equals("<init>"))return false;
   for(var inter:node.interfaces)if(types.containsKey(inter)&&found(inter,name,desc,field))return true;
   return found(node.superName,name,desc,field);
 }
 static void check(String site,String owner,String name,String desc,boolean field) {
   if(!owner.startsWith("dev/industrialoc/"))return;
   if(!types.containsKey(owner)||!found(owner,name,desc,field))
       errors.add(site+" -> "+owner+"."+name+desc);
 }
 public static void main(String[] args)throws Exception{
   try(var jar=new JarFile(args[0])){
    for(var e:jar.stream().filter(e->e.getName().endsWith(".class")).toList()){
     var c=new ClassNode();new ClassReader(jar.getInputStream(e)).accept(c,0);types.put(c.name,c);
    }
   }
   for(var c:types.values())for(var m:c.methods)for(var i:m.instructions){
     var at=c.name+"."+m.name;
     if(i instanceof MethodInsnNode a)check(at,a.owner,a.name,a.desc,false);
     if(i instanceof FieldInsnNode a)check(at,a.owner,a.name,a.desc,true);
     if(i instanceof InvokeDynamicInsnNode a)for(var arg:a.bsmArgs)if(arg instanceof Handle h)check(at,h.getOwner(),h.getName(),h.getDesc(),false);
   }
   errors.forEach(System.out::println);
   System.out.println(types.size()+" compiled classes, "+errors.size()+" unresolved internal references");
   if(!errors.isEmpty())System.exit(1);
 }
}
