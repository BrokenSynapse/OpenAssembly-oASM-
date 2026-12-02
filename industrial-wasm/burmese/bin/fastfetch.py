"""Report the active Burmese environment without scanning peripheral networks."""
import sys
import _ioc

# Converted from art/fastfetch/burmese.png using ASCII Magic.
art = (
    '                     :-====--+-:..',
    '                  :=*#####*+*###*=',
    '                :+##*+*++++==--:.  :.',
    '               =###*+=:.',
    '              :*#####:',
    '              :*#*#%%+.',
    '               -+*##%%#=',
    '                .-+##%%%+',
    '       .:-==+**+--+**%%%#-...',
    '     -*####*+=--=*%##%##+--****+-',
    '    +##***#*******#*#**=-:-+###*#*.',
    '    +*##***#%%####***#%######*###*:',
    '  .----+*#**###****#######*****+=-==.',
    ' :*#*+===-----=+***+++++++++=====*###+',
    ' =###%##******+++++****+***##%####*%#*-',
    ' :+***#####%%#####%%#***####%#****##*+.',
    '  .:-=++*###**##****####***###**+++-:.',
    '       .:-------====--====--::...',
)
def report(pixel):
    fields = [
        ("OS", "Burmese"),
        ("Host", "OpenAssembly"),
        ("Kernel", "Python " + sys.version.split()[0] + " / wasm32"),
    ]
    if hasattr(_ioc, "system_info"):
        _, ram, ticks = _ioc.system_info()
        fields.append(("Uptime", f"{ticks // 20} s"))
    fields.extend((
        ("Shell", "Burmese"), ("Resolution", "1280x720" if pixel else "80x25 cells"),
        ("DE", "None"), ("Terminal", "oASM"),
    ))
    cpu, gpu = getattr(_ioc, "hardware_report", lambda: ("", ""))()
    fields.extend((("CPU", cpu or "Unknown"), ("GPU", gpu or "Unknown")))
    if hasattr(_ioc, "system_info"):
        fields.append(("Memory", f"{ram // 1024} KiB"))
    if hasattr(_ioc, "disk_capacity"):
        fields.append(("Disk", f"{_ioc.disk_capacity()} bytes"))
    return fields


ink = getattr(_ioc, "ink", None) if sys.stdout is sys.__stdout__ else None
palette = (
    0xa9793a, 0x99934f, 0xa5a458, 0xc7ac58, 0xd1a35b,
    0xe2af61, 0xf4c66e, 0xf9d98c, 0xffe6ae, 0xfff4d7,
)
colors = dict(zip(" .:-=+*#%@", palette))
inline = False
if sys.argv[1:] in ([], ["--hd"]) and ink and hasattr(_ioc, "show_fetch"):
    with open("/lib/fastfetch-hd.txt", encoding="ascii") as artwork:
        inline = _ioc.show_fetch(artwork.read(), palette)
fields = report(inline)
if inline:
    fields = [("Burmese / OpenAssembly", ""), ("---------------------", "")] + fields
try:
    for i in range(max(18 if inline else len(art), len(fields))):
        label, value = fields[i] if i < len(fields) else ("", "")
        if value:
            label += ":"
        width = 4 if label == "CPU:" and len(value) > 24 else 13
        row = art[i] if not inline and i < len(art) else ""
        if ink:
            previous = None
            for glyph in row:
                color = colors[glyph]
                if color != previous:
                    ink(color)
                    previous = color
                sys.stdout.write(glyph)
            ink(0xf0ab59)
            sys.stdout.write(f"{'':{40 - len(row)}}  {label:{width}} ")
            ink(0xffffff)
            print(value)
        else:
            print(f"{row:40}  {label:{width}} {value}".rstrip())
finally:
    if ink:
        ink(0xffffff)
