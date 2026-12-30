from names import *
import shutil
ids={'lea':('powertransportapi','Leviathan Energy API','Leviathan-Energy-API','powertransport/api'),'lex':('superconductingwire','Leviathan Exchange','Leviathan-Exchange','powertransport/wire'),'oa':('industrialoc','OpenAssembly (OAsm)','OpenAssembly','industrialoc')}
def portassets(mod,ns):
 src=work/mod/'assets'/ns
 if not src.is_dir():return
 def adapt(v):
    if isinstance(v,list):return list(map(adapt,v))
    if isinstance(v,dict):
        d={}
        for k,t in v.items():
            if k=='model' and ':' in t and not t.split(':')[-1].startswith(('item/','block/')):t=t.replace(':',':block/')
            if k=='normal':k=''
            d[k]=adapt(t)
        return d
    if isinstance(v,str):
        v=re.sub(r'blocks?/concrete_(\w+)',r'block/\1_concrete',v)
        v=re.sub(r'blocks?/hardened_clay_stained_(\w+)',r'block/\1_terracotta',v).replace('noteblock','note_block').replace('silver_concrete','light_gray_concrete').replace('silver_terracotta','light_gray_terracotta').replace('sandstone_smooth','sandstone_top')
        return re.sub(r'(^|:)(items|blocks)/',lambda m:m[1]+m[2][:-1]+'/',v)
    return v
 for f in src.rglob('*'):
    if not f.is_file():continue
    path=f.relative_to(src).as_posix()
    # Stale work directories must never re-introduce retired guest payloads.
    if mod=='oa' and re.search(r'^(wasm/(selene|burmese|lua551|python|lua-ioc|lua-license)\b|textures/items/(lua|burmese|python|openos_lts|openos)_cd|models/item/(lua|openos_lts|openos)_cd_gui)',path):continue
    data=f.read_bytes()
    out='assets/'+ns+'/'+re.sub(r'^textures/(blocks|items)/',lambda m:'textures/'+m[1][:-1]+'/',path)
    if mod=='oa' and path in ('sounds/drives/brown.motor','sounds/drives/rex.motor','sounds/drives/brown_transfer.ogg'):
        data=(Path('src/oa/guest')/f.name).read_bytes()
    if mod=='oa' and path in ('private/quake.wasm','private/doom.wasm'):
        data=(Path('src/oa/guest')/f.name).read_bytes()
    if mod=='oa' and path=='wasm/cerberus.iso':
        data=Path('src/oa/guest/k9/cerberus.iso').read_bytes()
        guest=Path('src/oa/guest')
        yield 'assets/industrialoc/private/campaigns.wasm',(guest/'campaigns.wasm').read_bytes()
        for credit in ('COPYING','AUTHORS','NOTICE.txt'):
            yield 'META-INF/prboom/'+credit,(guest/'prboom'/credit).read_bytes()
        yield 'META-INF/prboom/campaigns.c',(guest/'campaigns.c').read_bytes()
        yield 'META-INF/prboom/rebuild_campaigns.py',(guest/'rebuild_campaigns.py').read_bytes()
        yield 'assets/industrialoc/apc/k9.apc',Path('src/oa/guest/k9/k9.apc').read_bytes()
    if mod=='oa' and path=='hardware-items.json':
        d=json.loads(data)
        d['velocirex']['specs']['Spindle']='10,000 RPM'
        d['magtech_x30k']={'name':'Magtech X30K','type':'HDD','specs':{
            'Description':'Experimental high-speed hybrid drive (SSHD)',
            'MFG':'Magtech','Storage / VRAM Capacity':'24MiB','Spindle':'30,000 RPM',
            'Mechanism':'Neon-filled, two opposing actuators','Cache':'64 KiB Simtongue flash',
            'Seek':'1.27 ms','Avg rotational wait':'0.50 ms','Spin-up':'8 s',
            'Peak seq read':'3468.39 KiB/s','Peak seq write':'3052.80 KiB/s',
            'Rand read':'415.97 KiB/s','Rand write':'734.57 KiB/s',
            'Mix seq':'2506.97 KiB/s','Mix rand':'407.55 KiB/s','Sust write':'2737.78 KiB/s'}}
        for key in ('drive_t4', 'brown_32', 'velocirex', 'magtech_x30k'):
            d[key]['specs']['Idle timeout']='10 min'
        data=json.dumps(d).encode()
    if path=='sounds.json' and mod=='oa':
        d=json.loads(data)
        d['drives/cd_idle']={'sounds':['industrialoc:drives/cd_idle']}
        yield 'assets/industrialoc/sounds/drives/cd_idle.ogg', Path('src/oa/guest/cd_idle.ogg').read_bytes()
        d['drives/pcm']={'sounds':[{'name':'industrialoc:drives/brown_idle','stream':True}]}
        audio=Path('src/oa/guest/x30k')
        for group,count in [('read_transfer',1),('write_transfer',1),('read',8),('chatter',8),('remove',3)]:
            key='drives/x30k_'+group
            sounds=[key] if count==1 else [key+'_'+str(i+1) for i in range(count)]
            d[key]={'sounds':['industrialoc:'+name for name in sounds]}
            for name in sounds:
                yield 'assets/industrialoc/sounds/'+name+'.ogg',(audio/(name.split('/')[-1]+'.ogg')).read_bytes()
        yield 'assets/industrialoc/sounds/drives/x30k.motor',(audio/'x30k.motor').read_bytes()
        data=json.dumps(d).encode()
    if path.endswith('.lang'):
        dic={}
        for line in data.decode('utf8').splitlines():
            if '=' not in line or line.startswith('#'):continue
            k,v=line.split('=',1)
            dic[re.sub('^tile\\.','block.',k.removesuffix('.name')).replace('.silver','.light_gray')]=v
        if mod=='oa' and f.stem=='en_us':
            dic['item.industrialoc.magtech_x30k']='Magtech X30K'
            dic['industrialoc.details.magtech_x30k']='Experimental 24 MiB SSHD with two opposing heads and 64 KiB of Simtongue flash.'
            dic['industrialoc.details.velocirex']='12 MiB, 10,000 RPM HDD with a fast random-access seek mechanism.'
        data=json.dumps(dic).encode()
        out=out[:-5]+'.json'
    elif path.startswith(('blockstates/','models/')) and path.endswith('.json'):
        d=adapt(json.loads(data.decode('utf-8-sig')))
        if path in ('blockstates/monitor.json','blockstates/crt_monitor.json'):
            d['variants']={k:v for k,v in d['variants'].items() if 'input=' in k}
        data=json.dumps(d).encode()
    elif path.startswith('recipes/'):
        if f.name.startswith('_'):continue
        d=json.loads(data.replace(b'minecraft:noteblock',b'minecraft:note_block'))
        out='data/'+ns+'/'+path
        if mod=='lex':
            color=f.stem[10:].replace('silver','light_gray')
            d['ingredients']=[{'item':'superconductingwire:wire'},{'item':'minecraft:'+color+'_dye'}]
            d['result']={'item':'superconductingwire:wire','nbt':{'Channel':d['result']['data']}}
        data=json.dumps(d).encode()
    yield out,data
 if mod=='oa':
    yield 'assets/industrialoc/models/item/magtech_x30k.json',b'{"parent":"minecraft:item/generated","textures":{"layer0":"industrialoc:item/hardware/magtech_x30k"}}'
    yield 'assets/industrialoc/textures/item/hardware/magtech_x30k.png',Path('src/oa/guest/x30k/magtech_x30k.png').read_bytes()
    for key in ['ubermacro_z11', 'timax_psy_7915x', 'rack_motherboard', 'socket370_board', 'server_motherboard', 'bitmax_z5', 'timax_s1540', 'buffered_dimm', 'memory_t4', 'memory_t45']:
        if not (src/'models/item'/(key+'.json')).exists():
            yield 'assets/industrialoc/models/item/'+key+'.json',b'{"parent":"minecraft:item/iron_ingot"}'
    yield 'data/industrialoc/loot_tables/blocks/speaker.json',b'{"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"industrialoc:speaker"}]}]}'
 if mod=='lex':
    yield 'assets/superconductingwire/blockstates/wire.json',b'{"variants":{"":{"model":"minecraft:block/air"}}}'
    yield 'data/superconductingwire/loot_tables/blocks/item_transfuser.json',b'{"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"superconductingwire:item_transfuser"}]}]}'
