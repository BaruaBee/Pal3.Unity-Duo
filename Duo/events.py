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
    root=build/'scenes'
    entries=set()
    # Manually checked dialogue branches without a direct write to the story variable.
    extra={('q07',1002),('q07',1003),('q17',1002),('q17',1003),('m25',1004),('q08',1013),('q12',1003)}
    # Remove reminder dialogue and portal-only steps.
    skip={('q01',1004),('q01',1013),('q01',1014),('q09',1006),('q09',1002)}
    ignore={('q01',1005,10402),('q06',1001,40101)}
    for f in sorted(root.glob('*/*.sce')):
        city=f.parent.name
        if city!=f.stem or city.startswith("t"):continue
        for sid,note,data in scripts(f):
            if not 1000<=sid<2000 or note.startswith('_') or (city,sid) in skip:continue
            if (city,sid) not in extra and not re.search(rb'\x0d\0\x01\0.{4}\0\x80',data,re.S):continue
            for test in re.finditer(rb'\x08\0\x01\0(.{4})\0\x80',data,re.S):
                step=struct.unpack('<I',test[1])[0]
                if (city,sid,step) in ignore or not 10000<=step<160000:continue
                entries.add((city,sid,step))
    assert ('q01',1901,10201) in entries and ('q01',1003,10202) in entries
    assert ('q01',1005,10402) not in entries and ('q01',104,10201) not in entries
    print(len(entries),'story checks for',len({(a,b) for a,b,_ in entries}),'event scripts')
    return ''.join(f'{a}.{b}.{c}\n' for a,b,c in sorted(entries))

if __name__=='__main__':
    import sys
    folder=Path(sys.argv[1])
    (folder/'events.tsv').write_text(table(folder),encoding='utf8')
