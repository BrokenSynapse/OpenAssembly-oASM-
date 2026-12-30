"""Join official Mojang names to this local Forge installation's SRG IDs."""
import sys,zipfile,re,json,os,hashlib
from pathlib import Path
p=Path(__file__).resolve().parent
work=p/'work'
app=Path(os.environ['APPDATA'])/'ModrinthApp'
meta=app/'meta'
lib=meta/'libraries'
version='1.20.1-47.4.29'
mc='1.20.1-20230612.114412'
profile=app/'profiles/Forge 1.20.1 Test Instance'
def gen():
    raw=(work/'moj.txt').read_bytes()
    assert hashlib.sha1(raw).hexdigest()==json.loads((meta/'versions'/version/(version+'.json')).read_text())['downloads']['client_mappings']['sha1']
    text=raw.decode().splitlines()
    obf=dict(line[:-1].split(' -> ') for line in text if line.endswith(':') and not line.startswith(' '))
    primitives=dict(zip('void boolean int char long float double short byte'.split(),'VZICJFDSB'))
    def desc(t):
        n=t.count('[]')
        t=t.rstrip('[]')
        return '['*n+primitives.get(t,'L'+obf.get(t,t).replace('.','/')+';')
    d={}
    with zipfile.ZipFile(lib/'de/oceanlabs/mcp/mcp_config'/mc/('mcp_config-'+mc+'.zip')) as z:
        for l in z.read('config/joined.tsrg').decode().splitlines():
            if l.startswith('\t\t'):continue
            parts=l.split()
            if not l.startswith('\t'):owner=parts[0]
            elif len(parts)==3:d[owner,parts[0],'']=parts[1]
            else:d[owner,parts[0],parts[1]]=parts[2]
    names={}
    for line in text:
        if not line.startswith(' '):
            if line.endswith(':'):owner=line.split(' -> ')[1][:-1]
            continue
        left,key=line.strip().split(' -> ')
        member=left.split(':')[-1] if '(' not in left else re.sub(r'^(\d+:\d+:)?([^(]+\(.*?\)).*',r'\2',left)
        kind,name=member.split(' ')
        sig=''
        if '(' in name:
            name,args=name.split('(')
            sig='('+''.join(desc(arg) for arg in args[:-1].split(',') if arg)+')'+desc(kind)
        field=d.get((owner,key,sig))
        if field and field.startswith(('m_','f_')) and '.' not in name:names[field]=name
    print(len(names),'SRG names')
    (work/'map.txt').write_text(''.join(k+' '+v+'\n' for k,v in names.items()))
    config=json.loads((meta/'versions'/version/(version+'.json')).read_text())
    raw=[lib/'net/minecraftforge/forge'/version/('forge-'+version+'-client.jar'),lib/'net/minecraft/client'/mc/('client-'+mc+'-srg.jar'),lib/'net/minecraftforge/forge'/version/('forge-'+version+'-universal.jar')]
    raw+=list((lib/'net/minecraftforge').glob('*/'+version+'/*.jar'))
    raw+=list((profile/'mods').glob('opencomputers*.jar'))+list((profile/'mods').glob('jei-*.jar'))
    extra=[lib/m['downloads']['artifact']['path'] for m in config['libraries'] if 'path' in m.get('downloads',{}).get('artifact',{})]
    extra+=list((profile/'mods').glob('Scala*.jar'))
    for sf in (profile/'mods').glob('Scalable*.jar'):
        with zipfile.ZipFile(sf) as z:
            for path in z.namelist():
                if path.endswith('.jar') and 'scala' in path.lower():
                    f=work/Path(path).name
                    f.write_bytes(z.read(path))
                    extra.append(f)
    (work/'inputs').write_text('\n'.join(str(f) for f in dict.fromkeys(raw)))
    (work/'cp').write_text(';'.join(str(f) for f in [work/'dev.jar']+extra if f not in raw and (f.exists() or f.name=='dev.jar')))
if __name__=='__main__':gen()