def build(mod):
 ns,title,name,package=ids[mod]
 src=work/Path((work/'prod').read_text().strip())/'dev'/package
 assert src.is_dir(),src
 out=p/'out'
 out.mkdir(exist_ok=True)
 version='1.0.17' if mod=='oa' else '1.0.0'
 path=out/(name+'-1.20.1-'+version+'.jar')
 desc=f'''modLoader="javafml"
loaderVersion="[47,48)"
license="All Rights Reserved, bundled third-party software retains its licenses"
[[mods]]
modId="{ns}"
version="{version}"
displayName="{title}"
'''
 for dep,ver in [('forge','[47.4.29,48)'),('minecraft','[1.20.1,1.20.2)')]+([('powertransportapi','[1,2)')] if mod!='lea' else [])+([('opencomputers','[1.9,)')] if mod=='oa' else []):
    desc+=f'''[[dependencies.{ns}]]
modId="{dep}"
mandatory=true
versionRange="{ver}"
ordering="AFTER"
side="BOTH"
'''
 with zipfile.ZipFile(path,'w',8) as z:
    z.writestr('META-INF/mods.toml',desc)
    z.writestr('pack.mcmeta',json.dumps({'pack':{'pack_format':15,'description':title}}))
    for f in sorted(src.rglob('*.class')):z.write(f,'dev/'+package+'/'+f.relative_to(src).as_posix())
    for dest,data in portassets(mod,ns):
        assert dest not in z.namelist() and not dest.lower().endswith(('.wad','.pak'))
        z.writestr(dest,data)
 with zipfile.ZipFile(path) as z:assert not z.testzip()
 print(path.name, path.stat().st_size)
if __name__=='__main__':
 for mod in sys.argv[1:]:build(mod)

