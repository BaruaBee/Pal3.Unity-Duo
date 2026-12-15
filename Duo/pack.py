"""Package the pinned GPL Android player with the Duo extension and local game data."""
from pathlib import Path
import hashlib,struct,sys,zipfile,shutil
from struct import pack,unpack_from
BASE='37afb18537b7ef452bf9e126190e0c1349248c99c7ec82d16a65595797a92992'
PKG='org.rpduo.pal3ax'
def u(b,i):return unpack_from('<I',b,i)[0]
def manifest(b):
    # Keep the original resource map and all platform attributes. Append pool entries.
    pool=b[8:8+u(b,12)]
    n,styles,flags,off=unpack_from('<4I',pool,8)
    assert not styles and not flags&0x100
    names=[]
    for i in range(n):
        k=off+u(pool,28+4*i)
        size=unpack_from('<H',pool,k)[0]
        names.append(pool[k+2:k+2+2*size].decode('utf-16le'))
    names[names.index('com.Jackil.PAL3A')]=PKG
    names[names.index('com.unity3d.player.UnityPlayerActivity')]='duo.Game'
    names.extend(['duo.Start','android.permission.SYSTEM_ALERT_WINDOW','问情篇 · 双屏'])
    names.append('0.88.1')
    offsets=bytearray(); data=bytearray()
    for s in names:
        offsets+=pack('<I',len(data))
        data+=pack('<H',len(s))+s.encode('utf-16le')+b'\0\0'
    data+=bytes(-len(data)%4)
    out=bytearray(b[:8])+pack('<HH6I',1,28,28+len(offsets)+len(data),len(names),0,0,28+len(offsets),0)+offsets+data
    pos=8+len(pool); chunks=[]
    while pos<len(b):
        sz=u(b,pos+4); assert sz>=8
        x=bytearray(b[pos:pos+sz]);pos+=sz
        kind=unpack_from('<H',x)[0]
        name=names[u(x,20)] if kind in [258,259] else ''
        chunks.append((kind,name,x))
    def attr(x,s):
        return next(k for k in range(36,len(x),20) if names[u(x,k+4)]==s)
    def change(x,key,idx):
        k=attr(x,key)
        x[k+8:k+20]=pack('<IHBBI',idx,8,0,3,idx)
    start=next(i for i,c in enumerate(chunks) if c[:2]==(258,'activity'))
    end=next(i for i,c in enumerate(chunks) if c[:2]==(259,'activity'))
    assert chunks[start+1][1]=='intent-filter'
    stop=next(i for i,c in enumerate(chunks) if c[:2]==(259,'intent-filter'))
    for i,(kind,name,x) in enumerate(chunks):
        if kind==258 and name=='manifest':
            change(x,'versionName',n+3)
            struct.pack_into('<I',x,attr(x,'versionCode')+16,88001)
        if kind==258 and name=='application':change(x,'label',n+2)
        if i==start:
            launch=x.copy();change(launch,'name',n)
            out+=launch+b''.join(c[2] for c in chunks[start+1:stop+1])+chunks[end][2]
            struct.pack_into('<I',x,attr(x,'exported')+16,0)
        if start<i<=stop:continue
        if kind==258 and name=='uses-permission' and names[u(x,attr(x,'name')+16)]=='android.permission.INTERNET':
            overlay=x.copy();change(overlay,'name',n+1)
            out+=overlay+chunks[i+1][2]
        out+=x
    struct.pack_into('<I',out,4,len(out))
    return out
def prepare(base,root,path):
    assert hashlib.sha256(base.read_bytes()).hexdigest()==BASE
    with zipfile.ZipFile(base) as src, zipfile.ZipFile(path,'w',allowZip64=False) as dst:
        for e in src.infolist():
            name=e.filename
            if name.startswith(('lib/armeabi-v7a/', 'META-INF/')):continue
            b=src.read(e)
            if name=='AndroidManifest.xml':b=manifest(b)
            if name=='resources.arsc':b=b.replace('com.Jackil.PAL3A'.encode('utf-16le'),PKG.encode('utf-16le'))
            dst.writestr(name,b,compress_type=e.compress_type)
        index=[]
        for folder,ext in [('basedata','cpk'),('scene','cpk'),('movie','cpk'),('music','cpk'),('snd','wav')]:
            files=sorted((root/folder).glob('*.'+ext))
            if not files:raise ValueError(folder)
            for f in files:
                name=folder+'/'+f.name
                h=hashlib.sha256()
                entry=zipfile.ZipInfo('assets/duodata/'+name)
                if folder in ('basedata','scene','snd'):entry.compress_type=zipfile.ZIP_DEFLATED
                with f.open('rb') as source,dst.open(entry,'w') as out:
                    while chunk:=source.read(1024*1024):
                        h.update(chunk);out.write(chunk)
                index.append(f'{name}\t{f.stat().st_size}\t{h.hexdigest()}')
        dst.writestr('assets/files.tsv','\n'.join(index).encode())
        dst.write(Path(__file__).resolve().parent.parent/'LICENSE','assets/Duo-LICENSE.txt')
        print(len(index),'data files')
if __name__=='__main__':
    build=Path(sys.argv[2])
    if sys.argv[1]=='prepare':prepare(Path(sys.argv[3]),Path(sys.argv[4]),build/'base.apk')
    else:
        shutil.copyfile(build/'base.apk',build/'raw.apk')
        with zipfile.ZipFile(build/'raw.apk','a',allowZip64=False) as z:
            z.write(build/'dex/classes.dex','classes2.dex')
            z.write(build/'libduo.so','lib/arm64-v8a/libduo.so')
            z.write(build/'choices.tsv','assets/duoskin/choices.tsv')
            z.write(build/'events.tsv','assets/duoskin/events.tsv')
            z.write(Path(__file__).with_name('guide.tsv'),'assets/duoskin/guide.tsv')
            for p in sorted((build/'skin').glob('*.png')):
                z.write(p,'assets/duoskin/'+p.name)
            z.write(Path(__file__).resolve().parent.parent/'Assets/Resources/Fonts/LXGWWenKai-Regular.ttf',
                    'assets/duoskin/kai.ttf',compress_type=zipfile.ZIP_DEFLATED)
