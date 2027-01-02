"""Write the portable ZIP from an isolated, verified PyInstaller onedir build."""
import hashlib
from importlib import metadata
import os
from pathlib import Path
import runpy
import sys
import zipfile

HERE=Path(__file__).resolve().parent
REPO=HERE.parents[1]
BAD={'.cpk','.sce','.scn','.apk','.aab','.p12','.jks','.keystore','.pass','.key',
     '.pem','.save','.arc','.wav','.mp3','.mp4','.tga','.dds','.png','.inc','.idsig'}
FORBIDDEN={'dialogue.tsv','choices.tsv','events.tsv','files.tsv','local.p12','key.pass'}
NAME='Pal3DuoBuilder'

def license_file(dist,suffix):
    return next(f.locate() for f in metadata.files(dist) if str(f).endswith('licenses/'+suffix))

def release(work,output):
    folder=work/'dist'/NAME
    runtime=folder/'_internal/runtime'
    expected=runpy.run_path(str(work/'sealed.py'))['FILES']
    actual={p.relative_to(runtime).as_posix():hashlib.sha256(p.read_bytes()).hexdigest()
            for p in runtime.rglob('*') if p.is_file()}
    if actual!=expected:
        raise ValueError('Unexpected staged runtime')
    files={}
    def include(p,name):
        # Some Python ssl builds load an extra CA rejection list from the same
        # directory as ssl.py when frozen. It is public certificate data, not a key.
        if (p.is_symlink() or (p.suffix.lower() in BAD and p.name != 'codex-rejected-cas.pem')
                or p.name.lower() in FORBIDDEN or p.stat().st_size>32*1024**2):
            raise ValueError(p)
        if name in files or '..' in Path(name).parts:
            raise ValueError(name)
        files[name]=p
    for p in sorted(folder.rglob('*')):
        if p.is_file():
            name=p.relative_to(folder).as_posix()
            if name!=NAME+'.exe' and not name.startswith('_internal/'):
                raise ValueError(name)
            if p.suffix.lower()=='.zip' and name!='_internal/base_library.zip':
                raise ValueError(name)
            include(p,name)
    if NAME+'.exe' not in files:
        raise ValueError('Missing EXE')
    gpl=Path(os.environ.get('GPL2_FILE',r'C:\Program Files\Git\mingw64\share\doc\xz\COPYING.GPLv2'))
    notices={'GPL-2.0.txt':gpl,'GPL-3.0.txt':REPO/'LICENSE','OFL-WenKai.txt':HERE/'OFL-WenKai.txt',
             'Python.txt':Path(sys.base_prefix)/'LICENSE.txt','Tcl.txt':HERE/'Tcl-license.txt',
             'Tk.txt':Path(sys.base_prefix)/'tcl/tk8.6/license.terms',
             'CFFI.txt':license_file('cffi','LICENSE'),'PyInstaller.txt':license_file('pyinstaller','COPYING.txt')}
    for name,p in notices.items():
        include(p,'Notices/'+name)
    include(HERE/'使用说明.txt','使用说明.txt')
    for edition in ('Duo','PAL3A'):
        for name in ('Art.ps1','Atlas.cs','bridge.cpp','Build.ps1','choices.py','events.py',
                     'Game.java','guide.tsv','pack.py','Panel.java','README.md','Start.java',
                     'UnityPlayerActivity.stub','verify.py'):
            include(REPO/edition/name,'Source/'+edition+'/'+name)
    for name in ('BattleTempo.h','SkillPractice.h','FieldAssist.h','DialogueHints.h','DialogueHints.java','Exploration.h','Exploration.java','Companion.h','Companion.java','MiniPanel.h','MiniPanel.java','Imprint.java','InstalledData.java'):
        include(REPO/'DuoShared'/name,'Source/DuoShared/'+name)
    for name in ('app.py','alignment.py','resources.py','apk_sign.py','test_resources.py','test_tempo.cpp','test_skill.cpp','test_field.cpp','TestDialogueHints.java','builder.py','stage.py','Extract.cs','README.md','requirements.txt',
                 'release.py','OFL-WenKai.txt','Tcl-license.txt','使用说明.txt'):
        include(HERE/name,'Source/Tools/DuoBuilder/'+name)
    mini='Assets/Scripts/Pal3.Core/DataReader/Cpk/Lzo/MiniLzo.cs'
    include(REPO/mini,'Source/'+mini)
    include(REPO/'LICENSE','Source/LICENSE')
    include(REPO/'README.md','Source/README.md')
    with zipfile.ZipFile(output,'x',compression=zipfile.ZIP_DEFLATED,compresslevel=6) as z:
        for name,p in files.items():
            z.write(p,NAME+'/'+name)
    with zipfile.ZipFile(output) as z:
        bad=z.testzip()
        if bad:
            raise ValueError(bad)
    checksum=hashlib.sha256(output.read_bytes()).hexdigest()
    output.with_suffix('.sha256').write_text(checksum+'  '+output.name+'\n',encoding='utf-8')
    print(output.name,len(files),output.stat().st_size,checksum)

if __name__=='__main__':
    release(Path(sys.argv[1]).resolve(),Path(sys.argv[2]).resolve())
