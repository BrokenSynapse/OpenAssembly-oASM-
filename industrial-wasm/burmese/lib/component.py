"""Device-12 wire protocol. Text and binary results share a wire tag (bytes)."""
import io
import struct


def field(data):
    if isinstance(data, str):
        data = data.encode()
    return struct.pack(">H", len(data)) + data


def encode(value, depth=0):
    if depth > 8:
        raise ValueError("component nesting limit")
    if value is None:
        return b"\0"
    if isinstance(value, bool):
        return bytes([1 + value])
    if isinstance(value, int):
        return struct.pack(">Bq", 3, value)
    if isinstance(value, float):
        return struct.pack(">Bd", 4, value)
    if isinstance(value, (str, bytes)):
        return b"\5" + field(value)
    if isinstance(value, (tuple, list)):
        value = dict(enumerate(value, 1))
    if isinstance(value, dict) and len(value) <= 1024:
        return struct.pack(">BH", 6, len(value)) + b"".join(
            encode(k, depth+1) + encode(v, depth+1) for k, v in value.items())
    raise ValueError("unsupported component argument")


def reply(packet):
    stream = io.BytesIO(packet)

    def take(n):
        data = stream.read(n)
        if len(data) != n:
            raise ValueError("truncated component reply")
        return data

    def size():
        return int.from_bytes(take(2), "big")

    def value(depth=0):
        tag = take(1)[0]
        if depth > 8:
            raise ValueError("component nesting limit")
        if tag < 3:
            return (None, False, True)[tag]
        if tag in (3, 4):
            return struct.unpack(">q" if tag == 3 else ">d", take(8))[0]
        if tag == 5:
            return take(size())
        if tag == 6:
            result = {}
            for _ in range(size()):
                key = value(depth+1)
                result[key] = value(depth+1)
            return result
        raise ValueError("unknown component reply tag")

    status = take(1)[0]
    if status == 0:
        raise OSError(take(size()).decode(errors="replace"))
    if status != 1:
        raise ValueError("invalid component reply")
    result = tuple(value() for _ in range(take(1)[0]))
    if stream.read(1):
        raise ValueError("trailing component data")
    return result


class Bus:
    def __init__(self, exchange):
        self.exchange = exchange

    def call(self, packet):
        if len(packet) > 32768:
            raise ValueError("component packet too large")
        return reply(self.exchange(packet))

    def discover(self):
        devices, = self.call(b"\0")
        return {address.decode(): kind.decode() for address, kind in devices.items()}

    def methods(self, address):
        methods, = self.call(b"\1" + field(address))
        return [methods[k].decode() for k in sorted(methods)]

    def invoke(self, address, method, *args):
        return self.call(b"\2" + field(address) + field(method) + bytes([len(args)])
                         + b"".join(map(encode, args)))
