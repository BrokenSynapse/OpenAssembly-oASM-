from pathlib import Path as P
import sys,re,os,subprocess,io,json
os.chdir(P(__file__).parent)
root=P.cwd().parents[2]
sys.path.insert(0,str(root/'.stitch-tools'))
import pycdlib
u=P('upstream')
src=lambda name:(u/name).read_text(encoding='utf8',errors='replace')
out=''
for f in ['card.h','card.c','solstack.h','solstack.c','table.h','table.c']:
 out+=re.sub(r'^#include ".*"','',src('textolitaire/'+f),flags=re.M).replace('srand(time(NULL));','(void)0;')+'\n'
out+=re.sub('#include .*','',src('raytris/tetromino.c')).replace('GetRandomValue(0, i)','(rand()%(i+1))')
m=src('minesweeper-84-ce/minefield.c')
out+=m[m.index('uint8_t minefield_count_flags'):m.index('void minefield_draw_in_game_field')].replace('srand(rtc_Time());','')
b=src('blackjack.c/blackjack.c')
for fn in ['BARALHO iniciar_baralho','void embaralhar','CARTA puxaCarta']:
 s=b.index(fn)
 out+=b[s:b.index('\n}',s)+2].replace('srand(time(0));','').replace('traduz_naipe(i / 13, bar.cartas[i].naipe);','bar.cartas[i].naipe=i/13;')+'\n'
circles=re.findall(r'bounces.add.*CreateCircle\((\d+), (\d+), (\d+)',src('Pinball/ModuleScenePinball.cpp'))
assert len(circles)==3
out+='static const float bump[][3]={'+','.join('{'+','.join(x)+'}' for x in circles)+'};\n'
def lines(n,a,b):
 return '\n'.join(src(n).splitlines()[a-1:b])+'\n'
out+='#define DIMENSAO 6\n'+lines('2048/lib_2048.c',4,8)+lines('2048/lib_2048.c',79,218)
out+='#define CONNECT4_WIDTH 7\n#define CONNECT4_HEIGHT 6\n'+lines('connect4/connect4.c',155,234)+lines('connect4/connect4.c',518,559)
out+=src('SudokuAPI/Sudoku.h')+'\n'+lines('SudokuAPI/Sudoku.c',3,18)+lines('SudokuAPI/Sudoku.c',48,500)
out+='struct Rect {float posX,posY,sizeX,sizeY;};\n'
pong=src('Pong/main.c')
out+=pong[pong.index('int check_rect_rect_col'):pong.index('void update_ball')]
credits='10 IN 1 GAME PACK   /   OPENASSEMBLY\n\n'
for f in sorted(u.glob('*/source.txt')):
 if f.parent.name=='chip8Archive':continue
 repo,rev=f.read_text().split()
 credits+=f'https://github.com/{repo}/tree/{rev}\n'
 for l in f.parent.iterdir():
  if 'license' in l.name.lower():credits+=l.read_text()+'\n'
P('ports.h').write_text(out)
P('CREDITS.txt').write_text(credits,encoding='utf8')
cc=os.getenv('WASI_CC','../../build/wasi-sdk-34.0-x86_64-windows/bin/clang.exe')
subprocess.run([cc,*'-O2 -std=gnu11 -DCERBERUS -I../guest -mbulk-memory -mexec-model=reactor -Wl,--export=industrial_main,--strip-all,-z,stack-size=131072 pack.c ../wasi/ioc_wasi.c -o pack.wasm'.split()],check=True)
iso=pycdlib.PyCdlib()
iso.new(vol_ident='TEN_IN_ONE')
for n,f in [('SYSTEM.WAS','pack.wasm'),('CREDITS.TXT','CREDITS.txt')]:
 data=P(f).read_bytes()
 iso.add_fp(io.BytesIO(data),len(data),iso_path='/'+n+';1')
(root/'fixtures').mkdir(exist_ok=True)
iso.write(str(root/'fixtures/ioc-ten.iso'))
iso.close()


