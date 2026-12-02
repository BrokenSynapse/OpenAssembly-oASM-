"""Package commands for the shared oASM index."""
from download import download, fetch_command

packages = None


def run(args):
    global packages
    action = args[0] if args else ""
    if action in ("refresh", "list") and len(args) == 1:
        if action == "refresh" or packages is None:
            rows = download("repoIndex", "burmese", 65536).decode("ascii")
            packages = {name: (version, paste) for name, version, paste in
                        (line.split("\t") for line in rows.splitlines())}
        for name, (version, _) in sorted(packages.items()):
            print(name, version)
        if not packages:
            print("No packages for Burmese")
    elif action in ("install", "update") and len(args) == 2:
        run(["refresh"])
        name = args[1]
        if name not in packages:
            raise ValueError("Package unavailable for Burmese")
        version, paste = packages[name]
        print(action, name, version)
        fetch_command("pastebin", ["run", paste])
    else:
        print("pkg refresh | list | install NAME | update NAME")
