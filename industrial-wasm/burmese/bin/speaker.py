"""Play one harp note through a reachable ComputerCraft speaker."""
from _ioc import exchange
from component import Bus

bus = Bus(exchange)
for address, kind in bus.discover().items():
    if kind == "speaker" and "playNote" in bus.methods(address):
        accepted, = bus.invoke(address, "playNote", "harp", 1, 12)
        if not accepted:
            raise RuntimeError(f"Speaker {address} declined the note")
        print(f"Played harp on {address}")
        break
else:
    raise RuntimeError("No reachable speaker advertises playNote")
