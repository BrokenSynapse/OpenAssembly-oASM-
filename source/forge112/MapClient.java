import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;
import org.objectweb.asm.tree.*;

// Compile-only API view of the player's local Minecraft installation.
// Map vanilla member references in inherited classes as well as the declaring owner.
public class MapClient extends Remapper {
    Map<String,String> types=new HashMap<>(),members=new HashMap<>(),parents=new HashMap<>();
    public String map(String name){return types.getOrDefault(name,name);}
    String member(String owner,String name,String sig){
        for(String c=owner;c!=null;c=parents.get(c)){
            String n=members.get(c+"."+name+sig);
            if(n!=null)return n;
        }
        return name;
    }
    public String mapMethodName(String o,String n,String d){return member(o,n,d);}
    public String mapFieldName(String o,String n,String d){return member(o,n,"");}
    public static void main(String[] args)throws Exception{
        var m=new MapClient();
        try(var srgs=new JarFile(args[0]);var vanilla=new JarFile(args[1]);var out=new JarOutputStream(Files.newOutputStream(Path.of(args[2])))){
            String owner="";
            for(String l:new String(srgs.getInputStream(srgs.getEntry("deobf_data-1.12.2.tsrg")).readAllBytes()).split("\\R")){
                String[] a=l.strip().split("\\s+");
                if(a.length<2)continue;
                if(!l.startsWith("\t"))m.types.put(owner=a[0],a[1]);
                else m.members.put(owner+"."+a[0]+(a.length==3?a[1]:""),a[a.length-1]);
            }
            var input=args.length>3?srgs:vanilla;
            var classes=input.stream().filter(e->e.getName().endsWith(".class")).toList();
            for(var e:classes){
                ClassReader r=new ClassReader(input.getInputStream(e));
                m.parents.put(r.getClassName(),r.getSuperName());
            }
            for(var e:classes){
                ClassReader r=new ClassReader(input.getInputStream(e));
                ClassWriter w=new ClassWriter(0);
                var node=new ClassNode();
                r.accept(new ClassRemapper(node,m),0);
                // Forge supplies these extensions at launch. Recreate only the
                // compile signatures in the temporary, undistributed classpath.
                if(node.name.equals("net/minecraft/item/Item")||node.name.equals("net/minecraft/block/Block")){
                    node.superName="net/minecraftforge/registries/IForgeRegistryEntry$Impl";
                    node.signature="L"+node.superName+"<L"+node.name+";>;";
                    for(var method:node.methods)
                        if(method.name.equals("func_149711_c")||method.name.equals("<init>"))
                            method.access=method.access&~6|1;
                }
                if(node.name.equals("net/minecraft/creativetab/CreativeTabs")){
                    // Forge assigns a free tab index for its one-argument constructor.
                    var ctor=node.visitMethod(1,"<init>","(Ljava/lang/String;)V",null,null);
                    ctor.visitCode();
                    ctor.visitVarInsn(Opcodes.ALOAD,0);
                    ctor.visitInsn(Opcodes.ICONST_0);
                    ctor.visitVarInsn(Opcodes.ALOAD,1);
                    ctor.visitMethodInsn(Opcodes.INVOKESPECIAL,node.name,"<init>","(ILjava/lang/String;)V",false);
                    ctor.visitInsn(Opcodes.RETURN);
                    ctor.visitMaxs(3,2);
                    ctor.visitEnd();
                }
                if(node.name.equals("net/minecraft/tileentity/TileEntity"))
                    node.visitMethod(257,"getTileData","()Lnet/minecraft/nbt/NBTTagCompound;",null,null);
                if(node.name.equals("net/minecraft/item/ItemStack"))
                    node.visitMethod(257,"serializeNBT","()Lnet/minecraft/nbt/NBTTagCompound;",null,null);
                if(node.name.equals("net/minecraft/client/renderer/block/model/ModelBakery"))
                    node.visitMethod(265,"registerItemVariants","(Lnet/minecraft/item/Item;[Lnet/minecraft/util/ResourceLocation;)V",null,null);
                if(node.name.equals("net/minecraft/client/renderer/block/model/IBakedModel")){
                    // The Cleanroom wrapper forwards these mapped vanilla methods at runtime.
                    // Only the client perspective extension is called by our source here.
                    node.methods.clear();
                    node.visitMethod(1025,"handlePerspective","(Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;)Lorg/apache/commons/lang3/tuple/Pair;",null,null);
                }
                node.accept(w);
                out.putNextEntry(new JarEntry(m.map(r.getClassName())+".class"));
                out.write(w.toByteArray());out.closeEntry();
            }
        }
    }
}
