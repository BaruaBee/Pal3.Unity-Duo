"""Package the pinned GPL Android player with the Duo extension and local game data."""
from pathlib import Path
import hashlib,struct,sys,zipfile,shutil
from struct import pack,unpack_from
BASE='971b035871d70c85417d95e2374d83afd42ffe19c13f49c7b02b5f28eacb4c55'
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
    names.append('0.99.4.18')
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
            struct.pack_into('<I',x,attr(x,'versionCode')+16,99018)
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

METADATA = 'assets/bin/Data/Managed/Metadata/global-metadata.dat'

def literal_table(data):
    # Pinned Unity metadata v112. Each literal shares its end offset with the next.
    magic, version, table, size, count, start, length, strings = unpack_from('<8I', data)
    if (magic, version) != (0xfab11baf, 112) or size != 4*count or count != strings+1:
        raise ValueError('Unexpected player string table')
    offsets = unpack_from(f'<{count}I', data, table)
    if offsets[0] != 0 or offsets[-1] != length or any(a>b for a,b in zip(offsets, offsets[1:])):
        raise ValueError('Invalid literal range')
    return table, start, [data[start+a:start+b] for a,b in zip(offsets, offsets[1:])]

def display_text(data):
    """Match the Duo C# text changes in the precompiled Android player."""
    table, start, lines = literal_table(data)
    channel = 'Q群：252315306 柒才@B站'.encode()
    notice = ('复刻版实现是免费提供给大家学习使用的，如果你是花钱得到的请帮我问候一下卖给你的奸商的家人们，'
              '游戏最新的进度和通知请在B站关注UP主<color=#F1D49A>“柒才”</color>获取第一手信息。'
              '或者加入复刻版<nobr>QQ交流群：<color=#F1D49A>252315306</color>。</nobr>').encode()
    edits = [
        ('   Q群: 252315306'.encode(), b''),
        (notice, '双屏项目免费开源，请勿付费购买。'.encode()),
        (' · '.encode()+channel, b''),
        ('(复刻版) '.encode()+channel, '(复刻版)'.encode()),
        (r'也欢迎加入Q群与作者联系或下载最新版：\i252315306\r，您也可以在B站关注Up主\i@柒才\r获取最新开发信息！'.encode(), b''),
        (r'也歡迎加入Q群與作者聯絡或下載最新版：\i252315306\r，您也可以在B站關注Up主\i@柒才\r獲取最新開發信息！'.encode(), b''),
    ]
    old_size = sum(map(len, lines))
    for before, after in edits:
        hits = [i for i,line in enumerate(lines) if before in line]
        if len(hits) != 1:
            raise ValueError('Unexpected player text, check pinned APK')
        i = hits[0]
        lines[i] = lines[i].replace(before, after, 1)
    # Preserve literal IDs and all following sections, leaving a zero-filled gap.
    result = bytearray(data)
    pos = 0
    for i,line in enumerate(lines):
        pos += len(line)
        struct.pack_into('<I', result, table+4*(i+1), pos)
    struct.pack_into('<I', result, 24, pos)
    result[start:start+old_size] = b''.join(lines).ljust(old_size, b'\0')
    return bytes(result)

def check_display_text(data):
    _, _, lines = literal_table(data)
    if '用户须知'.encode() not in lines or '柒才(0x7c13)'.encode() not in lines:
        raise ValueError('Missing title or author credit')
    if not any(b'github.com/0x7c13/Pal3.Unity' in line
               and '双屏项目免费开源'.encode() in line for line in lines):
        raise ValueError('Missing project notice or upstream credit')
    if any(b'252315306' in line or 'B站'.encode() in line for line in lines):
        raise ValueError('Stale player text. Rebuild without -ReuseData.')
    if ' · {0:0} fps · {1:0}×{2:0}'.encode() not in lines:
        raise ValueError('Missing performance display')
    if sum('柒才'.encode() in line and b'C#/Unity' in line for line in lines) != 2:
        raise ValueError('Missing author credits')

def prepare(base,root,path):
    assert hashlib.sha256(base.read_bytes()).hexdigest()==BASE
    with zipfile.ZipFile(base) as src, zipfile.ZipFile(path,'w',allowZip64=False) as dst:
        for e in src.infolist():
            name=e.filename
            if name.startswith(('lib/armeabi-v7a/', 'META-INF/')):continue
            b=src.read(e)
            if name==METADATA:b=display_text(b)
            if name=='AndroidManifest.xml':b=manifest(b)
            if name=='resources.arsc':b=b.replace('com.Jackil.PAL3A'.encode('utf-16le'),PKG.encode('utf-16le'))
            dst.writestr(name,b,compress_type=e.compress_type)
        if root is None:
            # Data-less APK: the game imports an original data directory itself.
            dst.write(Path(__file__).resolve().parent.parent/'LICENSE','assets/Duo-LICENSE.txt')
            return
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
    elif sys.argv[1]=='preparebase':prepare(Path(sys.argv[3]),None,build/'base.apk')
    else:
        with zipfile.ZipFile(build/'base.apk') as base:
            check_display_text(base.read(METADATA))
            if '0.99.4.18'.encode('utf-16le') not in base.read('AndroidManifest.xml'):
                raise ValueError('Stale version. Rebuild without -ReuseData.')
        shutil.copyfile(build/'base.apk',build/'raw.apk')
        with zipfile.ZipFile(build/'raw.apk','a',allowZip64=False) as z:
            z.write(build/'dex/classes.dex','classes2.dex')
            z.write(build/'libduo.so','lib/arm64-v8a/libduo.so')
            z.write(build/'choices.tsv','assets/duoskin/choices.tsv')
            z.write(build/'dialogue.tsv','assets/duoskin/dialogue.tsv')
            z.write(build/'events.tsv','assets/duoskin/events.tsv')
            z.write(Path(__file__).with_name('guide.tsv'),'assets/duoskin/guide.tsv')
            for p in sorted((build/'skin').glob('*.png')):
                z.write(p,'assets/duoskin/'+p.name)
            z.write(Path(__file__).resolve().parent.parent/'Assets/Resources/Fonts/LXGWWenKai-Regular.ttf',
                    'assets/duoskin/kai.ttf',compress_type=zipfile.ZIP_DEFLATED)
