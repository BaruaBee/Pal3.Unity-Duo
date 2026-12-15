"""Index exact main-story comparisons in event scripts, excluding transfers."""
from pathlib import Path
import re,struct
def scripts(f):
    b=f.read_bytes()
    assert b[:3]==b'SCE' and b[4]==1
    for j in range(struct.unpack_from('<H',b,5)[0]):
        i,o,s=struct.unpack_from('<II64s',b,7+j*72)
        assert struct.unpack_from('<I',b,o)[0]==i
        v=o+6+struct.unpack_from('<H',b,o+4)[0]
        n=struct.unpack_from('<H',b,v)[0];v+=2
        for _ in range(n):v+=3+struct.unpack_from('<H',b,v+1)[0]
        size=struct.unpack_from('<I',b,v)[0]
        data=b[v+4:v+4+size]
        assert len(data)==size
        yield i,s.split(b'\0')[0].decode('gbk','replace').strip(),data


def table(build):
    from choices import parse
    entries=set()
    for f in sorted((build/'scenes/sce').glob('*.sce')):
        for sid,name,data in scripts(f):
            # 1xxx are scene transfers. Only map actual progression scripts.
            if not (2000<=sid<3000 or (f.stem,sid) in {('q01',4002),('q02',5031)}):continue
            if '通路限制' in name:continue
            ops=list(parse(data))
            if not any(k==13 and v[0]==32768 for _,k,v,_ in ops):continue
            for j,(_,k,v,_) in enumerate(ops):
                if k!=8 or v[0]!=32768:continue
                stop=next((a[0] for _,code,a,_ in ops[j+1:] if code==12),None)
                if stop and any(p<stop and code==13 and a[0]==32768 and a[1]!=v[1]
                                for p,code,a,_ in ops[j+1:]):
                    entries.add((f.stem,sid,v[1]))
    assert ('q01',2002,10101) in entries and ('q02',2003,20400) in entries
    print(len(entries),'story checks for',len({(a,b) for a,b,_ in entries}),'event scripts')
    return ''.join(f'{a}.{b}.{c}\n' for a,b,c in sorted(entries))

if __name__=='__main__':
    import sys
    folder=Path(sys.argv[1])
    (folder/'events.tsv').write_text(table(folder),encoding='utf8')
