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


def generate(root, out):
    import pycdlib
    iso = pycdlib.PyCdlib()
    iso.open(str(root.parent / "src/industrialOc/resources/assets/industrialoc/wasm/stitch.iso"))
    binary = io.BytesIO()
    iso.get_file_from_iso_fp(binary, iso_path="/STITCH.WAS;1")
    iso.close()
    generate_key(root, out, binary.getvalue())


def generate_key(root, out, data):
    # Use the same ABI decoder as Burmese without importing its guest-only drivers.
    adapter = root / "stitch/burmese.py"
    tree = ast.parse(adapter.read_text())
    decoder = next(node for node in tree.body if isinstance(node, ast.FunctionDef) and node.name == "load_key")
    namespace = {}
    exec(compile(ast.Module([decoder], []), str(adapter), "exec"), namespace)
    ops, imports = namespace["load_key"](data)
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
