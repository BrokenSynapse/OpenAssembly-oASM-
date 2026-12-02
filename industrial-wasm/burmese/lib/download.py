"""Download through the Satellite Internet Relay, publishing only a complete file."""
import os
import sys
import _ioc
from component import Bus


def fetch_command(command, args):
    if command == "pastebin":
        if (not ((len(args) == 3 and args[0] == "get") or
                 (len(args) == 2 and args[0] == "run")) or
                len(args[1]) > 64 or not args[1].isascii() or not args[1].isalnum()):
            raise ValueError("Usage: pastebin get ID FILE or pastebin run ID")
        url = "https://pastebin.com/raw/" + args[1]
        dest = args[2] if args[0] == "get" else None
    else:
        if not 1 <= len(args) <= 2:
            raise ValueError("Usage: wget URL [FILE]")
        url = args[0]
        dest = args[1] if len(args) == 2 else url.split("?", 1)[0].rstrip("/").rsplit("/", 1)[-1]
    if not url.startswith(("http://", "https://")):
        raise ValueError("Expected an HTTP or HTTPS URL")
    if dest is not None:
        dest = os.path.abspath(dest)
        if os.path.exists(dest) or not os.path.isdir(os.path.dirname(dest)):
            raise ValueError("Expected a new file in an existing directory")
    data = download("request", url)
    if dest is None:
        name = "pastebin:" + args[1]
        script = compile(data, name, "exec", dont_inherit=True)
        module = type(sys)("__main__")
        module.__file__ = name
        previous, argv = sys.modules["__main__"], sys.argv
        try:
            sys.modules["__main__"] = module
            sys.argv = [name]
            exec(script, vars(module))
        finally:
            sys.modules["__main__"], sys.argv = previous, argv
        return
    _ioc.install_file(dest.lstrip("/"), bytes(data))
    print("Saved", len(data), "bytes to", dest)


def download(method, argument, limit=1048576):
    bus = Bus(_ioc.exchange)
    card = next((addr for addr, kind in bus.discover().items() if kind == "internet"), None)
    if card is None:
        raise OSError("No reachable Satellite Internet Relay")
    result = bus.invoke(card, method, argument)
    if not result or not result[0]:
        raise OSError(str(result))
    token = result[0]

    def stream(method, *args):
        values = bus.invoke(card, "iocStream", token, method, *args)
        if len(values) > 1 and values[0] is None:
            raise OSError(str(values[1]))
        return values[0] if values else None

    deadline = _ioc.system_info()[2] + 1200
    def wait():
        if _ioc.system_info()[2] >= deadline:
            raise OSError("Internet request timed out")
        _ioc.epoch_barrier()

    data = bytearray()
    try:
        while not stream("finishConnect"):
            wait()
        status = stream("response")
        if not isinstance(status, (float, int)) or not 200 <= status < 300:
            raise OSError("HTTP status " + str(status))
        while True:
            chunk = stream("read", 4096)
            if chunk is None:
                break
            if not chunk:
                wait()
                continue
            if len(data) + len(chunk) > limit:
                raise ValueError("Download exceeds the 1 MiB limit")
            data.extend(chunk)
            deadline = _ioc.system_info()[2] + 1200
    finally:
        stream("close")
    return data
