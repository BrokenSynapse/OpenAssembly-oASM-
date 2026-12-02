"""Buffered text pipelines for the Burmese interactive shell."""
import io
import os
import sys
import _ioc


class Pipe(io.StringIO):
    def write(self, text):
        if self.tell() + len(text) > 262144:
            raise ValueError("Shell pipe exceeds 256 Ki characters")
        return super().write(text)


def split(line):
    parts = []
    start = 0
    quote = ""
    escaped = False
    for index, char in enumerate(line):
        if escaped:
            escaped = False
        elif char == "\\" and quote != "'":
            escaped = True
        elif quote:
            if char == quote:
                quote = ""
        elif char in ("'", '"'):
            quote = char
        elif char in "|<>":
            parts.extend((line[start:index].strip(), char))
            start = index + 1
    parts.append(line[start:].strip())
    return parts


def run(line, execute):
    parts = split(line)
    commands = [parts[0]]
    source = dest = None
    for operator, value in zip(parts[1::2], parts[2::2]):
        if not value:
            raise ValueError("Missing command or redirection target")
        if operator == "|":
            if dest:
                raise ValueError("Output redirection must follow the last command")
            commands.append(value)
        else:
            if any(c in value for c in ("'", '"', chr(92))):
                import shlex
                names = shlex.split(value)
            else:
                names = value.split()
            if len(names) != 1:
                raise ValueError("Expected one redirection target")
            if operator == "<" and len(commands) == 1 and source is None:
                source = names[0]
            elif operator == ">" and dest is None:
                dest = os.path.abspath(names[0])
                if os.path.exists(dest) or not os.path.isdir(os.path.dirname(dest)):
                    raise ValueError("Expected a new file in an existing directory")
            else:
                raise ValueError("Unexpected redirection")
    if not commands[0]:
        raise ValueError("Missing command")
    old_in, old_out = sys.stdin, sys.stdout
    incoming = None
    try:
        if source:
            incoming = open(source)
        for i, command in enumerate(commands):
            sys.stdin = incoming if incoming is not None else old_in
            out = Pipe() if dest or i + 1 < len(commands) else None
            sys.stdout = out if out is not None else old_out
            execute(command)
            if incoming is not None:
                incoming.close()
            incoming = out
            if out is not None:
                out.seek(0)
        if dest:
            _ioc.install_file(dest.lstrip("/"), incoming.read().encode())
    finally:
        sys.stdin, sys.stdout = old_in, old_out
        if incoming is not None:
            incoming.close()
