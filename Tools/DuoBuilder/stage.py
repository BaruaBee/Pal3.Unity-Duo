"""Developer-only step. Collect by allowlist, never copy the build directory."""
from pathlib import Path
import argparse
import hashlib
import re
import shutil
import subprocess
import sys
from resources import cpk_index, detect, encode, rows

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[1]

def stage(base, edition, build, game, csc, cube=None):
    dst = base / edition
    dst.mkdir()
    src = REPO / ('Duo' if edition == 'PAL3' else 'PAL3A')
    count = 354 if edition == 'PAL3' else 494
    hashes = []
    for name in ('basedata', 'scene', 'movie', 'music', 'snd'):
        pattern = '*.wav' if name == 'snd' else '*.cpk'
        for f in sorted((game/name).glob(pattern)):
            with f.open('rb') as fp:
                sha = hashlib.file_digest(fp, 'sha256').hexdigest()
            hashes.append(f'{name}/{f.name}\t{f.stat().st_size}\t{sha}')
    if len(hashes) != count:
        raise ValueError(f'Wrong Steam file count for {edition}')
    (dst/'steam.tsv').write_bytes('\n'.join(hashes).encode())
    baseline=rows((dst/'steam.tsv').read_bytes())
    if detect(game)!=edition:
        raise ValueError('Incorrect Steam edition '+edition)
    layout={n:cpk_index(game/n) for n,_,_ in baseline if n.lower().endswith('.cpk')}
    (dst/'layout.tsv').write_bytes('\n'.join(f'{n}\t{v}' for n,v in layout.items()).encode())
    if cube:
        if detect(cube)!=edition:
            raise ValueError('Incorrect Cube edition '+edition)
        profile=[]
        for name,_,_ in baseline:
            path=cube/name
            if not path.resolve().is_relative_to(cube.resolve()):
                raise ValueError(name)
            if name in layout:
                cpk_index(path)
            with path.open('rb') as fp:
                profile.append((name,path.stat().st_size,hashlib.file_digest(fp,'sha256').hexdigest()))
        if profile==baseline:
            raise ValueError('Cube and Steam data are identical, omit duplicate profile')
        (dst/'cube.tsv').write_bytes(encode(profile))
    # Only store hashes of the generated rules already compiled into libduo.so.
    rules=['side.inc']+(['symbols.inc'] if edition=='PAL3A' else [])
    (dst/'rules.tsv').write_bytes('\n'.join(
        name+'\t'+hashlib.sha256((build/name).read_text('utf8').encode()).hexdigest()
        for name in rules).encode())
    for name in ('pack.py', 'events.py', 'choices.py', 'guide.tsv'):
        shutil.copyfile(src/name, dst/name)
    for name in ('libduo.so', 'dex/classes.dex'):
        shutil.copyfile(build/name, dst/Path(name).name)
    art = (src/'Art.ps1').read_text('utf-8-sig')
    ids = re.search(r'\$ids=.*?@\(([0-9,]+)\)',art)[1]
    (dst/'ids.txt').write_text(ids,encoding='ascii')
    atlas = art[art.index('public static class DuoAtlas'):].split("'@)")[0]
    tmp = base.parent/('csharp-'+edition)
    tmp.mkdir(exist_ok=True)
    (tmp/'Reader.cs').write_text(atlas, encoding='utf-8')
    lzo = REPO/'Assets/Scripts/Pal3.Core/DataReader/Cpk/Lzo/MiniLzo.cs'
    # Target the in-box Windows .NET Framework. The decoder uses a pinned array.
    (tmp/'MiniLzo.cs').write_text(lzo.read_text('utf-8-sig').replace('Span<byte>', 'byte[]'), encoding='utf-8')
    subprocess.run([csc, '/nologo', '/unsafe', '/optimize+', '/deterministic', '/r:System.Drawing.dll',
                    '/out:'+str(dst/'Extract.exe'), tmp/'Reader.cs', tmp/'MiniLzo.cs',
                    src/'Atlas.cs', HERE/'Extract.cs'],check=True)

def main():
    p = argparse.ArgumentParser()
    for name in ('stage','pal3','pal3a','build3','build3a','csc'):
        p.add_argument('--'+name,type=Path,required=True)
    p.add_argument('--cube3',type=Path)
    p.add_argument('--cube3a',type=Path)
    args=p.parse_args()
    base=args.stage.resolve()
    base.mkdir(parents=True,exist_ok=False)
    for edition in ('PAL3','PAL3A'):
        stage(base, edition, getattr(args,'build'+edition.lower()[3:]), getattr(args,edition.lower()), args.csc, getattr(args,'cube'+edition.lower()[3:]))
    cmd=Path('Assets/Scripts/Pal3.Core/Command/SceCommands')
    (base/cmd).mkdir(parents=True)
    for f in (REPO/cmd).glob('*.cs'):
        shutil.copyfile(f,base/cmd/f.name)
    shutil.copyfile(REPO/'Assets/Resources/Fonts/LXGWWenKai-Regular.ttf',base/'kai.ttf')
    shutil.copyfile(REPO/'LICENSE',base/'LICENSE')
    shutil.copyfile(HERE/'OFL-WenKai.txt',base/'OFL-WenKai.txt')
    # Seal every staged runtime input, including the edition-specific Python helpers.
    with (base.parent/'sealed.py').open('w',encoding='utf-8') as out:
        out.write('FILES = {\n')
        for f in sorted(base.rglob('*')):
            if f.is_file():
                out.write(f'    {f.relative_to(base).as_posix()!r}: {hashlib.sha256(f.read_bytes()).hexdigest()!r},\n')
        out.write('}\n')

if __name__=='__main__':
    main()
