"""Burmese terminal and completion adapter for Stitch."""
import builtins
import sys
import os
from _ioc import edit_key, edit_draw, edit_prompt

history = {"shell": [], "python": []}
commands = {"cd", "pwd", "ls", "python", "exit", "stitch", *getattr(sys, "burmese_commands", ())}


def completions(prefix, mode, namespace):
    start = len(prefix)
    while start and (prefix[start-1].isalnum() or prefix[start-1] in "_./-"):
        start -= 1
    if start == len(prefix):
        return []
    word = prefix[start:]
    if mode == "python":
        # Inspect namespaces without evaluating expressions or descriptors.
        parts = word.split(".")
        names = {**vars(builtins), **namespace}
        for part in parts[:-1]:
            obj = names.get(part)
            try:
                names = vars(obj)
            except TypeError:
                return []
        stem = parts[-1]
        choices = [s for s in names if isinstance(s,str) and s.startswith(stem)]
        if len(parts)==1:
            choices.extend(s for s in KEYWORDS if s.startswith(stem))
    else:
        folder, stem = os.path.split(word)
        choices = []
        try:
            for s in set(os.listdir(folder or ".")):
                if s.startswith(stem):
                    choices.append(s + ("/" if os.path.isdir(os.path.join(folder,s)) else ""))
        except OSError:
            pass
        if not folder and not prefix[:start].strip():
            choices.extend(s for s in commands if s.startswith(stem))
            choices.extend(s[:-3] for s in os.listdir("/bin") if s.endswith(".py") and s.startswith(stem))
    choices = sorted(set(choices))
    return [s[len(stem):] for s in choices]


def colors(text, mode, namespace):
    result = [THEME["argument"]] * len(text)
    first = True
    end = 0
    while end < len(text):
        start = end
        ch = text[start]
        end += 1
        if ch.isspace():
            continue
        if ch == "#":
            end = len(text)
        elif ch in ("'", '"'):
            close = text.find(ch, end)
            end = len(text) if close < 0 else close + 1
        elif ch.isalpha() or ch == "_":
            while end < len(text) and (text[end].isalnum() or text[end] == "_"):
                end += 1
        elif ch.isdigit():
            while end < len(text) and text[end].isdigit():
                end += 1
            if end + 1 < len(text) and text[end] == "." and text[end+1].isdigit():
                end += 2
                while end < len(text) and text[end].isdigit():
                    end += 1
        s = text[start:end]
        style = "argument"
        if s[0] == "#": style = "comment"
        elif s[0] in "'\"": style = "string"
        elif s[0].isdigit(): style = "number"
        elif mode == "shell" and first: style = "command"
        elif mode == "python" and s in KEYWORDS: style = "keyword"
        elif mode == "python" and (s in vars(builtins) or text.startswith("(", end)): style = "function"
        elif mode == "python" and s.isidentifier(): style = "variable"
        result[start:end] = [THEME[style]] * len(s)
        first = False
    return result


def readline(prompt, mode="shell", namespace=None):
    namespace = namespace or {}
    width = edit_prompt(prompt, THEME["prompt"])
    entries = history[mode]
    text, pos, draft, recall = "", 0, "", len(entries)
    cycle = None
    while True:
        offset = max(0, pos - width + 1)
        visible = text[offset:offset+width]
        palette = colors(visible, mode, namespace)
        matches = completions(text[:pos],mode,namespace)
        suffix = matches[0] if matches and pos == len(text) else ""
        ghost = suffix[:width-len(visible)]
        edit_draw(visible+ghost, palette+[THEME["suggestion"]]*len(ghost),pos-offset,False)
        key = edit_key()
        if key != 9: cycle = None
        if key in (4,10,13):
            edit_draw(visible,palette,pos-offset,True)
            if key == 4: raise EOFError
            if text and (not entries or entries[-1] != text):
                entries.append(text)
                del entries[:-32]
            return text
        if key in (16,14):
            if recall == len(entries): draft = text
            recall = min(len(entries),max(0,recall + (1 if key==14 else -1)))
            text = draft if recall==len(entries) else entries[recall]
            pos = len(text)
            continue
        if key == 9 or (key == 6 and suffix and pos == len(text)):
            if cycle is None:
                cycle = text[:pos], text[pos:], matches, 0
            prefix, tail, options, index = cycle
            if options:
                add = options[index % len(options)]
                text = prefix+add+tail
                pos = len(prefix)+len(add)
                cycle = prefix, tail, options, index+1
            continue
        def move(index):
            nonlocal pos
            pos = min(len(text),max(0,index))
        def erase(a,b):
            nonlocal text,pos
            a,b=max(0,a),min(len(text),b)
            text=text[:a]+text[b:]
            pos=a
        def edit(c):
            nonlocal text,pos
            if 32<=c<127 and len(text)<4096:
                text=text[:pos]+chr(c)+text[pos:]
                pos+=1
        run_key({2:715,6:717,127:8}.get(key,key),pos,len(text),move,erase,edit)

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


def run_key(key,pos,length,move,erase,edit):
    stack=[]
    def execute(ops):
        for op,arg in ops:
            if op==32: stack.append(key)
            elif op==65: stack.append(arg)
            elif op==15: return True
            elif op==4:
                if stack.pop() and execute(arg): return True
            elif op==16:
                name=IMPORTS[arg]
                if name=="cursor": stack.append(pos)
                elif name=="size": stack.append(length)
                elif name=="move": move(stack.pop())
                elif name=="edit": edit(stack.pop())
                elif name=="erase":
                    b=stack.pop()
                    erase(stack.pop(),b)
                else: raise ValueError("Unknown editor operation")
            else:
                b,a=stack.pop(),stack.pop()
                stack.append(a==b if op==70 else a+b if op==106 else a-b if op==107 else a|b)
    execute(KEY)
