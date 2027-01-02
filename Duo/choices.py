import re,struct,sys
from pathlib import Path

from events import scripts
cmd=Path(__file__).resolve().parents[1]/'Assets/Scripts/Pal3.Core/Command/SceCommands'
schema={}
for f in cmd.glob('*.cs'):
 s=f.read_text(encoding='utf-8-sig')
 s=re.sub(r'(?:#if|#elif) PAL3A\b.*?#endif','',s,flags=re.S)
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
  if k in (66,77):
   assert var is None
   var=v[0]
  elif k==8 and v[0]==var:
   assert l[j+1][1]==12
   j=j+2 if selection==v[1] else index[l[j+1][2][0]]
   continue
  elif k in (3,12,65,76):break
  elif k==43:
   actor,change=v
   if change:got[actor]=got.get(actor,0)+change
  j+=1
 assert var is not None
 return '   '.join('雪见 龙葵 紫萱 长卿 花楹'.split()[who-1]+f' {n:+d}' for who,n in sorted(got.items())) or '无变化'

def hints(a,i,l):
 for j,(p,k,v,t) in enumerate(l):
  if k not in (65,76):continue
  key=f'{a}.{i}.{t}'
  if k==65:
   labels=[re.sub(r'^\d+[.、]\s*','',x).rstrip('；。') for x in v[0]]
   effects=[results(l,j+1,n) for n in range(len(labels))]
  else:
   labels=['及时回应','等到超时']
   if key=='q01.1803.1159':
    # Both tests use the FIRST answer. Second prompt writes a different variable.
    assert (2234,8,[1,0],2244) in l
    effects=['花楹 +5','花楹 +20']
   elif key=='q01.1803.2220':continue
   elif key=='q11.1301.1545':
    assert (1569,7,[0,500],1579) in l
    effects=['紫萱 +10','紫萱 +10（不足500文则无变化）']
   elif key=='q05.1301.1071':
    assert (3582,43,[5,20],3594) in l
    effects=['花楹 +20','无变化']
   else:effects=[results(l,j+1,n) for n in (1,0)]
  assert set(effects)!={'无变化'},key
  yield '\t'.join([key,'T' if k==76 else 'C']+[x for pair in zip(labels,effects) for x in pair])

def side(a,i,s,l):
 # Only on-map sources. Never create a marker on a doorway/scene transition.
 if not 1000<=i<2000 or not any(k==13 and 32773<=v[0]<=32808 for p,k,v,t in l):return
 name=re.sub(r'\d+$','',s)
 if (a,i)==('q06',1252):name='鬼炼狂魔'
 assert re.fullmatch('[一-龥·]+',name)
 def test(start):
  expr=''
  for p,k,v,t in l:
   if p<start:continue
   if k in (2,4):continue
   if k==12:return expr
   if k==5:op=['',' && ',' || '][v[0]];continue
   if k==50:assert v==[0,5];continue
   if k==137:term=f'inTeam({v[0]})'
   elif k==78:term=f'have({v[0]})'
   else:
    assert 6<=k<=11,(a,i,p,k,v)
    x,y=v
    left='story' if x==32768 else 'flower' if x==0 else f'var({x})'
    assert x>=32768 or (a,i)==('q01',1803)
    term=left+['>','<','==','!=','>=','<='][k-6]+str(y)
   expr=f'({expr}{op}{term})' if expr else term
  raise ValueError(name)
 expr=test(0)
 if (a,i)==('q06',1252):expr=test(282)
 if (a,i)==('q11',1301):expr+=' || '+test(2506)
 if (a,i)==('q01',1808):expr+=' || '+test(1548)
 if (a,i)==('q10',1302):
  # The script uses OR between two different != checks, always true.
  assert expr=='((story!=80202 || story!=80300) && var(32792)==1)'
  expr='var(32792)==1'
 if (a,i)==('q12',1302):expr='var(32798)<5'
 return f'if(city=="{a}" && sid=={i} && ({expr}))return "{name}";'

# Dialogue-only scenes have no choices. Preview only the tail of the
# already selected branch, stopping at transfers, jumps and previous awards.
def dialogue_rows(area,sid,ops):
 prefix=f'{area}.{sid}'
 for j,(p,k,v,t) in enumerate(ops):
  if k==76:
   yield f'{prefix}.{t}\ttimer\t{v[0].strip()}'
  if k!=43 or prefix not in {'q01.1015','q06.1204','q16.105','q16.124','q16.1303'}:continue
  actor,delta=v
  if not delta:continue
  effect='雪见 龙葵 紫萱 长卿 花楹'.split()[actor-1]+f' {delta:+d}'
  for _,code,_,offset in reversed(ops[:j]):
   if code in (3,12,43,63,65,76,185):break
   if code==62:yield f'{prefix}.{offset}\tstory\t{effect}'

def generate(build):
 dialogue=[]
 rows=[];rules=[]
 for f in sorted((build/'scenes').glob('*/*.sce')):
  a=f.stem
  if a!=f.parent.name or a.startswith('t'):continue
  for i,s,b in scripts(f):
   l=list(parse(b))
   dialogue.extend(dialogue_rows(a,i,l))
   if any(k==43 for p,k,v,t in l):rows.extend(hints(a,i,l))
   # Include non-favor decisions too. Empty effect slots suppress the stat line.
   for p,k,v,t in l:
    if k not in (65,76):continue
    key=f'{a}.{i}.{t}'
    if any(row.startswith(key+'\t') for row in rows):continue
    labels=([re.sub(r'^\d+[.、]\s*','',x).rstrip('；。') for x in v[0]]
            if k==65 else ['及时回应','等到超时'])
    assert 2<=len(labels)<=6 and all(x and not re.search(r'[\t\r\n]',x) for x in labels)
    rows.append('\t'.join([key,'N' if k==65 else 'W']+[x for y in labels for x in (y,'')]))
   rule=side(a,i,s,l)
   if rule:rules.append(rule)
 print(len(rules),'side sources,',sum('\tC\t' in x for x in rows),'choices,',sum('\tT\t' in x for x in rows),'timed decisions,',len(rows),'total prompts')
 assert len(rows)==108 and len(rules)==44
 assert len({x.split('\t')[0] for x in rows})==len(rows)
 (build/'choices.tsv').write_text('\n'.join(rows)+'\n',encoding='utf8')
 (build/'side.inc').write_text('\n'.join(rules)+'\n',encoding='utf8')

 assert len({x.split('\t')[0] for x in dialogue})==len(dialogue)
 (build/'dialogue.tsv').write_text('\n'.join(dialogue)+'\n',encoding='utf8')

if __name__=='__main__':generate(Path(sys.argv[1]))
