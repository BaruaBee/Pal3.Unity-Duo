"""Local verification of embedded files, boot classes and versioned runtime."""
from pathlib import Path
from pack import METADATA, check_display_text
import zipfile,sys,hashlib,re
apk=Path(sys.argv[1])
root=None if sys.argv[2]=='--no-data' else Path(sys.argv[2])
def digest(f):
    h=hashlib.sha256()
    with f:
        while chunk:=f.read(1024*1024):h.update(chunk)
    return h.hexdigest()
with zipfile.ZipFile(apk) as z:
    assert len(z.namelist())==len(set(z.namelist()))
    assert not any(p.lower().endswith(('.arc','.save','.p12','.pass')) for p in z.namelist())
    assert 'org.rpduo.pal3ax'.encode('utf-16le') in z.read('AndroidManifest.xml')
    check_display_text(z.read(METADATA))
    dex=z.read('classes2.dex')
    classes=['Start','Game','Panel','MiniPanel','Companion','Imprint','InstalledData','Exploration','DialogueHints']
    for name in classes:assert ('Lduo/'+name+';').encode() in dex
    assert '双屏项目免费开源，请勿付费购买'.encode() in dex
    assert b'github.com/BaruaBee/Pal3.Unity-Duo' in dex and b'BaruaBee' in dex
    assert '0.99.4.18'.encode('utf-16le') in z.read('AndroidManifest.xml')
    start=Path(__file__).with_name('Start.java').read_text(encoding='utf8')
    assert 'VERSION="18"' in start
    panel=Path(__file__).with_name('Panel.java').read_text(encoding='utf8')
    skin=re.search(r'EXPLORATION_SKIN=(\d+)',panel)[1]
    assert f'assets/duoskin/{skin}.png' in z.namelist()
    art=Path(__file__).with_name('Art.ps1').read_text(encoding='utf8')
    ids=re.search(r'\$ids=.*?@\(([0-9,]+)\)',art).group(1).split(',')
    for idx in ids:
        data=z.read('assets/duoskin/'+idx+'.png')
        assert data[:8]==b'\x89PNG\r\n\x1a\n',idx
    font=Path(__file__).resolve().parent.parent/'Assets/Resources/Fonts/LXGWWenKai-Regular.ttf'
    assert digest(font.open('rb'))==digest(z.open('assets/duoskin/kai.ttf'))
    print(f'Checked {len(ids)} original menu sprites and WenKai font')
    choices=z.read('assets/duoskin/choices.tsv').decode().splitlines()
    hints={x.split('\t')[0]:x.split('\t')[1:] for x in choices}
    assert len(hints)==len(choices)==40
    for kind,n in [('C',3),('N',25),('F',8),('E',4)]:
        assert sum(v[0]==kind for v in hints.values())==n
    for row in hints.values():
        assert 5<=len(row)<=21 and len(row)%2 and all(row[1::2])
        assert all(bool(x)==(row[0] in ['C','F']) for x in row[2::2])
        if row[0] in ['E','F']:assert len(row)==5 and all(700<=int(v)<=706 for v in row[1::2])
    assert max(map(len,hints.values()))==21
    assert hints['q02.2003.437'][2::2]==['温慧 +10','温慧 +5   王蓬絮 +10']
    assert hints['m10.2001.1463'][2::2]==['王蓬絮 +10','温慧 +5   王蓬絮 +5']
    assert hints['m11.2001.3102'][2::2]==['温慧 +10','无变化']
    assert hints['q01.3001.3877']==['F','705','温慧 +5','702','无变化']
    assert hints['q07.1015.745'][2::2]==['无变化','王蓬絮 +5']
    print('Checked 28 choice groups and 12 symbol pairs')
    aux=[line.split('\t') for line in z.read('assets/duoskin/dialogue.tsv').decode().splitlines()]
    assert len({r[0] for r in aux})==len(aux) and all(len(r)==3 and r[2] for r in aux)
    assert {r[0] for r in aux if r[1]=='timer'}=={k for k,v in hints.items() if v[0] in ('W','T')}
    assert len({r[0].rsplit('.',1)[0] for r in aux if r[1]=='story'})==5
    guide=z.read('assets/duoskin/guide.tsv')
    assert guide==Path(__file__).with_name('guide.tsv').read_bytes()
    book=[s.split('\t') for s in guide.decode().splitlines()]
    assert len(book)==38 and len(set(s[1] for s in book))==38
    for row in book:
        assert len(row)==6 and all(row) and max(map(len,row[2:]))<=28
        assert all(re.fullmatch('[mqy][0-9]{2}',area) for area in row[0].split(','))
    events=z.read('assets/duoskin/events.tsv').decode().splitlines()
    assert len(set(events))==len(events)==110
    assert all(re.fullmatch(r'[mqy][0-9]{2}\.[2-5][0-9]{3}\.[0-9]+',key) for key in events)
    assert {'q01.2002.10101','q01.4002.10200','q02.2003.20400'}<=set(events)
    assert not any(key.startswith('q01.2016.') for key in events)
    assert 'assets/duoskin/routes.tsv' not in z.namelist()
    print(f'Checked {len(events)} story conditions and {len(book)} guide entries')
    lib=z.read('lib/arm64-v8a/libil2cpp.so')
    # Catch stale -ReuseData builds even if the expected method names still exist.
    assert hashlib.sha256(lib).hexdigest()=='f24e794bf90bc71290fec1444f0de582ef0c77846398b53aa4080331b7b7a45d', 'Expected PAL3A v0.99.4'
    assert 'Pal3.Unity v0.99.4 · 柒才    /    RP Duo Lite Plus    ·    测试版 18'.encode() in dex
    own=z.read('lib/arm64-v8a/libduo.so')
    assert b'minitest' not in dex and b'MiniTest' not in own
    assert b'Java_duo_Game_tick' in own
    metadata=z.read(METADATA)
    for symbol in ('_gameSettings','get_GameSpeed','get_timeScale','set_timeScale','_battleManager','RecordSkillUse',
                   'GetGrantCapacity','SetQuantity','GetCurrentAction','_playerActorActionController',
                   'get_IsPerformingScriptAction','get_HasScriptedMovement','_overwrittenMoveSpeed',
                   'ChangeMoveSpeed','ResetMoveSpeed','ActiveFieldEffects','FieldExperienceBoostRemaining',
                   '_selectionOwner','_cameraTransform','_miniGameHost','_saveManager',
                   '_playerActorMovementController','RecoverStuckPlayer','get_AllowMazeSaving','get_AlwaysEnableJusticeBook','TrySaveGlobalSettings',
                   'get_IsTurnBasedCombatEnabled','get_IsLoadingScene','get_IsOverworldSuspendedForBattle',
                   'get_IsRestoring','GetNumberOfRunningScripts'):
        assert symbol.encode()+b'\0' in metadata and symbol.encode()+b'\0' in own,symbol
    for symbol in ('_view','get_ChoiceCount','CommitChoice','CanAcceptChoiceInput','_selectionWaiter',
                   'SceneDisplayName','_owner','_party','_browse','get_Current','ItemId','SetAutomatic','StopAutomaticBattle',
                   '<ShowChoices>g__Choose|0','GetSlotCardData','get_Occupied','_primary','_backup','_loadGeneration','get_HasMenuHost','ForSelection',
                   'get_CanLoadFromCurrentLocation','get_IsInInitView','RestoreSlot','Readable','RecoveredBackup','Modified',
                   'IsDirectlyInteractable','get_CanCollectReward','CollectableObject','RareChestObject','ChestObject'):
        assert symbol.encode()+b'\0' in metadata and symbol.encode()+b'\0' in own,symbol
    assert all(s.encode() in dex for s in ('自动存档历史','地图 · 可拾取物','地图 · 宝箱','mapLoot'))
    assert b'CanStartNativeChest41\0' in metadata and b'CanStartNativeChest41\0' in own
    assert '跟随全局'.encode() in dex
    assert '检查并脱困'.encode() in dex and '迷宫随时存档'.encode() in dex
    assert all(key in own for key in [b'_pageText',b'FormationRules',b'CanCoAttack',b'GetSkills',
        b'TradeScreen', b'ActorEnablePlayerControlCommand', b'CorpsePercent'])
    assert b'marks:' in dex and b'dialogueHistory' in dex
    assert b'_cameraTransform' in own and b'cameraUp' in dex
    assert b'mapMode' not in dex
    assert b'ghostChart' in dex and b'snowX' in dex
    assert b'_miniGameHost' in own and b'get_CanAcceptInput' in own
    assert b'PixelCopy' in dex and b'MiniPanel' in dex
    assert all(key in own for key in [b'_nativeGhostRound',b'PrimaryFromButton']) and b'TestScreen' not in own
    assert all(name.encode() in own for name in ['母慈子孝','小雷公','无盐女','玉红草','_selectionOwner','_miniGameHost'])
    funcs=re.findall(rb'X\(\w+\*?,(\w+),',Path(__file__).with_name('bridge.cpp').read_bytes())
    for name in funcs:assert b'il2cpp_'+name+b'\0' in lib,name
    if root is None:
        assert 'assets/files.tsv' not in z.namelist()
        assert not any(p.startswith('assets/duodata/') or p.lower().endswith(('.cpk','.sce','.scn','.apk')) for p in z.namelist())
        assert '未内置游戏数据'.encode() in dex
        index=[]
    else:
        index=z.read('assets/files.tsv').decode().splitlines()
        assert len(index)==494
        for item in index:
            name,size,sha=item.split('\t')
            assert (root/name).stat().st_size==int(size)
            assert digest((root/name).open('rb'))==sha,name
            assert digest(z.open('assets/duodata/'+name))==sha,name
    print(f'Checked {len(index)} local files, {len(funcs)} runtime APIs, {len(classes)} Android classes')
print(apk.name,apk.stat().st_size,digest(apk.open('rb')))
