"""Portable PAL3 / PAL3A packager. No original assets are part of the tool."""
import hashlib
import os
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import tempfile
import types
import urllib.request
import zipfile
import zlib

from apk_sign import MB, sign, signing_key
from sealed import FILES

ROOT = Path(getattr(sys,'_MEIPASS',Path(sys.modules['sealed'].__file__).parent))/'runtime'
HOME = Path(os.environ.get('LOCALAPPDATA',Path.home()))/'Pal3DuoBuilder'
VERSIONS = {'PAL3':'09','PAL3A':'05'}
UPSTREAM = 'https://github.com/0x7c13/Pal3.Unity/releases/download/v0.88/'
RELEASE = 'https://github.com/0x7c13/Pal3.Unity/releases/tag/v0.88'
FILTERS = ('basedata','scene','movie','music','snd')

class Cancelled(Exception):
    pass

def hash_file(path,check):
    h=hashlib.sha256()
    with path.open('rb') as src:
        while data:=src.read(MB):
            check()
            h.update(data)
    return h.hexdigest()

def runtime(edition,check):
    for name,digest in FILES.items():
        check()
        path=ROOT/name
        if not path.is_file() or hash_file(path,check)!=digest:
            raise ValueError(f'工具文件缺失或已改变，请解压完整压缩包。文件为 {name}')
    # Load only the three bundled scripts, never Python modules from game folders.
    folder=ROOT/edition
    for name in ('pack','events','choices'):
        module=types.ModuleType(name)
        module.__file__=str(folder/(name+'.py'))
        sys.modules[name]=module
        source=Path(module.__file__).read_bytes()
        if hashlib.sha256(source).hexdigest()!=FILES[edition+'/'+name+'.py']:
            raise ValueError('打包脚本校验失败')
        exec(compile(source,module.__file__,'exec'),module.__dict__)
    return sys.modules['pack'],sys.modules['events'],sys.modules['choices']

def assets(root,edition,progress,check):
    if not root.is_dir() or not all((root/d).is_dir() for d in FILTERS):
        raise ValueError('请选择游戏根目录，应同时包含 basedata、scene、movie、music 和 snd 文件夹。')
    manifest=(ROOT/edition/'steam.tsv').read_bytes()
    items=[]
    for row in manifest.decode().splitlines():
        name,size,sha=row.split('\t')
        path=root/name
        if not path.is_file() or not path.resolve().is_relative_to(root):
            raise ValueError('原版文件缺失或在目录外，请在 Steam 验证游戏完整性。\n'+name)
        if path.stat().st_size!=int(size):
            raise ValueError('资源大小不匹配，请确认所选作品和 Steam 原版数据。\n'+name)
        items.append((name,int(size),sha))
    total=sum(i[1] for i in items)
    done=0
    for name,size,sha in items:
        progress(3+int(15*done/total),'校验原版资源',name)
        if hash_file(root/name,check)!=sha:
            raise ValueError('资源校验失败，请用 Steam 验证游戏完整性。\n'+name)
        done+=size
    return manifest,items

