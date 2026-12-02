"""Package commands for the shared oASM index."""
from download import download, fetch_command

packages = None


def pip_help():
    print("pip install PACKAGE               Install an oASM package")
    print("pip install --upgrade PACKAGE     Update a package (-U also works)")
    print("pip refresh                       Refresh the package catalog")
    print("pip list                          List catalog packages")
    print("pip -h, --help                    Show this help")


def pip(args):
    if len(args) == 2 and args[0] == "install" and not args[1].startswith("-"):
        run(args)
    elif len(args) == 3 and args[0] == "install":
        flags = ("-U", "--upgrade")
        if (args[1] in flags) != (args[2] in flags):
            name = args[2] if args[1] in flags else args[1]
            if not name.startswith("-"):
                return run(["update", name])
        pip_help()
    elif args in (["refresh"], ["list"]):
        run(args)
    else:
        pip_help()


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
