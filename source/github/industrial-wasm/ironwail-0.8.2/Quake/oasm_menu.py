"""Build Ironwail's native menu for the indexed OASM guest renderer."""
from pathlib import Path
import os, struct, zipfile, zlib

def pictures(data):
    tag, off, length = struct.unpack_from('<4sII', data)
    assert tag == b'PACK'
    for name, start, size in struct.iter_unpack('<56sII', data[off:off+length]):
        path = name.rstrip(b'\0').decode('ascii')
        if path.startswith('gfx/') and path.endswith('.lmp'):
            yield path, data[start:start+size]

def build(path, part, private=False):
    pics = dict(pictures(Path('ironwail.pak').read_bytes()))
    archive = Path(os.getenv('LIBREQUAKE_FULL', Path.home()/'Downloads/full.zip'))
    if not private:
        with zipfile.ZipFile(archive) as z:
            for n in (0,1):
                pics.update(pictures(z.read(f'full/id1/pak{n}.pak')))
    names = 'qplaque ttl_main mainmenu ttl_sgl sp_menu p_option p_load p_save ttl_cstm conback p_skill skillmenu sp_maps levels'.split()
    names += [f'menudot{i+1}' for i in range(6)] + [f'help{i}' for i in range(6)]
    names += ['box_'+k for k in 'tl ml bl tm mm mm2 bm tr mr br'.split()]
    if private: names = ['p_skill','skillmenu','sp_maps']
    data = bytearray()
    with (path/'menu_lumps.h').open('w') as f:
        print('static const struct {const char *name; unsigned at;} lump[] = {',file=f)
        for name in names:
            key = f'gfx/{name}.lmp'
            pic = pics[key]
            w,h = struct.unpack_from('<II',pic)
            assert len(pic)==w*h+8, (key,w,h,len(pic))
            data.extend(bytes(-len(data)%4))
            print(f' {{"{key}",{len(data)}}},',file=f)
            data.extend(pic)
        print('};\n#define PIC_BYTES',len(data),file=f)
        compressed = zlib.compress(data,9)[2:-4]
        print('static const byte artwork[] = {',file=f)
        for pos in range(0,len(compressed),32):
            print(','.join(map(str,compressed[pos:pos+32]))+',',file=f)
        print('};',file=f)
    print(f'{len(names)} full-size menu pictures, {len(data)} bytes ({len(compressed)} packed)',flush=True)

    # Pinned to 0.8.2 like base.c/collision.c. Use upstream menu state machines,
    # slot browser, cursor animation, text boxes, help, quit prompts and sliders.
    code = part('menu',(247,290),(413,472),(1147,1275),(1289,1386),(1398,1402),
                (1438,1579),(3276,3276),(3937,3971),(3990,3994),(5411,5462),(5467,5518))
    code = code.replace('glcanvas.right','320').replace('realtime','menu_clock')
    # No network server in this port. Remove its row from the original bitmap
    # and from keyboard traversal, retaining the original width and spacing.
    code = code.replace('M_DrawTransPic (72, 32, Draw_CachePic ("gfx/mainmenu.lmp"));',
        '{ M_DrawSubpic (72,32,p,0,0,p->width,20); M_DrawSubpic (72,52,p,0,40,p->width,p->height-40); }')
    code = code.replace('cursor = m_main_cursor;', 'cursor = m_main_cursor - (m_main_cursor > MAIN_MODS) - (m_main_cursor > MAIN_MULTIPLAYER);')
    code = code.replace('if (!m_main_mods && cursor > MAIN_MODS)\n\t\t--cursor;', '')
    code = code.replace('!m_main_mods && m_main_cursor == MAIN_MODS', '(!m_main_mods && m_main_cursor == MAIN_MODS) || m_main_cursor == MAIN_MULTIPLAYER')
    code = code.replace('if (quake64)', 'if (0)')
    (path/'menu_native.h').write_text(code)
