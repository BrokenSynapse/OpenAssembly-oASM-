"""Install an optional Burmese module from an ISO-9660 optical package."""
import sys


def install(drive, package):
    from _ioc import optical_read, install_file
    if drive.lower().rstrip(":") != "d" or not package.isascii() or not package.isidentifier():
        raise ValueError("Usage: install d <package>")
    def read(at, size):
        chunks = bytearray()
        while len(chunks) < size:
            part = optical_read(at + len(chunks))
            if not part:
                raise ValueError("Optical media is missing or incomplete")
            chunks.extend(part[:size - len(chunks)])
        return chunks
    volume = read(32768, 190)
    if volume[:6] != b"\x01CD001":
        raise ValueError("Insert a Burmese software M-Disc in drive D")
    number = lambda record, start: int.from_bytes(record[start:start+4], "little")
    length = number(volume, 166)
    if length > 65536:
        raise ValueError("Unsupported optical directory")
    directory = read(number(volume, 158)*2048, length)
    wanted = (package.upper()+".PY;1").encode()
    at = 0
    while at < length:
        n = directory[at]
        if not n:
            at = (at//2048+1)*2048
            continue
        if n < 34 or at+n > length:
            raise ValueError("Invalid optical directory")
        record = directory[at:at+n]
        if record[33:33+record[32]] == wanted:
            size = number(record, 10)
            if size > 1048576:
                raise ValueError("Package too large")
            data = bytes(read(number(record, 2)*2048, size))
            compile(data, wanted.decode(), "exec")
            install_file("lib/"+package+".py", data)
            return
        at += n
    raise ValueError("Package missing from drive D: "+package)


if __name__ == "__main__":
    try:
        install(*sys.argv[1:])
        print("Installed.")
    except (TypeError, ValueError, OSError, ImportError) as error:
        print("Install failed:", error)
