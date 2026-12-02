"""Command implementations for the Burmese filesystem and component bus."""
import os
import sys


def entries(root):
    yield root
    if os.path.isdir(root):
        for name in sorted(os.listdir(root)):
            yield from entries(os.path.join(root, name))


def run(cmd, args):
    import _ioc
    if cmd == "upgrade":
        if args:
            raise ValueError("Usage: upgrade")
        from _ioc import graphics
        print("Upgrading from the OS disc...")
        graphics(39)
        print("Upgrade refused or interrupted. Insert the matching disc and close other tasks.")
        return
    if cmd in ("wget", "pastebin"):
        from download import fetch_command
        fetch_command(cmd, args)
    elif cmd == "pkg":
        from package_repo import run as run_package
        run_package(args)
    elif cmd == "pip":
        from package_repo import pip
        pip(args)
    elif cmd in ("rm", "mv"):
        if len(args) != (2 if cmd == "mv" else 1):
            raise ValueError("Usage: mv SOURCE DEST or rm FILE")
        _ioc.move_file(*(os.path.abspath(path).lstrip("/") for path in args))
    elif cmd == "address":
        # Platform virtual computer address.
        print("00000000-0000-4000-8000-000000000000")
    elif cmd == "list":
        for name in sorted(os.listdir(args[0] if args else ".")):
            print(name)
    elif cmd in ("components", "lshw"):
        from component import Bus
        devices = Bus(_ioc.exchange).discover()
        for address, kind in sorted(devices.items()):
            if not args or args[0] in kind or address.startswith(args[0]):
                print(address + "  " + kind)
    elif cmd == "uptime":
        print(_ioc.system_info()[2] // 20, "s")
    elif cmd == "echo":
        print(*args)
    elif cmd in ("cat", "head", "grep"):
        count = 10
        if cmd == "head" and args[:1] == ["-n"]:
            count = int(args[1])
            if count < 0:
                raise ValueError("Line count must be nonnegative")
            args = args[2:]
        if cmd == "grep":
            import re
            pattern = re.compile(args[0])
            args = args[1:]
        def display(stream):
            for i, line in enumerate(stream):
                if cmd == "head" and i >= count:
                    break
                if cmd != "grep" or pattern.search(line):
                    print(line, end="")

        for path in args or ["-"]:
            if path == "-":
                display(sys.stdin)
            else:
                with open(path, buffering=4096) as stream:
                    display(stream)
    elif cmd in ("tree", "find", "du"):
        root = args[0] if args else "."
        if not os.path.exists(root):
            raise ValueError("Path unavailable: " + root)
        if cmd == "du":
            if hasattr(_ioc, "disk_usage"):
                size = _ioc.disk_usage(os.path.abspath(root))
            else:
                size = sum(os.stat(p).st_size for p in entries(root) if os.path.isfile(p))
            print(size, root)
        else:
            for p in entries(root):
                depth = 0 if p == root else len(os.path.relpath(p, root).split("/"))
                print("  " * depth + os.path.basename(p) if cmd == "tree" and depth else p)
    elif cmd in ("cp", "touch"):
        if len(args) != (2 if cmd == "cp" else 1):
            raise ValueError("Usage: cp SOURCE DESTINATION or touch FILE")
        dest = os.path.abspath(args[-1])
        if cmd == "touch" and os.path.isfile(dest):
            return
        if not os.path.isdir(os.path.dirname(dest)):
            raise ValueError("Destination directory unavailable")
        data = b""
        if cmd == "cp":
            with open(args[0], "rb") as stream:
                data = stream.read(1048577)
            if len(data) > 1048576:
                raise ValueError("File exceeds the filesystem write limit")
        _ioc.install_file(dest.lstrip("/"), data)
    elif cmd == "which":
        for name in args:
            path = "/bin/" + name + ".py"
            if os.path.isfile(path):
                print(path)
            elif name in sys.burmese_commands or name in ("python", "cd", "pwd", "ls", "exit"):
                print(name, "(shell builtin)")
            else:
                print("Command unavailable:", name)
