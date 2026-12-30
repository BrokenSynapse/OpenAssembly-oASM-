"""Translate the packaged Stitch key export for a freestanding C adapter."""
import ast
import io
from pathlib import Path


def editor_source(root, out, core):
    generate_key(root, out / "cerberus_stitch_generated.h", core)
    helpers = (root / "guest/cerberus_stitch.h").read_text().split("static int optical_bytes")[0]
    editor = (root / "guest/cerberus_editor.h").read_text()
    start = editor.index("        else if(k==2 && pos)")
    stop = editor.index("\n    }\n}", start)
    editor = editor[:start] + "        else stitch_key(k==2?715:k==6?717:k==127?8:k,&pos,&len);" + editor[stop:]
    editor = editor.replace("0xef6c76", "0x60cf79").replace("prompt,0x60cf79", "prompt,0xf0ab59")
    return helpers + editor


def load_key(module):
    """Decode the exported key function from the shared Stitch v1 executable."""
    p = 8
    def byte():
        nonlocal p
        p += 1
        return module[p-1]
    def leb(signed=False):
        value = shift = 0
        while shift < 35:
            b = byte()
            value |= (b & 127) << shift
            shift += 7
            if b < 128:
                return value - (1 << shift) if signed and b & 64 else value
        raise ValueError("Invalid Stitch module integer")
    def string():
        nonlocal p
        n = leb()
        p += n
        return module[p-n:p].decode()
    def block():
        ops = []
        while True:
            op = byte()
            if op == 11: return ops
            if op == 4:
                if byte()!=64: raise ValueError("Unsupported block type")
                arg = block()
            elif op in (32,16,65): arg = leb(op==65)
            elif op in (15,70,106,107,114): arg = None
            else: raise ValueError("Unsupported Stitch key opcode")
            ops.append((op,arg))
    imports = []
    while p<len(module):
        section = byte()
        length = leb()
        end = p + length
        if section==2:
            for _ in range(leb()):
                if string()!="stitch_v1": raise ValueError("Unknown Stitch ABI")
                imports.append(string())
                if byte()!=0: raise ValueError("Invalid Stitch import")
                leb()
        elif section==7:
            for _ in range(leb()):
                name=string()
                kind=byte()
                index=leb()
                if name=="key" and kind==0: target=index-len(imports)
        elif section==10:
            for i in range(leb()):
                size=leb()
                stop=p+size
                if i==target:
                    if leb()!=0: raise ValueError("Unsupported key locals")
                    return block(),imports
                p=stop
        p=end
    raise ValueError("Missing Stitch key export")


def generate_key(root, out, data):
    ops, imports = load_key(data)
    code = ["static const unsigned char stitch_module[]={" + ",".join(map(str, data)) + "};",
            "static void stitch_key(unsigned key,unsigned *pos,unsigned *len){"]
    def block(ops):
        stack = []
        for op, arg in ops:
            if op == 32:
                stack.append("key")
            elif op == 65:
                stack.append(str(arg))
            elif op in (70, 106, 107, 114):
                b, a = stack.pop(), stack.pop()
                stack.append("(" + a + {70:"==",106:"+",107:"-",114:"|"}[op] + b + ")")
            elif op == 4:
                code.append("if"+stack.pop()+"{")
                block(arg)
                code.append("}")
            elif op == 15:
                code.append("return;")
            elif op == 16:
                name = imports[arg]
                if name in ("size", "cursor"):
                    stack.append("*len" if name == "size" else "*pos")
                elif name == "erase":
                    b, a = stack.pop(), stack.pop()
                    code.append("stitch_erase("+a+","+b+",pos,len);")
                elif name in ("edit", "move"):
                    code.append("stitch_"+name+"("+stack.pop()+",pos,len);")
                else:
                    raise ValueError(name)
            else:
                raise ValueError(op)
        if stack:
            raise ValueError("Unbalanced key export")
    block(ops)
    out.write_text("\n".join(code + ["}"])+"\n")
