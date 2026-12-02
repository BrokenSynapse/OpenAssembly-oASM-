"""Line-oriented CPython console for the oASM terminal."""
import sys
from codeop import CommandCompiler


def interact(namespace=None, readline=None):
    namespace = {"__name__": "__console__", "__doc__": None} if namespace is None else namespace
    compiler = CommandCompiler()
    source = []
    print("Python", sys.version.split()[0], "| Ctrl+D to leave")
    while True:
        try:
            prompt = "... " if source else ">>> "
            source.append(readline(prompt, "python", namespace) if readline else input(prompt))
        except EOFError:
            print()
            return
        except KeyboardInterrupt:
            source.clear()
            print("KeyboardInterrupt")
            continue
        try:
            program = compiler("\n".join(source), "<console>", "single")
            if program is None:
                continue
            exec(program, namespace)
        except SystemExit:
            return
        except BaseException as error:
            trace = error.__traceback__
            sys.excepthook(type(error), error, trace.tb_next if trace else None)
        source.clear()
