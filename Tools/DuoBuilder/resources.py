"""Identify PAL3/PAL3A independently of the install folder and distributor."""
import hashlib
from pathlib import Path
import struct
import wave

FILTERS = ('basedata','scene','movie','music','snd')
CUBE = '方块单机版'
COMPAT = '方块兼容模式'

def detect(root):
    if not (root/'basedata/basedata.cpk').is_file():
        return None
    scene=root/'scene'
    if (scene/'sce.cpk').is_file() and (scene/'SCN.CPK').is_file():
        return 'PAL3A'
    if (scene/'T01.cpk').is_file() and (scene/'Q17.cpk').is_file():
        return 'PAL3'
    return None

def cpk_index(path):
    """Validate container ranges and identify active files by their CPK path CRCs."""
    size=path.stat().st_size
    with path.open('rb') as f:
        raw=f.read(128)
        if len(raw)!=128:
            raise ValueError('CPK 文件头不完整 '+path.name)
        h=struct.unpack('<32I',raw)
        if (h[0]!=441733970 or h[7]!=128 or not 0<h[8]<=h[9]<=32768
                or h[3]<128+28*h[8]):
            raise ValueError('CPK 文件头或大小不匹配 '+path.name)
        table=f.read(28*h[8])
        if len(table)!=28*h[8]:
            raise ValueError('CPK 索引不完整 '+path.name)
        # M17 and Cube Q08 retain a pre-deletion file size in h[11].
        # Check the actual extent of live records instead.
        end=0
        keys=[]
        for crc,flags,parent,start,packed,length,extra in struct.iter_unpack('<7I',table):
            if flags&19!=1:
                continue
            if (start<h[3] or start+packed+extra>size or not 0<extra<=4096
                    or (flags&65536 and length!=packed)):
                raise ValueError('CPK 资源范围错误 '+path.name)
            end=max(end,start+packed+extra)
            keys.append(crc)
        if end!=size:
            raise ValueError("CPK 文件尾与索引不匹配 "+path.name)
        if not keys or len(set(keys))!=len(keys):
            raise ValueError('CPK 索引为空或重复 '+path.name)
        return hashlib.sha256(struct.pack('<%dI'%len(keys),*sorted(keys))).hexdigest()

def check_wave(path):
    try:
        with path.open('rb') as f:
            magic,size,kind=struct.unpack('<4sI4s',f.read(12))
            if (magic,kind)!=(b'RIFF',b'WAVE') or size+8!=path.stat().st_size:
                raise ValueError
            f.seek(0)
            with wave.open(f,'rb') as audio:
                width=audio.getsampwidth()*audio.getnchannels()
                count=audio.getnframes()
                if not count or not audio.getframerate() or len(audio.readframes(count))!=count*width:
                    raise ValueError
                return audio.getframerate()
    except (EOFError,struct.error,wave.Error,ValueError) as exc:
        raise ValueError('音效文件损坏 '+path.name) from exc

def rows(data):
    return [(n,int(s),h) for n,s,h in (row.split('\t') for row in data.decode().splitlines())]

def encode(items):
    return '\n'.join(f'{n}\t{s}\t{h}' for n,s,h in items).encode()

def identify(root,edition,src,hash_file,progress,check):
    if not all((root/d).is_dir() for d in FILTERS):
        raise ValueError('选择包含 basedata、scene、movie、music 和 snd 的游戏根目录。')
    found=detect(root)
    if found and found!=edition:
        raise ValueError('游戏目录与所选作品不符，检测到 '+found)
    steam=rows((src/'steam.tsv').read_bytes())
    cube=rows((src/'cube.tsv').read_bytes()) if (src/'cube.tsv').exists() else None
    # Use the canonical Android spelling. Never enumerate arbitrary user files into an APK.
    sizes={}
    for name,_,_ in steam:
        p=root/name
        if not p.is_file() or not p.resolve().is_relative_to(root):
            raise ValueError('原版文件缺失或在目录外，请在游戏平台验证完整性。\n'+name)
        sizes[name]=p.stat().st_size
    total=sum(sizes.values())
    if not total or total>=3*1024**3:
        raise ValueError('资源总大小异常，请检查原版目录。')
    items=[]
    done=0
    for name,size in sizes.items():
        progress(3+int(13*done/total),'识别并校验原版资源',name)
        items.append((name,size,hash_file(root/name,check)))
        done+=size
    if items==steam:
        source='Steam'
    elif items==cube:
        source=CUBE
    elif cube is not None:
        # Never downgrade a failed known-build check to the structural fallback.
        best=max((steam,cube),key=lambda ref:sum(x==y for x,y in zip(items,ref)))
        first=next(x[0] for x,y in zip(items,best) if x!=y)
        raise ValueError('与 Steam 和方块单机版校验清单均不符，请验证原版文件。\n'+first)
    else:
        # No reference dump for this Cube edition yet. Require matching resource
        # identities, valid containers and evidence of a non-Steam distribution.
        index=dict(line.split('\t') for line in (src/'layout.tsv').read_text('utf8').splitlines())
        rates=[]
        for name,_,_ in items:
            check()
            if name.startswith('snd/'):
                rates.append(check_wave(root/name))
            elif cpk_index(root/name)!=index[name]:
                raise ValueError('资源索引与所选作品不符，请检查原版文件。\n'+name)
        marked=any((root/n).is_file() for n in ('libcube_32.dll','libcube.dll','libcube_64.dll'))
        changed={x[0] for x,y in zip(items,steam) if x!=y}
        audio_variant=('music/music.cpk' in changed and sum(r>=44100 for r in rates)>len(rates)//2)
        if not (marked or audio_variant):
            raise ValueError('文件与 Steam 原版不符，也未识别到方块版特征，请选择完整安装目录。\n'+sorted(changed)[0])
        source=COMPAT
    progress(16,'已识别 '+source,edition+' · '+str(len(items))+' 个资源文件')
    return source,encode(items),items