def player_file(edition,manual,expected,work,progress,check):
    stem=edition+'_v0.88_Android'
    cache=HOME/'player'/(stem+'.apk')
    if not manual and cache.is_file() and hash_file(cache,check)==expected:
        return cache
    if manual:
        src=Path(manual).resolve()
        if not src.is_file():
            raise ValueError('找不到指定的播放器 ZIP 或 APK。')
        if src.suffix.lower()=='.apk':
            if hash_file(src,check)!=expected:
                raise ValueError('播放器版本或作品不匹配，请选用 '+stem+'.apk')
            return src
    else:
        src=work/'download.zip'
        url=UPSTREAM+stem+'.zip'
        try:
            req=urllib.request.Request(url,headers={'User-Agent':'Pal3DuoBuilder/1.0'})
            with urllib.request.urlopen(req,timeout=30) as response,src.open('xb') as out:
                if not response.url.startswith('https://'):
                    raise ValueError('下载地址异常')
                while block:=response.read(256*1024):
                    check()
                    out.write(block)
                    if out.tell()>130*MB:
                        raise ValueError('播放器超出预期大小')
                    progress(18+min(10,out.tell()//(10*MB)),'下载上游播放器',f'{out.tell()/MB:.1f} MB  ·  {stem}.zip')
        except OSError as err:
            raise ValueError('下载失败，可点「上游下载」自行获取并选择 '+stem+'.zip\n'+str(err)[:180]) from err
    apk=work/'player.apk'
    try:
        with zipfile.ZipFile(src) as z:
            info=z.getinfo(stem+'.apk')
            if info.file_size>110*MB:
                raise ValueError('播放器大小异常')
            with z.open(info) as source,apk.open('xb') as out:
                while block:=source.read(MB):
                    check()
                    out.write(block)
    except (KeyError,zipfile.BadZipFile) as exc:
        raise ValueError('文件不匹配，请使用上游原始压缩包 '+stem+'.zip') from exc
    if hash_file(apk,check)!=expected:
        raise ValueError('上游播放器 SHA-256 校验失败，请重新下载。')
    if not manual:
        cache.parent.mkdir(parents=True,exist_ok=True)
        with tempfile.TemporaryDirectory(dir=cache.parent) as tmp:
            copy=Path(tmp)/cache.name
            shutil.copyfile(apk,copy)
            copy.replace(cache)
    return apk

def prepare(game,edition,items,work,events,choices):
    src=ROOT/edition
    scenes=[Path(n).name for n,_,_ in items if n.startswith('scene/') and
            (edition=='PAL3' or n.lower()=='scene/sce.cpk')]
    (work/'scenes.txt').write_text('\n'.join(scenes),encoding='utf-8')
    ids=(src/'ids.txt').read_text('ascii')
    proc=subprocess.run([src/'Extract.exe',game,work,ids],cwd=work,capture_output=True,
                        creationflags=subprocess.CREATE_NO_WINDOW,timeout=180)
    if proc.returncode:
        raise ValueError('提取菜单和场景失败，请确认已完整解压并启用 .NET Framework 4.8。\n'+
                         proc.stderr.decode('mbcs','replace')[:180])
    choices.generate(work)
    (work/'events.tsv').write_text(events.table(work),encoding='utf-8')
    return ids.split(',')

def entry(z,name,method=zipfile.ZIP_STORED):
    info=zipfile.ZipInfo(name)
    info.compress_type=method
    if method==zipfile.ZIP_STORED:
        # Android native libraries must be mapped on a 16 KiB page boundary.
        unit=16384 if name.endswith('.so') else 4
        pos=z.fp.tell()+30+len(name.encode('utf-8'))
        if pos%unit:
            pad=(-(pos+6))%unit
            info.extra=struct.pack('<HHH',0xd935,pad+2,unit)+bytes(pad)
    return info

def assemble(target,edition,game,player,tools,work,manifest,items,ids,progress,check):
    src=ROOT/edition
    with zipfile.ZipFile(target,'x',allowZip64=False) as z:
        def put(name,data,method=0):
            check()
            z.writestr(entry(z,name,method),data)
        with zipfile.ZipFile(player) as apk:
            for info in apk.infolist():
                name=info.filename
                if name.startswith(('META-INF/','lib/armeabi-v7a/')):
                    continue
                data=apk.read(info)
                if name==tools.METADATA:
                    data=tools.display_text(data)
                    tools.check_display_text(data)
                elif name=='AndroidManifest.xml':
                    data=tools.manifest(data)
                elif name=='resources.arsc':
                    data=data.replace(('com.Jackil.'+edition).encode('utf-16le'),tools.PKG.encode('utf-16le'))
                put(name,data,info.compress_type)
        put('assets/files.tsv',manifest)
        put('assets/Duo-LICENSE.txt',(ROOT/'LICENSE').read_bytes())
        put('assets/OFL-WenKai.txt',(ROOT/'OFL-WenKai.txt').read_bytes())
        put('classes2.dex',(src/'classes.dex').read_bytes())
        put('lib/arm64-v8a/libduo.so',(src/'libduo.so').read_bytes())
        for name in ('choices.tsv','events.tsv','guide.tsv'):
            put('assets/duoskin/'+name,((src if name=='guide.tsv' else work)/name).read_bytes())
        for idx in ids:
            put('assets/duoskin/'+idx+'.png',(work/'skin'/(idx+'.png')).read_bytes())
        put('assets/duoskin/kai.ttf',(ROOT/'kai.ttf').read_bytes(),zipfile.ZIP_DEFLATED)
        total=sum(i[1] for i in items)
        done=0
        for name,size,sha in items:
            compress=(edition=='PAL3A' and name.partition('/')[0] in ('basedata','scene','snd'))
            info=entry(z,'assets/duodata/'+name,zipfile.ZIP_DEFLATED if compress else 0)
            h=hashlib.sha256()
            with (game/name).open('rb') as original,z.open(info,'w') as out:
                while block:=original.read(MB):
                    check()
                    out.write(block)
                    h.update(block)
                    done+=len(block)
                    progress(38+int(43*done/total),'写入本地资源',name)
            if h.hexdigest()!=sha:
                raise ValueError('构建时资源发生变化，请重新开始。\n'+name)

def verify(path,items,ids,tools,progress,check):
    with zipfile.ZipFile(path) as z, path.open('rb') as fp:
        if len(set(z.namelist()))!=len(z.namelist()):
            raise ValueError('发现重复 APK 条目')
        for info in z.infolist():
            if info.compress_type==0:
                fp.seek(info.header_offset+26)
                offset=info.header_offset+30+sum(struct.unpack('<HH',fp.read(4)))
                if offset%(16384 if info.filename.endswith('.so') else 4):
                    raise ValueError('APK 对齐校验失败 '+info.filename)
        if tools.PKG.encode('utf-16le') not in z.read('AndroidManifest.xml'):
            raise ValueError('应用 ID 错误')
        for idx in ids:
            if not z.read('assets/duoskin/'+idx+'.png').startswith(b'\x89PNG'):
                raise ValueError('菜单图片异常')
        total=sum(i[1] for i in items)
        done=0
        for name,size,sha in items:
            with z.open('assets/duodata/'+name) as data:
                h=hashlib.sha256()
                while block:=data.read(MB):
                    check()
                    done+=len(block)
                    h.update(block)
                    progress(85+int(14*done/total),'复核安装包',name)
                if h.hexdigest()!=sha:
                    raise ValueError('资源复核失败 '+name)
        for info in z.infolist():
            if not info.filename.startswith('assets/duodata/'):
                check()
                with z.open(info) as data:
                    while data.read(MB):
                        check()

def build(edition,game,output,player,keys,progress,check):
    if not game or not output:
        raise ValueError('请选择原版目录和输出目录。')
    root=Path(game).resolve()
    dest=Path(output).resolve()
    keydir=Path(keys).resolve() if keys else HOME/'keys'/edition
    if keys and not (keydir/'local.p12').is_file():
        raise ValueError('旧签名目录里应有 local.p12 和 key.pass，请检查路径。')
    if any(p.resolve().is_relative_to(root) for p in (dest,keydir,HOME)):
        raise ValueError('输出、签名和缓存必须放在原版游戏目录之外。')
    if any(all((d/k).is_dir() for k in FILTERS) for d in (dest,*dest.parents)):
        raise ValueError('请选择游戏安装目录之外的输出文件夹。')
    progress(1,'核对打包环境',edition)
    tools,events,choices=runtime(edition,check)
    manifest,items=assets(root,edition,progress,check)
    dest.mkdir(parents=True,exist_ok=True)
    if shutil.disk_usage(dest).free<3*1024*MB:
        raise ValueError('输出盘至少需要 3 GB 可用空间。')
    filename=f'{edition}-Duo-Lite-Plus-v{VERSIONS[edition]}-arm64'
    with tempfile.TemporaryDirectory(prefix='.duo-',dir=dest) as temp:
        work=Path(temp)
        progress(18,'检查播放器','Pal3.Unity  v0.88')
        apk=player_file(edition,player,tools.BASE,work,progress,check)
        check()
        progress(29,'生成下屏资源','菜单图块、剧情触发点和好感选项')
        ids=prepare(root,edition,items,work,events,choices)
        check()
        identity=signing_key(keydir)
        partial=work/'build.part'
        progress(34,'组装双屏应用','Android ARM64')
        assemble(partial,edition,root,apk,tools,work,manifest,items,ids,progress,check)
        progress(82,'本机签名','APK Signature Scheme v2')
        fingerprint=sign(partial,identity,check)
        verify(partial,items,ids,tools,progress,check)
        check()
        for n in range(10000):
            final=dest/(filename+('' if not n else f' ({n})')+'.apk')
            try:
                partial.rename(final)  # Windows rename never overwrites an existing file.
                break
            except FileExistsError:
                continue
        else:
            raise ValueError('输出目录内同名文件过多')
    progress(100,'打包完成',final.name)
    return final,fingerprint
