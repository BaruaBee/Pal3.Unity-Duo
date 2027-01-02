import re,struct,sys
from pathlib import Path

from events import scripts
cmd=Path(__file__).resolve().parents[1]/'Assets/Scripts/Pal3.Core/Command/SceCommands'
schema={}
for f in cmd.glob('*.cs'):
 s=f.read_text(encoding='utf-8-sig')
 s=re.sub(r'#if PAL3\b.*?(?:#elif PAL3A|#endif)','',s,flags=re.S)
 for bit in s.split('[SceCommand(')[1:]:
  key=int(bit.split(',')[0])
  ts=re.findall(r'public\s+([\w\[\]]+)\s+\w+\s*\{\s*get;',bit)
  mask=sum(1<<i for i,x in enumerate(ts) if x=='ushort')
  schema[key,mask]=ts
def parse(b):
 p=0
 def read(t):
  nonlocal p
  if t=='object[]':return [read(['int','float','int','string','ushort'][read('byte')]) for i in range(read('ushort'))][::-1]
  if t=='string':
   n=read('ushort');p+=n;return b[p-n:p].rstrip(b'\0').decode('gbk','replace')
  fmt={'byte':'B','int':'i','uint':'I','ushort':'H','float':'f'}[t]
  r=struct.unpack_from('<'+fmt,b,p)[0];p+=struct.calcsize(fmt);return r
 while p<len(b):
  pos=p;k,m=read('ushort'),read('ushort')
  if k==119 and int.from_bytes(b[p:p+2],'little')==len(b)-p-2:args=[read('string')]
  else:args=[read(t) for t in schema[k,m][::-1]][::-1]
  assert p<=len(b)
  yield pos,k,args,p

# Match the Pal3.Unity command schema. Use byte offsets after the UI command,
# i.e. the reader position while the script is waiting for player input.
def results(l,start,selection):
 index={p:j for j,(p,k,v,t) in enumerate(l)}
 var=None
 got={}
 j=start
 seen=set()
 while j<len(l):
  assert j not in seen
  seen.add(j)
  p,k,v,t=l[j]
  if k in (66,186):
   assert var is None
   var=v[0]
  elif k==8 and v[0]==var:
   assert l[j+1][1]==12
   j=j+2 if selection==v[1] else index[l[j+1][2][0]]
   continue
  elif k in (3,12,65,185):break
  elif k==43:
   actor,change=v
   if change:got[actor]=got.get(actor,0)+change
  j+=1
 assert var is not None
 return '   '.join('温慧 王蓬絮'.split()[who-1]+f' {n:+d}' for who,n in sorted(got.items())) or '无变化'

def side(area,sid,name,ops):
 # PAL3A uses 3xxx for optional events, and reuses several 2xxx triggers.
 key=(area,sid)
 if not (3000<=sid<4000 or key in {('q01',2006),('q02',2040)}):return
 if not any(k==13 and v[0]>=32769 for _,k,v,_ in ops):return
 if key==('q09',3014):return # scripted continuation without an entry guard
 if key==('q01',2006):name='母慈子孝'
 if key in [('q02',3004),('q02',3005)]:name='蜀地仙兽'
 if key==('q09',3008):name='乾坤一掷'
 name=re.sub(r'\d+$','',name)
 assert re.fullmatch('[一-龥·]+',name)
 start={('q01',2006):3876,('q09',3008):170}.get(key,0)
 # Some scripts set local zero if either of two story windows is open.
 windows=[]
 expr=''
 for p,k,v,t in ops:
  if p<start or k in (2,3,4):continue
  if k==5:
   op=['',' && ',' || '][v[0]]
   if not op:expr=''
   continue
  if k==12:
   if not any(t==a and code==13 and args==[0,1] for a,code,args,_ in ops):break
   continue
  if k==13 and v==[0,1]:
   windows.append(expr);continue
  if k==49 and key==('q01',3002) and v==[1]:continue
  if k==10 and key==('q01',3002) and v==[1,1000]:term='num(call(field(game,"_inventoryManager"),"GetTotalMoney"))>=1000'
  elif k==137:term=f'inTeam({v[0]})'
  elif k==78:term=f'have({v[0]})'
  elif k==8 and v==[0,1] and windows:term='('+' || '.join(windows)+')'
  else:
   assert 6<=k<=11 and v[0]>=32768,(key,k,v)
   x,y=v
   term=('story' if x==32768 else f'var({x})')+['>','<','==','!=','>=','<='][k-6]+str(y)
  expr=f'({expr}{op}{term})' if expr else term
 assert 'var(' in expr,key
 return f'if(city=="{area}" && sid=={sid} && ({expr}))return "{name}";'

# Dialogue-only scenes have no choices. Preview only the tail of the
# already selected branch, stopping at transfers, jumps and previous awards.
def dialogue_rows(area,sid,ops):
 prefix=f'{area}.{sid}'
 for j,(p,k,v,t) in enumerate(ops):
  if k!=43 or prefix not in {'m07.2004','m07.2005','m20.3001','q10.3010','q10.3013'}:continue
  actor,delta=v
  if not delta:continue
  effect='温慧 王蓬絮'.split()[actor-1]+f' {delta:+d}'
  for _,code,_,offset in reversed(ops[:j]):
   if code in (3,12,43,63,65,76,185):break
   if code==62:yield f'{prefix}.{offset}\tstory\t{effect}'

def generate(build):
 dialogue=[]
 rows=[];rules=[];faces=[];count=0
 for f in sorted((build/'scenes/sce').glob('*.sce')):
  a=f.stem
  for i,s,b in scripts(f):
   count+=1
   l=list(parse(b))
   dialogue.extend(dialogue_rows(a,i,l))
   for j,(p,k,v,t) in enumerate(l):
    if k not in (65,185):continue
    if k==65:
     labels=[re.sub(r'^\d+[.、]?\s*','',x.strip()).rstrip('；。') for x in v[0]]
     values=range(len(labels))
    else:
     labels=[str(700+x) for x in v]
     values=[1,2]
     faces.append(f'if(area=="{a}" && sid=={i} && pc=={t})return true;')
    assert 2<=len(labels)<=10 and all(x and not re.search(r'[\t\r\n]',x) for x in labels)
    effects=['']*len(labels)
    if any(code==43 for _,code,_,_ in l):
     effects=[results(l,j+1,n) for n in values]
     assert set(effects)!={'无变化'}
    kind=('C' if effects[0] else 'N') if k==65 else ('F' if effects[0] else 'E')
    rows.append('\t'.join([f'{a}.{i}.{t}',kind]+[x for pair in zip(labels,effects) for x in pair]))
   rule=side(a,i,s,l)
   if rule:rules.append(rule)
 print(count,'scripts,',len(rules),'side sources,',len(faces),'symbol pairs,',len(rows),'total prompts')
 assert len(rows)==40 and len(faces)==12 and len(rules)>45
 assert len({x.split('\t')[0] for x in rows})==len(rows)
 for file,data in [('choices.tsv',rows),('side.inc',rules),('symbols.inc',faces)]:
  (build/file).write_text('\n'.join(data)+'\n',encoding='utf8')

 assert len({x.split('\t')[0] for x in dialogue})==len(dialogue)
 (build/'dialogue.tsv').write_text('\n'.join(dialogue)+'\n',encoding='utf8')

if __name__=='__main__':generate(Path(sys.argv[1]))
