"""Burmese native terminal editor."""
import builtins
from keyword import kwlist
import sys
import os
from _ioc import edit_key, edit_draw, edit_prompt

history = {"shell": [], "python": []}
commands = {"cd", "pwd", "ls", "python", "exit", *getattr(sys, "burmese_commands", ())}


def completions(prefix, mode, namespace):
    start = len(prefix)
    while start and (prefix[start-1].isalnum() or prefix[start-1] in "_./-"):
        start -= 1
    words = prefix[:start].split()
    if words and words[-1] in ('"', "'"):
        words.pop()
    if mode == "shell" and words in (["pkg"], ["pip"]):
        word = prefix[start:]
        actions = ("install", "list", "refresh", "update") if words[0] == "pkg" else ("install", "list", "refresh", "--help", "-h")
        return [name[len(word):] for name in actions if name.startswith(word) and name != word]
    if mode == "shell" and words in (["pkg", "install"], ["pkg", "update"], ["pip", "install"],
                                     ["pip", "install", "-U"], ["pip", "install", "--upgrade"]):
        from package_repo import packages
        word = prefix[start:]
        options = sorted(packages or {})
        if words == ["pip", "install"]:
            options += ["--upgrade", "-U"]
        return [name[len(word):] for name in options if name.startswith(word) and name != word]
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
            try:
                choices.extend(s[:-3] for s in os.listdir("/bin") if s.endswith(".py") and s.startswith(stem))
            except OSError:
                pass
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
    previous_prefix, matches = None, []
    while True:
        offset = max(0, pos - width + 1)
        visible = text[offset:offset+width]
        palette = colors(text, mode, namespace)[offset:offset+width]
        prefix = text[:pos]
        if prefix != previous_prefix:
            previous_prefix = prefix
            matches = completions(prefix, mode, namespace)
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
        if key == 2:
            pos = max(0, pos - 1)
        elif key == 6:
            pos = min(len(text), pos + 1)
        elif key in (8, 127) and pos:
            text = text[:pos-1] + text[pos:]
            pos -= 1
        elif 32 <= key < 127 and len(text) < 4096:
            text = text[:pos] + chr(key) + text[pos:]
            pos += 1

KEYWORDS = frozenset(kwlist)
THEME = {
    "prompt": 0xf0ab59, "argument": 0xeee7d5, "command": 0xffc36b,
    "comment": 0x969087, "string": 0xa7ce85, "number": 0x80c9df,
    "keyword": 0xffad58, "function": 0xffd78c, "variable": 0xe7c7a0,
    "suggestion": 0x85858e,
}
