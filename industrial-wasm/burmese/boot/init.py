"""Burmese interactive shell. Run each application in its own module namespace."""
import os
import sys

sys.path.insert(0, "/lib")


editor = None
aliases = {}
file_and_device_commands = (
    "components", "lshw", "address", "uptime", "echo", "cat", "head", "grep",
    "rm", "mv", "wget", "pastebin", "pip", "pkg", "upgrade", "tree", "find", "du", "cp", "touch", "which", "list",
)
sys.burmese_commands = file_and_device_commands + (
    "clear", "cls", "bg", "fg", "alias", "unalias", "set", "unset", "time", "source", "sleep", "help",
)


def execute(line, foreground=True):
    prefix, separator, command = line.strip().partition(" ")
    if prefix in ("bg", "fg") and separator and command.strip():
        from tasks import start
        lane = None
        if command.startswith("-j "):
            index, space, command = command[3:].strip().partition(" ")
            if not space or not command.strip():
                raise ValueError("Usage: bg|fg [-j CPU] COMMAND")
            lane = int(index)
        task = start(execute, command, False, foreground=prefix == "fg", lane=lane)
        print("Task", task)
        return
    if any(op in line for op in "|<>"):
        from shell_pipe import run
        return run(line, execute_simple)
    if foreground and (prefix == "python" or prefix.endswith((".py", ".wasm"))):
        from tasks import start
        return start(execute_simple, line, foreground=True)
    return execute_simple(line)


def execute_simple(line):
    global editor
    if any(c in line for c in ("'", '"', "\\")):
        import shlex
        args = shlex.split(line)
    else:
        args = line.split()
    if not args:
        return
    command, *rest = args
    seen = set()
    while command in aliases:
        if command in seen:
            raise ValueError("Recursive alias: " + command)
        seen.add(command)
        replacement = aliases[command]
        command, *rest = [*replacement, *rest]
    if command == "help":
        if rest == ["pip"]:
            from package_repo import pip_help
            pip_help()
        else:
            print(" ".join(sorted({"cd", "pwd", "ls", "python", "exit", *sys.burmese_commands})))
            print("Use pip --help for OpenAssembly packages.")
    elif command == "alias":
        if not rest:
            for name, words in sorted(aliases.items()):
                print(name, "=", " ".join(words))
        elif len(rest) >= 2:
            aliases[rest[0]] = rest[1:]
        else:
            print("Usage: alias NAME COMMAND [ARG ...]")
    elif command == "unalias":
        for name in rest:
            aliases.pop(name, None)
    elif command == "set":
        if not rest:
            for name in sorted(os.environ):
                print(name + "=" + os.environ[name])
        elif len(rest) == 2:
            os.environ[rest[0]] = rest[1]
        else:
            print("Usage: set NAME VALUE")
    elif command == "unset":
        for name in rest:
            os.environ.pop(name, None)
    elif command == "source" and len(rest) == 1:
        with open(rest[0]) as script:
            for entry in script:
                if entry.strip() and not entry.lstrip().startswith("#"):
                    execute(entry.rstrip())
    elif command == "time" and rest:
        import shlex
        from _ioc import system_info
        start = system_info()[2]
        execute(shlex.join(rest))
        print((system_info()[2] - start) / 20, "s")
    elif command == "sleep" and len(rest) == 1:
        from _ioc import epoch_barrier, system_info
        import math
        end = system_info()[2] + math.ceil(float(rest[0]) * 20)
        while system_info()[2] < end:
            epoch_barrier()
    elif command in file_and_device_commands:
        from shell_tools import run
        try:
            run(command, rest)
        except IndexError:
            raise ValueError(command + ": missing argument") from None
    elif command == "cd":
        os.chdir(rest[0] if rest else "/home")
    elif command in ("clear", "cls"):
        sys.stdout.write("\f")
        sys.stdout.flush()
    elif command == "pwd":
        print(os.getcwd())
    elif command == "ls":
        print("  ".join(sorted(os.listdir(rest[0] if rest else "."))))
    elif command == "python" and not rest:
        from ioc_repl import interact
        interact(readline=editor)
    else:
        if command.endswith(".wasm"):
            from _ioc import run_wasm
            path = os.path.abspath(command)
            if not os.path.isfile(path):
                raise ValueError("File not found: " + path)
            print("Exit", run_wasm(path, *rest))
            return
        if command == "python":
            command, *rest = rest
        if "/" in command or command.endswith(".py"):
            path = os.path.abspath(command)
        else:
            path = "/bin/" + command + ".py"
        if not os.path.isfile(path):
            raise ValueError("File not found: " + path)
        previous_args, previous_path = sys.argv, sys.path[:]
        try:
            sys.argv = [path, *rest]
            sys.path.insert(0, os.path.dirname(path))
            if path.endswith(".py"):
                # Regular source commands do not need the zip/directory importer search.
                with open(path, "rb") as script:
                    program = compile(script.read(), path, "exec", dont_inherit=True)
                parent = sys.modules["__main__"]
                module = type(sys)("__main__")
                module.__file__ = path
                module.__package__ = ""
                sys.modules["__main__"] = module
                try:
                    exec(program, vars(module))
                finally:
                    sys.modules["__main__"] = parent
            else:
                import runpy
                runpy.run_path(path, run_name="__main__")
        finally:
            sys.argv = previous_args
            sys.path[:] = previous_path


if __name__ == "__main__":
    os.chdir("/home")
    import _ioc
    if hasattr(_ioc,"boot_banner"):
        _ioc.boot_banner()
    else:
        print("Burmese | Python", sys.version.split()[0])
    from line_editor import readline
    editor = readline
    started = False
    while True:
        try:
            # BEGIN default shell
            if not os.path.isfile("/home/stitch.py"):
                started = False
            elif not started:
                started = True
                with open("/home/stitch.py", "rb") as source:
                    data = source.read()
                    if not data.startswith(b"# Stitch shell v1\n"):
                        raise ValueError("Unrecognized stitch.py")
                    program = compile(data, "/home/stitch.py", "exec")
                    del data
                exec(program, {"__name__": "__main__", "__file__": "/home/stitch.py"})
                print("Returned to Burmese.")
            # END default shell
            line = (editor or input)(os.getcwd() + " # ")
            if line.strip() == "exit":
                break
            execute(line)
        except EOFError:
            break
        except (KeyboardInterrupt, SystemExit):
            print()
        except (ValueError, OSError) as error:
            print(error)
        except MemoryError:
            print("Insufficient guest memory")
        except Exception:
            import traceback
            traceback.print_exc()
